package bob.platformer.engine.objects.solids;

import bob.platformer.engine.ecs.SolidRef;
import bob.platformer.engine.physics.EdgeTable;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.IntArray;

import java.util.ArrayList;
import java.util.List;

public final class Solids {
    // singleton containing all references to solids. The actual entity/component storage lives in
    // PhysicsWorld's ECS World - this class is a thin, Solid-shaped view over it. Unlike the old
    // static List<Solid>, PhysicsWorld's World is constructed eagerly at field-declaration time (see
    // PhysicsWorld.world), so there is no lazy-init ordering hazard here (docs/code-review-report.md
    // #4).

    private static final Solids INSTANCE = new Solids();

    private Solids() {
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

    public static void draw(ShapeRenderer shapeRenderer) {
        EdgeTable edges = PhysicsWorld.getInstance().edges();
        for (int row = 0; row < edges.rowCount(); row++) {
            shapeRenderer.line(edges.x1(row), edges.y1(row), edges.x2(row), edges.y2(row));
        }
    }

}
