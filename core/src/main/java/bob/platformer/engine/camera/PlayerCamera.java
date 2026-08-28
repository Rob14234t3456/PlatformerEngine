package bob.platformer.engine.camera;

import bob.platformer.engine.ecs.ParticleRef;
import bob.platformer.engine.ecs.World;
import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.physics.ParticleTable;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.IntArray;
import com.badlogic.gdx.utils.viewport.Viewport;

public class PlayerCamera {

    private static final float FOLLOW_STIFFNESS = 6f;

    public static final float VERTICAL_BIAS = .75f;

    private final Viewport viewport;
    private final Deadzone deadzone = new Deadzone();
    private final Vector2 position = new Vector2();
    private final Vector2 focus = new Vector2();
    private final Vector2 target = new Vector2();
    private final Vector2 targetPosition = new Vector2();
    private final IntArray targetEntities = new IntArray();

    public PlayerCamera(Viewport viewport) {
        this.viewport = viewport;
    }

    public void update(float delta) {
        if (!Player.hasInstance()) {
            return;
        }

        Camera camera = viewport.getCamera();
        position.set(camera.position.x, camera.position.y);

        computeFocus(focus);
        deadzone.solve(position, focus.x, focus.y, target);
        clampToBounds(target);

        Vector2 next = Damping.towards(position, target, FOLLOW_STIFFNESS, delta);
        camera.position.set(next.x, next.y, 0f);
        camera.update();
    }

    public void snapToTarget() {
        if (!Player.hasInstance()) {
            return;
        }

        computeFocus(focus);
        target.set(focus);
        clampToBounds(target);

        Camera camera = viewport.getCamera();
        camera.position.set(target.x, target.y, 0f);
        camera.update();
    }

    private void computeFocus(Vector2 out) {
        World world = PhysicsWorld.getInstance().world();
        world.entitiesWithInto(CameraTarget.class, targetEntities);

        float sumX = 0f;
        float sumY = 0f;
        float sumWeight = 0f;

        for (int i = 0; i < targetEntities.size; i++) {
            int entity = targetEntities.get(i);
            CameraTarget cameraTarget = world.get(entity, CameraTarget.class);
            if (!cameraTarget.active || cameraTarget.weight <= 0f || !resolvePosition(entity, targetPosition)) {
                continue;
            }
            sumX += (targetPosition.x + cameraTarget.offsetX) * cameraTarget.weight;
            sumY += (targetPosition.y + cameraTarget.offsetY) * cameraTarget.weight;
            sumWeight += cameraTarget.weight;
        }

        if (sumWeight > 0f) {
            out.set(sumX / sumWeight, sumY / sumWeight + VERTICAL_BIAS);
        }
    }

    private boolean resolvePosition(int entity, Vector2 out) {
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        ParticleRef particleRef = physicsWorld.world().get(entity, ParticleRef.class);
        if (particleRef == null) {
            return false;
        }
        ParticleTable particles = physicsWorld.particles();
        out.set(particles.x(particleRef.row), particles.y(particleRef.row));
        return true;
    }

    private void clampToBounds(Vector2 target) {
    }
}
