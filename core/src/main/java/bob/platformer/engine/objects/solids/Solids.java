package bob.platformer.engine.objects.solids;

import bob.platformer.engine.ecs.SolidRef;
import bob.platformer.engine.physics.EdgeTable;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.EarClippingTriangulator;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.IntArray;
import com.badlogic.gdx.utils.ShortArray;
import util.geometry.Line2;

import java.util.ArrayList;
import java.util.List;

public final class Solids {
    // singleton containing all references to solids. The actual entity/component storage lives in
    // PhysicsWorld's ECS World - this class is a thin, Solid-shaped view over it. Unlike the old
    // static List<Solid>, PhysicsWorld's World is constructed eagerly at field-declaration time (see
    // PhysicsWorld.world), so there is no lazy-init ordering hazard here (docs/code-review-report.md
    // #4).

    private static final Solids INSTANCE = new Solids();

    // length of each arrowhead stroke, in world units, and the cosine/sine of the 20 degrees it is
    // splayed off the edge direction. Precomputed: this runs per edge per frame.
    private static final float ARROW = .1f;
    private static final float ARROW_COS = (float) Math.cos(Math.toRadians(20));
    private static final float ARROW_SIN = (float) Math.sin(Math.toRadians(20));

    private static final EarClippingTriangulator TRIANGULATOR = new EarClippingTriangulator();

    private static boolean wireframeEnabled = false;

    private Solids() {
    }

    public static boolean isWireframeEnabled() {
        return wireframeEnabled;
    }

    public static void setWireframeEnabled(boolean enabled) {
        wireframeEnabled = enabled;
    }

    public static Solids getInstance() {
        return INSTANCE;
    }

    public List<Solid> getSolids() {
        IntArray entities = PhysicsWorld.getInstance().world().entitiesWith(SolidRef.class);
        List<Solid> solids = new ArrayList<>(entities.size);
        for (int i = 0; i < entities.size; i++) {
            solids.add(PhysicsWorld.getInstance().world().get(entities.get(i), SolidRef.class).solid);
        }
        return solids;
    }

    public static void clearSolids() {
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        IntArray entities = physicsWorld.world().entitiesWith(SolidRef.class);
        for (int i = 0; i < entities.size; i++) {
            physicsWorld.forgetSolid(entities.get(i));
            physicsWorld.world().destroyEntity(entities.get(i));
        }
        physicsWorld.markTopologyDirty();
    }

    /**
     * Removes a single solid: prunes its remembered sync position, drops its entity (and with it its
     * {@code SolidRef} and {@code EdgeBlockRef}), and marks topology dirty so the next
     * {@code syncSolids} rebuilds the edge table without it.
     *
     * <p>The full rebuild is a decision, not laziness. {@code PhysicsWorld.rebuildAllEdges} clears
     * the table and re-appends from the now-shorter solid list, recomputing every solid's
     * {@code EdgeBlockRef} as it goes - the path every vertex placement in the editor already
     * exercises. Compacting {@code EdgeTable} in place would mean shifting every later block,
     * patching every {@code EdgeBlockRef}, and patching every particle's contact, for no benefit at
     * editor-time scale: the rebuild is {@code O(total edges)} on a level with tens of solids, once,
     * on a click.
     *
     * <p>{@code forgetSolid} runs before {@code destroyEntity} because the entity id is read from the
     * solid; nothing unbinds it, so the inverse order works today but reads as though it might not.
     * {@code markTopologyDirty} is idempotent, so destroying several solids in a loop needs no
     * batching.
     *
     * <p>Destroying a solid twice, or one that was never registered, is a no-op.
     */
    public static void destroySolid(Solid solid) {
        if (solid == null || solid.getEntity() == Solid.UNBOUND_ENTITY) {
            return;
        }
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.forgetSolid(solid.getEntity());
        physicsWorld.world().destroyEntity(solid.getEntity());
        physicsWorld.markTopologyDirty();
    }

    public static Solid createSolid() {
        Solid solid = new Solid();
        registerSolid(solid);
        return solid;
    }

    public static OscillatingSquare createOscillatingSquare() {
        OscillatingSquare solid = new OscillatingSquare();
        registerSolid(solid);
        return solid;
    }

    private static void registerSolid(Solid solid) {
        int entity = PhysicsWorld.getInstance().world().createEntity();
        solid.bindEntity(entity);
        PhysicsWorld.getInstance().world().set(entity, new SolidRef(solid));
        PhysicsWorld.getInstance().markTopologyDirty();
    }

    public static void logic() {
        getInstance().getSolids().forEach(Solid::logic);
    }

    public static void drawWireframe(ShapeRenderer lineShapeRenderer) {
        if (wireframeEnabled) {
            EdgeTable edges = PhysicsWorld.getInstance().edges();
            for (int row = 0; row < edges.rowCount(); row++) {
                float x1 = edges.x1(row);
                float y1 = edges.y1(row);
                float x2 = edges.x2(row);
                float y2 = edges.y2(row);

                lineShapeRenderer.line(x1, y1, x2, y2);
                // the arrowhead makes the winding visible rather than merely stated: without it a
                // counter-clockwise solid, which the sweep cannot be hit from outside, is drawn exactly
                // like a correct one. No colour is set here - see the note on this method's caller.
                arrowhead(x1, y1, x2, y2)
                    .forEach(stroke -> lineShapeRenderer.line(stroke.vector1, stroke.vector2));
            }
        }
    }

    public static void drawFill(ShapeRenderer fillShapeRenderer) {
        fillShapeRenderer.setColor(Color.DARK_GRAY);
        for (Solid solid : getInstance().getSolids()) {
            List<Vector2> vertices = solid.getShape().getVertices();
            if (vertices.size() < 3) {
                continue;
            }

            FloatArray floats = new FloatArray(vertices.size() * 2);
            vertices.forEach(vertex -> floats.addAll(vertex.x, vertex.y));
            ShortArray triangles = TRIANGULATOR.computeTriangles(floats);

            for (int i = 0; i < triangles.size; i += 3) {
                int a = triangles.get(i) * 2;
                int b = triangles.get(i + 1) * 2;
                int c = triangles.get(i + 2) * 2;
                fillShapeRenderer.triangle(
                        floats.get(a), floats.get(a + 1),
                        floats.get(b), floats.get(b + 1),
                        floats.get(c), floats.get(c + 1));
            }
        }
    }

    /**
     * The two strokes of an edge's direction arrowhead: both start at the edge's midpoint and run
     * back along it, splayed {@code ±20°}, so the arrow points the way the edge is wound. Empty for a
     * zero-length edge, which has no direction to point.
     *
     * <p>Package-private, and pure, so what the arrowhead *is* can be pinned by a test without a
     * ShapeRenderer in play - the same reason as {@code EditorMenu.previewSegments}.
     */
    static List<Line2> arrowhead(float x1, float y1, float x2, float y2) {

        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt((dx * dx) + (dy * dy));
        if (length == 0f) {
            return List.of();
        }

        float ux = (dx / length) * ARROW;
        float uy = (dy / length) * ARROW;
        Vector2 mid = new Vector2((x1 + x2) / 2f, (y1 + y2) / 2f);

        // mid *minus* the rotated forward vector: subtracting is what makes the strokes trail the
        // midpoint rather than lead it. Done in scalars rather than with Vector2.rotateDeg, which
        // rotates in place and would need a cpy() per stroke to avoid corrupting the direction.
        return List.of(
                new Line2(mid, new Vector2(
                        mid.x - ((ux * ARROW_COS) - (uy * ARROW_SIN)),
                        mid.y - ((ux * ARROW_SIN) + (uy * ARROW_COS)))),
                new Line2(mid.cpy(), new Vector2(
                        mid.x - ((ux * ARROW_COS) + (uy * ARROW_SIN)),
                        mid.y - ((uy * ARROW_COS) - (ux * ARROW_SIN)))));
    }

}
