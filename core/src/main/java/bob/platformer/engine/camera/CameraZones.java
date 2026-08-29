package bob.platformer.engine.camera;

import bob.platformer.engine.ecs.World;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.IntArray;

public final class CameraZones {

    private static final CameraZones INSTANCE = new CameraZones();

    private final IntArray buffer = new IntArray();

    private CameraZones() {
    }

    public static CameraZones getInstance() {
        return INSTANCE;
    }

    public static void clearZones() {
        World world = PhysicsWorld.getInstance().world();
        IntArray entities = world.entitiesWith(CameraZone.class);
        for (int i = 0; i < entities.size; i++) {
            world.destroyEntity(entities.get(i));
        }
    }

    public static void loadZones(Array<CameraZone> zones) {
        clearZones();
        if (zones == null) {
            return;
        }
        for (CameraZone zone : zones) {
            addZone(zone);
        }
    }

    public static void addZone(CameraZone zone) {
        World world = PhysicsWorld.getInstance().world();
        world.set(world.createEntity(), zone);
    }

    public static void removeZone(CameraZone zone) {
        World world = PhysicsWorld.getInstance().world();
        IntArray entities = world.entitiesWith(CameraZone.class);
        for (int i = 0; i < entities.size; i++) {
            if (world.get(entities.get(i), CameraZone.class) == zone) {
                world.destroyEntity(entities.get(i));
                return;
            }
        }
    }

    public static Array<CameraZone> zones() {
        World world = PhysicsWorld.getInstance().world();
        IntArray entities = world.entitiesWith(CameraZone.class);
        Array<CameraZone> result = new Array<>(entities.size);
        for (int i = 0; i < entities.size; i++) {
            result.add(world.get(entities.get(i), CameraZone.class));
        }
        return result;
    }

    public static boolean contains(CameraZone zone, float x, float y) {
        return x >= zone.x && x <= zone.x + zone.width
                && y >= zone.y && y <= zone.y + zone.height;
    }

    public CameraZone zoneAt(float x, float y) {
        World world = PhysicsWorld.getInstance().world();
        world.entitiesWithInto(CameraZone.class, buffer);
        buffer.sort();
        for (int i = 0; i < buffer.size; i++) {
            CameraZone zone = world.get(buffer.get(i), CameraZone.class);
            if (contains(zone, x, y)) {
                return zone;
            }
        }
        return null;
    }

}
