package bob.platformer.engine.menu.levelEditor;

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

import java.util.List;

public class EditorMenu extends AbstractMenu {

    // beyond this distance from the cursor, nothing is targeted for deletion - see
    // docs/backlog/part-1/05-delete-tool.md#maximum-pick-distance for the viewport-derived
    // rationale. Compared as squared distance so no per-frame sqrt is needed.
    private static final float MAX_PICK_DISTANCE = 2f;
    private static final float MAX_PICK_DISTANCE_SQUARED = MAX_PICK_DISTANCE * MAX_PICK_DISTANCE;
    private static final float CROSS = .08f;

    private EditorTool tool = EditorTool.NONE;
    private Solid currentSolid;
    private final Viewport viewport;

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

    public EditorMenu(Viewport viewport) {
        super(Input.Keys.F2);

        this.viewport = viewport;

        addOption(new MenuOption(() -> "Tool: " + tool.getDisplayName(), this::cycleTool));
    }

    @Override
    public void controls() {
        super.controls();

        // no default branch, so adding a tool to EditorTool is a compile error here rather than a
        // silently ignored mode
        switch (tool) {
            case POLYGON -> polygonControls();
            case DELETE -> deleteControls();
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
            addVertexAtCursor();
        }
        if (Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)) {
            // discard the in-progress (possibly still empty) solid rather than
            // registering another empty placeholder solid
            discardInProgress();
        }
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

        currentSolid = null;
        clearDeleteTarget();
        deleteCursor = null;
        polygonCursor = null;
    }

    private void addVertexAtCursor() {
        // only register a solid with Solids once it is actually going to have a vertex,
        // so an abandoned/never-started polygon never ends up as an empty solid
        if (currentSolid == null) {
            currentSolid = Solids.createSolid();
        }

        // a copy, not polygonCursor itself: the field is overwritten every frame, and a placed
        // vertex must not alias live cursor state
        currentSolid.addVertex(new Vector2(polygonCursor));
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

        Line2 aiming = new Line2(placedVertices.get(placedVertices.size() - 1), cursor);
        if (placedVertices.size() == 1) {
            // the closing line would be the aiming line reversed - one segment, drawn once
            return List.of(aiming);
        }

        return List.of(aiming, new Line2(cursor, placedVertices.get(0)));
    }

    @Override
    public void draw(Batch batch, Viewport viewport, ShapeRenderer shapeRenderer, BitmapFont font) {

        super.draw(batch, viewport, shapeRenderer, font);

        // drawn per active tool, independent of Menus.isSelected(this) - controls() (and the clicks
        // it handles) runs every frame regardless of whether this menu is open, so gating rendering
        // on selection would let a click act with nothing shown on screen.
        //
        // no default branch, for the same reason as the controls() dispatch above
        switch (tool) {
            case POLYGON -> drawPolygonPreview(shapeRenderer);
            case DELETE -> drawDeleteHighlight(shapeRenderer);
            case NONE -> { }
        }
    }

    private void drawPolygonPreview(ShapeRenderer shapeRenderer) {

        if (currentSolid == null || polygonCursor == null) {
            return;
        }

        // getShape() applies the solid's position transform; getBaseVertices() does not. A solid the
        // editor creates sits at (0, 0) so the two coincide today - draw from the transformed shape
        // anyway rather than depending on that. Called once per frame: getShape() deep-copies.
        List<Vector2> vertices = currentSolid.getShape().getVertices();

        // set explicitly rather than relying on the default: super.draw()'s background leaves the
        // colour at a translucent white while this menu is open, and the delete branch would leave
        // it red if the branches were ever reordered
        shapeRenderer.setColor(Color.WHITE);
        previewSegments(vertices, polygonCursor)
                .forEach(segment -> shapeRenderer.line(segment.vector1, segment.vector2));
        vertices.forEach(vertex -> drawCross(shapeRenderer, vertex));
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

    private static void drawCross(ShapeRenderer shapeRenderer, Vector2 at) {
        // ShapeType.Line cannot fill a circle, and a polyline circle costs a line per segment. A
        // cross stays legible at any zoom for two lines.
        shapeRenderer.line(at.x - CROSS, at.y, at.x + CROSS, at.y);
        shapeRenderer.line(at.x, at.y - CROSS, at.x, at.y + CROSS);
    }

}
