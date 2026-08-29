package bob.platformer.engine.menu.levelEditor;

import bob.platformer.engine.camera.CameraZone;
import bob.platformer.engine.camera.CameraZones;
import bob.platformer.engine.camera.ZoomControl;
import bob.platformer.engine.menu.AbstractMenu;
import bob.platformer.engine.menu.MenuOption;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import util.geometry.Line2;
import util.geometry.Polygon2;

import java.util.ArrayList;
import java.util.List;

public class EditorMenu extends AbstractMenu {

    // beyond this distance from the cursor, nothing is targeted for deletion - see
    // docs/backlog/part-1/05-delete-tool.md#maximum-pick-distance for the viewport-derived
    // rationale. Compared as squared distance so no per-frame sqrt is needed.
    private static final float MAX_PICK_DISTANCE = 2f;
    private static final float MAX_PICK_DISTANCE_SQUARED = MAX_PICK_DISTANCE * MAX_PICK_DISTANCE;
    private static final float CROSS = .08f;

    // how near the first vertex the cursor must be for a click to close the loop rather than place
    // another vertex. .2f is the mockup's CLOSE_RADIUS * 1.6 (25.6px of a 1600px canvas) scaled to
    // the ExtendViewport(12, 8) this game runs at - see docs/ideas/curve-solids/editor-mockup.html.
    private static final float CLOSE_RADIUS = .2f;
    private static final float CLOSE_RADIUS_SQUARED = CLOSE_RADIUS * CLOSE_RADIUS;

    // the ring is drawn deliberately smaller than the radius that actually closes, so the affordance
    // never promises a click that would miss. The mockup's ring-to-hitbox ratio, kept.
    private static final float CLOSE_RING_RADIUS = CLOSE_RADIUS / 1.6f;
    // passed explicitly rather than letting ShapeRenderer derive a count from the radius, so the
    // drawn shape does not silently change if CLOSE_RING_RADIUS is tuned
    private static final int CLOSE_RING_SEGMENTS = 16;

    // green is the close-the-loop affordance in the shared visual language - see
    // docs/ideas/curve-solids/proposal.md#visual-language. The exact hue is the mockup's.
    private static final Color CLOSE_COLOUR = new Color(0x5fe38aff);

    // "committed, not yet closed" in the mockup's legend - translucent so it reads as provisional
    // against the opaque white aiming/closing lines and the crosses. Matches the mockup's C.pending.
    private static final Color PENDING_EDGE_COLOUR = new Color(1f, 1f, 1f, .55f);

    // ASCII deliberately: assets/arial.fnt has no glyph for the tick that
    // docs/backlog/part-1/07-winding-indicator.md's wording used, and a missing glyph renders as a
    // box. The rest of this menu's status messages are lowercase ASCII too.
    private static final float MIN_ZONE_AREA = .25f;
    private static final Color ZONE_COLOUR = new Color(0x4fa8ffff);
    private static final Color SELECTED_ZONE_COLOUR = new Color(0xffd24fff);
    private static final float[] ZONE_BIAS_STEPS = {-.4f, -.2f, 0f, .2f, .4f};
    private static final float[] ZONE_ZOOM_STEPS = {.5f, .75f, 1f, 1.5f, 2f};
    private static final String UNSET = "unset";
    private static final String NO_ZONE_SELECTED = "no zone selected";

    private static final String WINDING_CLOCKWISE = "CW - ok";
    private static final String WINDING_COUNTER_CLOCKWISE = "CCW - will be reversed";

    private EditorTool tool = EditorTool.NONE;
    private final Viewport viewport;

    // the in-progress polygon. Nothing is registered with Solids until it is committed, so an
    // abandoned polygon leaves no trace - which is the whole point of P1-08. Vertices are copies of
    // the cursor, never the cursor itself: see the comment in polygonControls().
    private final List<Vector2> pendingVertices = new ArrayList<>();

    // delete-tool pick state, recomputed once per frame in deleteControls() and read back by
    // draw() and by the click handler - never recomputed in draw(), or the highlight and the
    // click could disagree about the target on the frame the mouse moves.
    private Solid deleteTarget;
    private Polygon2 deleteTargetShape;
    private Vector2 deleteTargetCentroid;
    private Vector2 deleteCursor;

    // polygon-tool preview state, refreshed once per frame in polygonControls() and read back by
    // draw() - same reason as the delete pick above: the preview must show the cursor the click
    // would have used, not a second unproject taken later in the frame.
    private Vector2 polygonCursor;

    private Vector2 zoneDragStart;
    private Vector2 zoneCursor;
    private CameraZone selectedZone;

    public EditorMenu(Viewport viewport) {
        super(Input.Keys.F2);

        this.viewport = viewport;

        addOption(new MenuOption(() -> "Tool: " + tool.getDisplayName(), this::cycleTool));
        addOption(new MenuOption(this::zoneBiasText, this::cycleZoneBias));
        addOption(new MenuOption(this::zoneZoomText, this::cycleZoneZoom));
        addOption(new MenuOption(this::zoneZoomControlText, this::cycleZoneZoomControl));
    }

    public EditorTool getTool() {
        return tool;
    }

    @Override
    public void controls() {
        super.controls();

        // no default branch, so adding a tool to EditorTool is a compile error here rather than a
        // silently ignored mode
        switch (tool) {
            case POLYGON -> polygonControls();
            case DELETE -> deleteControls();
            case ZONE -> zoneControls();
            case NONE -> { }
        }
    }

    private void cycleTool() {

        setTool(tool.next());
    }

    private void setTool(EditorTool next) {

        // in-progress state must not survive a tool switch - otherwise placing two vertices,
        // switching away and back, then placing a third silently continues the *old* polygon,
        // which is invisible in the UI
        discardInProgress();
        tool = next;
    }

    private void polygonControls() {

        polygonCursor = cursorWorldPosition();

        if (Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            if (canCloseAt(polygonCursor)) {
                commitPolygon();
            } else {
                // a copy, not polygonCursor itself: unproject mutates and returns its argument, and
                // the tests mock it to return one shared instance - storing the reference would give
                // N aliases of the same moving point rather than N distinct vertices
                pendingVertices.add(new Vector2(polygonCursor));
            }
        }
        if (Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)) {
            // a genuine discard: nothing was ever registered with Solids, so there is no degenerate
            // left behind. Commit is the close-the-loop click, not this.
            if (!pendingVertices.isEmpty()) {
                setStatus("discarded - nothing was registered");
            }
            discardInProgress();
        }

        // last, so it reports the buffer as the clicks above left it. On the frame that commits or
        // discards, the buffer is empty by now and this says nothing - which is what leaves those
        // messages standing rather than overwriting them the instant they are set.
        updateWindingStatus();
    }

    /**
     * Reports the in-progress polygon's winding on the status line.
     *
     * <p>The sweep only accepts a hit from the clockwise side, so a counter-clockwise solid is
     * silently non-collidable from outside and looks identical in debug draw to a correct one. The
     * commit reverses it; this is what stops that reversal being a surprise.
     */
    private void updateWindingStatus() {

        // below three vertices the signed area is 0 and there is no winding to report
        if (pendingVertices.size() < 3) {
            return;
        }

        setStatus(Polygon2.signedArea(pendingVertices) < 0f
                ? WINDING_CLOCKWISE
                : WINDING_COUNTER_CLOCKWISE);
    }

    /**
     * Whether a click here would close the loop rather than place a vertex.
     *
     * <p>Needs two vertices, not one: with a single vertex the "first" vertex is also the last, so
     * every re-click on it would close instead of placing the second.
     */
    private boolean canCloseAt(Vector2 cursor) {

        return pendingVertices.size() >= 2
                && pendingVertices.getFirst().dst2(cursor) < CLOSE_RADIUS_SQUARED;
    }

    private void commitPolygon() {

        if (pendingVertices.size() < 3) {
            setStatus("need at least 3 vertices - discarded");
            pendingVertices.clear();
            return;
        }

        // createSolid() registers with Solids, which marks the physics topology dirty - now once per
        // polygon instead of once per vertex
        Solid solid = Solids.createSolid();
        // the buffer's own Vector2s are handed over rather than copied again: they are already
        // private to this menu and clearing the list does not disturb them
        pendingVertices.forEach(solid::addVertex);
        // auto-reverse rather than reject: for a simple closed loop there is exactly one thing the
        // author can have meant, and refusing would make them redraw the whole shape backwards for a
        // defect they cannot currently see. updateWindingStatus() has already told them it was coming.
        if (Polygon2.signedArea(solid.getBaseVertices()) > 0f) {
            solid.reverseWinding();
        }
        // read the size before clearing, not after
        setStatus("placed solid with " + pendingVertices.size() + " vertices");
        pendingVertices.clear();
    }

    private void deleteControls() {

        deleteCursor = cursorWorldPosition();
        findDeleteTarget();

        if (Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            if (deleteTarget != null) {
                Solids.destroySolid(deleteTarget);
                clearDeleteTarget();
                setStatus("deleted - no undo");
            } else if (Solids.getInstance().getSolids().isEmpty()) {
                setStatus("nothing to delete");
            } else {
                setStatus("nothing near the cursor - nothing deleted");
            }
        }
    }

    private void findDeleteTarget() {

        clearDeleteTarget();

        float bestDistanceSquared = Float.MAX_VALUE;
        for (Solid solid : Solids.getInstance().getSolids()) {
            Polygon2 shape = solid.getShape();
            List<Vector2> vertices = shape.getVertices();
            // an empty shape's mean is 0/0 - skip rather than target it. Until P1-08 lands,
            // an abandoned in-progress polygon is exactly this: a registered, vertex-less Solid.
            if (vertices.isEmpty()) {
                continue;
            }

            // deliberately the vertex mean, not the area centroid - they differ for a polygon with
            // unevenly distributed vertices, and the vertex mean is both cheaper and more
            // predictable for a hand-drawn polygon since it tracks where the author actually clicked.
            Vector2 centroid = vertexMean(vertices);
            float distanceSquared = centroid.dst2(deleteCursor);
            if (distanceSquared < bestDistanceSquared) {
                bestDistanceSquared = distanceSquared;
                deleteTarget = solid;
                deleteTargetShape = shape;
                deleteTargetCentroid = centroid;
            }
        }

        if (deleteTarget != null && bestDistanceSquared > MAX_PICK_DISTANCE_SQUARED) {
            deleteTarget = null;
            deleteTargetShape = null;
            deleteTargetCentroid = null;
        }
    }

    private static Vector2 vertexMean(List<Vector2> vertices) {

        Vector2 sum = new Vector2();
        vertices.forEach(sum::add);
        return sum.scl(1f / vertices.size());
    }

    private void clearDeleteTarget() {

        deleteTarget = null;
        deleteTargetShape = null;
        deleteTargetCentroid = null;
    }

    private void discardInProgress() {

        pendingVertices.clear();
        clearDeleteTarget();
        deleteCursor = null;
        polygonCursor = null;
        zoneDragStart = null;
        zoneCursor = null;
        selectedZone = null;
    }

    private Vector2 cursorWorldPosition() {
        // allocates a Vector2 per call: unproject mutates and returns its argument, so the
        // allocation is not avoidable without a scratch field. Do not add one - the tests mock
        // unproject to return a shared instance, and a scratch field would make that misleading.
        return viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()));
    }

    /**
     * The preview segments to draw for an in-progress polygon, in world space. Empty when nothing
     * to preview.
     *
     * <p>Package-private, and pure, so the decision of *what* the preview is can be pinned by a test
     * without a ShapeRenderer in play - see docs/backlog/part-1/06-rubber-band-preview.md.
     */
    static List<Line2> previewSegments(List<Vector2> placedVertices, Vector2 cursor) {

        if (placedVertices.isEmpty()) {
            return List.of();
        }

        Line2 aiming = new Line2(placedVertices.getLast(), cursor);
        if (placedVertices.size() == 1) {
            // the closing line would be the aiming line reversed - one segment, drawn once
            return List.of(aiming);
        }

        return List.of(aiming, new Line2(cursor, placedVertices.getFirst()));
    }

    /**
     * The edges already implied by consecutive buffered vertices, in placement order. Deliberately
     * not closed back to the first vertex - that edge does not exist until commit, and it is what
     * {@link #previewSegments} draws in a different colour while the cursor is near it.
     *
     * <p>Needed because nothing is registered with {@code Solids} until commit (docs/backlog/part-1
     * /08-discard-in-progress-solid.md), so there is no {@code EdgeTable} row for {@code Solids.draw}
     * to render these from in the meantime - without this, a polygon with 3+ vertices would be
     * invisible except for its vertex crosses while it is still being drawn.
     *
     * <p>Package-private and pure for the same testability reason as {@link #previewSegments}.
     */
    static List<Line2> bufferedEdges(List<Vector2> placedVertices) {

        List<Line2> edges = new ArrayList<>();
        for (int i = 0; i + 1 < placedVertices.size(); i++) {
            edges.add(new Line2(placedVertices.get(i), placedVertices.get(i + 1)));
        }
        return edges;
    }

    @Override
    public void drawWorldShapes(Viewport viewport, ShapeRenderer shapeRenderer, BitmapFont font) {

        // drawn per active tool, independent of Menus.isSelected(this) - controls() (and the clicks
        // it handles) runs every frame regardless of whether this menu is open, so gating rendering
        // on selection would let a click act with nothing shown on screen.
        //
        // no default branch, for the same reason as the controls() dispatch above
        switch (tool) {
            case POLYGON -> drawPolygonPreview(shapeRenderer);
            case DELETE -> drawDeleteHighlight(shapeRenderer);
            case ZONE -> drawZones(shapeRenderer);
            case NONE -> { }
        }
    }

    private void drawPolygonPreview(ShapeRenderer shapeRenderer) {

        if (pendingVertices.isEmpty() || polygonCursor == null) {
            return;
        }

        shapeRenderer.setColor(PENDING_EDGE_COLOUR);
        bufferedEdges(pendingVertices)
                .forEach(segment -> shapeRenderer.line(segment.vector1, segment.vector2));

        // set explicitly rather than relying on the default: this shares the world line pass with
        // everything else drawn in it, and the delete branch would leave it red if the branches were
        // ever reordered
        shapeRenderer.setColor(Color.WHITE);
        previewSegments(pendingVertices, polygonCursor)
                .forEach(segment -> shapeRenderer.line(segment.vector1, segment.vector2));
        pendingVertices.forEach(vertex -> drawCross(shapeRenderer, vertex));

        // gated on exactly the predicate the click uses, so the affordance can never promise a close
        // that a click in the same place would not deliver
        if (canCloseAt(polygonCursor)) {
            Vector2 first = pendingVertices.get(0);
            shapeRenderer.setColor(CLOSE_COLOUR);
            shapeRenderer.circle(first.x, first.y, CLOSE_RING_RADIUS, CLOSE_RING_SEGMENTS);
            shapeRenderer.setColor(Color.WHITE);
        }
    }

    private void drawDeleteHighlight(ShapeRenderer shapeRenderer) {

        if (deleteTarget == null) {
            return;
        }

        shapeRenderer.setColor(Color.RED);
        deleteTargetShape.getEdges().forEach(line -> shapeRenderer.line(line.vector1, line.vector2));
        shapeRenderer.line(deleteCursor, deleteTargetCentroid);
        drawCross(shapeRenderer, deleteTargetCentroid);
        shapeRenderer.setColor(Color.WHITE);
    }

    private void zoneControls() {

        zoneCursor = cursorWorldPosition();

        if (Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            zoneDragStart = new Vector2(zoneCursor);
        } else if (zoneDragStart != null && !Gdx.input.isButtonPressed(Input.Buttons.LEFT)) {
            commitZone(zoneDragStart, zoneCursor);
            zoneDragStart = null;
        }

        if (Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)) {
            deleteZoneAtCursor();
        }
    }

    private void commitZone(Vector2 dragStart, Vector2 dragEnd) {

        float x = Math.min(dragStart.x, dragEnd.x);
        float y = Math.min(dragStart.y, dragEnd.y);
        float width = Math.abs(dragEnd.x - dragStart.x);
        float height = Math.abs(dragEnd.y - dragStart.y);

        if (width * height < MIN_ZONE_AREA) {
            selectedZone = CameraZones.getInstance().zoneAt(dragEnd.x, dragEnd.y);
            setStatus(selectedZone == null ? "too small - no zone created" : "zone selected");
            return;
        }

        CameraZone zone = new CameraZone();
        zone.x = x;
        zone.y = y;
        zone.width = width;
        zone.height = height;
        CameraZones.addZone(zone);
        selectedZone = zone;
        setStatus("zone placed");
    }

    private void deleteZoneAtCursor() {

        CameraZone target = CameraZones.getInstance().zoneAt(zoneCursor.x, zoneCursor.y);
        if (target == null) {
            setStatus("no zone under the cursor - nothing deleted");
            return;
        }

        CameraZones.removeZone(target);
        if (selectedZone == target) {
            selectedZone = null;
        }
        setStatus("zone deleted - no undo");
    }

    private String zoneBiasText() {

        if (selectedZone == null || !selectedZone.hasVerticalBias) {
            return "Zone bias: " + UNSET;
        }
        return "Zone bias: " + selectedZone.verticalBias;
    }

    private void cycleZoneBias() {

        if (selectedZone == null) {
            setStatus(NO_ZONE_SELECTED);
            return;
        }

        int next = nextStep(ZONE_BIAS_STEPS, selectedZone.hasVerticalBias, selectedZone.verticalBias);
        selectedZone.hasVerticalBias = next < ZONE_BIAS_STEPS.length;
        if (selectedZone.hasVerticalBias) {
            selectedZone.verticalBias = ZONE_BIAS_STEPS[next];
        }
    }

    private String zoneZoomText() {

        if (selectedZone == null || !selectedZone.hasZoom) {
            return "Zone zoom: " + UNSET;
        }
        return "Zone zoom: " + selectedZone.zoom;
    }

    private void cycleZoneZoom() {

        if (selectedZone == null) {
            setStatus(NO_ZONE_SELECTED);
            return;
        }

        int next = nextStep(ZONE_ZOOM_STEPS, selectedZone.hasZoom, selectedZone.zoom);
        selectedZone.hasZoom = next < ZONE_ZOOM_STEPS.length;
        if (selectedZone.hasZoom) {
            selectedZone.zoom = ZONE_ZOOM_STEPS[next];
        }
    }

    private static int nextStep(float[] steps, boolean set, float current) {

        if (!set) {
            return 0;
        }
        for (int i = 0; i < steps.length; i++) {
            if (steps[i] == current) {
                return i + 1;
            }
        }
        return 0;
    }

    private String zoneZoomControlText() {

        return "Zone zoom control: "
                + (selectedZone == null ? UNSET : selectedZone.zoomControl.name());
    }

    private void cycleZoneZoomControl() {

        if (selectedZone == null) {
            setStatus(NO_ZONE_SELECTED);
            return;
        }

        selectedZone.zoomControl = selectedZone.zoomControl == ZoomControl.UPHOLD
                ? ZoomControl.OVERRIDE
                : ZoomControl.UPHOLD;
    }

    private void drawZones(ShapeRenderer shapeRenderer) {

        for (CameraZone zone : CameraZones.zones()) {
            shapeRenderer.setColor(zone == selectedZone ? SELECTED_ZONE_COLOUR : ZONE_COLOUR);
            shapeRenderer.rect(zone.x, zone.y, zone.width, zone.height);
        }

        if (zoneDragStart != null && zoneCursor != null) {
            shapeRenderer.setColor(PENDING_EDGE_COLOUR);
            shapeRenderer.rect(
                    Math.min(zoneDragStart.x, zoneCursor.x),
                    Math.min(zoneDragStart.y, zoneCursor.y),
                    Math.abs(zoneCursor.x - zoneDragStart.x),
                    Math.abs(zoneCursor.y - zoneDragStart.y));
        }

        shapeRenderer.setColor(Color.WHITE);
    }

    private static void drawCross(ShapeRenderer shapeRenderer, Vector2 at) {
        // ShapeType.Line cannot fill a circle, and a polyline circle costs a line per segment. A
        // cross stays legible at any zoom for two lines.
        shapeRenderer.line(at.x - CROSS, at.y, at.x + CROSS, at.y);
        shapeRenderer.line(at.x, at.y - CROSS, at.x, at.y + CROSS);
    }

}
