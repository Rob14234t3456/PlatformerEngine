package bob.platformer.engine.objects.solids;

import bob.platformer.engine.ecs.SolidRef;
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
        getInstance().getSolids().forEach(solid -> solid.drawDebug(shapeRenderer));
    }

}
