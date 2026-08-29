package bob.platformer.engine.camera;

import bob.platformer.engine.ecs.ParticleRef;
import bob.platformer.engine.ecs.World;
import bob.platformer.engine.files.LevelLoader;
import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import bob.platformer.engine.physics.ParticleTable;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.IntArray;
import com.badlogic.gdx.utils.viewport.Viewport;

public class PlayerCamera {

    private static final float FOLLOW_STIFFNESS = 6f;

    private static final float DEFAULT_ZOOM = 1f;
    private static final float MIN_ZOOM = .5f;
    private static final float MAX_ZOOM = 2.5f;
    private static final float ZOOM_STEP = 1.25f;
    private static final float ZOOM_STIFFNESS = 8f;

    public static final float VERTICAL_BIAS = .75f;

    private static final float VELOCITY_SMOOTHING = 4f;

    private static final float LOOK_AHEAD_DISTANCE = 2f;
    private static final float LOOK_AHEAD_SPEED_REFERENCE = Player.MOVE_SPEED;
    private static final float LOOK_AHEAD_STIFFNESS = 3f;

    private static final float RISING_DEADZONE_SCALE = 3f;
    private static final float FALLING_DEADZONE_SCALE = 1.25f;
    private static final float MAX_VERTICAL_LAG = 1f;

    private static final float LANDING_SETTLE_STIFFNESS = 12f;
    private static final float SETTLE_DECAY = 4f;

    private static final float FALL_PAN_SPEED_THRESHOLD = 10f;
    private static final float FALL_PAN_EXTRA_BIAS = 1.5f;

    private static final float MAX_OFFSET = 4f;
    static final float SENSITIVITY = 1f;
    private static final float LOOK_STIFFNESS = 10f;

    private final OrthographicCamera camera;
    private final Deadzone deadzone = new Deadzone();
    private final Vector2 position = new Vector2();
    private final Vector2 focus = new Vector2();
    private final Vector2 target = new Vector2();
    private final Vector2 targetPosition = new Vector2();
    private final IntArray targetEntities = new IntArray();
    private final Rectangle confiner = new Rectangle();
    private final Vector2 smoothedVelocity = new Vector2();
    private final Vector2 rawVelocity = new Vector2();
    private final Vector2 lookOffset = new Vector2();
    private final Vector2 lookOffsetTarget = new Vector2();

    private float settleWeight;
    private boolean wasGrounded = true;
    private float lookAhead;
    private float lookAheadTarget;
    private float fallPan;
    private float zoomTarget = DEFAULT_ZOOM;
    private float playerZoomTarget = DEFAULT_ZOOM;
    private CameraZone previousZone;
    private boolean deadzoneOverlayEnabled = false;
    private boolean freeLookActive = false;
    private boolean confinedX = false;
    private boolean confinedY = false;

    public PlayerCamera(Viewport viewport) {
        this.camera = (OrthographicCamera) viewport.getCamera();
        this.camera.zoom = DEFAULT_ZOOM;
        populateConfiner();
    }

    public void update(float delta) {
        if (!Player.hasInstance()) {
            return;
        }

        if (Player.getInstance().getRow() < PhysicsWorld.getInstance().particles().rowCount()) {
            rawVelocity.set(Player.getInstance().getVx(), Player.getInstance().getVy());
            Damping.towards(smoothedVelocity, rawVelocity, VELOCITY_SMOOTHING, delta);
        }

        arbitrateZoom();
        camera.zoom = Damping.towards(camera.zoom, zoomTarget, ZOOM_STIFFNESS, delta);

        boolean grounded = Player.getInstance().isGrounded();
        if (grounded && !wasGrounded) {
            settleWeight = 1f;
        }
        wasGrounded = grounded;
        settleWeight = Damping.towards(settleWeight, 0f, SETTLE_DECAY, delta);

        float verticalScale = grounded ? 1f : airborneDeadzoneScale();
        deadzone.halfWidth = Deadzone.HALF_WIDTH * camera.zoom;
        deadzone.halfHeight = Deadzone.HALF_HEIGHT * camera.zoom * verticalScale;

        position.set(camera.position.x, camera.position.y);

        float fallSpeed = -smoothedVelocity.y;
        float fallRatio = MathUtils.clamp(
                (fallSpeed - FALL_PAN_SPEED_THRESHOLD) / FALL_PAN_SPEED_THRESHOLD,
                0f,
                1f);
        fallPan = Damping.towards(fallPan, fallRatio * FALL_PAN_EXTRA_BIAS, LOOK_AHEAD_STIFFNESS, delta);

        computeFocus(focus);
        Damping.towards(lookOffset, lookOffsetTarget, LOOK_STIFFNESS, delta);
        focus.add(lookOffset);
        float speedRatio = MathUtils.clamp(smoothedVelocity.x / LOOK_AHEAD_SPEED_REFERENCE, -1f, 1f);
        float lagCompensation = deadzone.halfWidth + LOOK_AHEAD_SPEED_REFERENCE / FOLLOW_STIFFNESS;
        lookAheadTarget = speedRatio * (LOOK_AHEAD_DISTANCE + lagCompensation);
        lookAhead = Damping.towards(lookAhead, lookAheadTarget, LOOK_AHEAD_STIFFNESS, delta);
        focus.x += lookAhead;
        deadzone.solve(position, focus.x, focus.y, target);
        populateConfiner();
        clampToBounds(target);

        float fallStiffness = Math.max(-rawVelocity.y, 0f) / MAX_VERTICAL_LAG;
        float verticalStiffness = Math.max(
                MathUtils.lerp(FOLLOW_STIFFNESS, LANDING_SETTLE_STIFFNESS, settleWeight),
                fallStiffness);
        float nextX = Damping.towards(position.x, target.x, FOLLOW_STIFFNESS, delta);
        float nextY = Damping.towards(position.y, target.y, verticalStiffness, delta);
        camera.position.set(nextX, nextY, 0f);
        camera.update();
    }

    public void snapToTarget() {
        if (!Player.hasInstance()) {
            return;
        }

        camera.zoom = zoomTarget;

        computeFocus(focus);
        target.set(focus);
        populateConfiner();
        clampToBounds(target);

        camera.position.set(target.x, target.y, 0f);
        camera.update();
    }

    public void stepZoom(int steps) {
        float value = overridingZone() == null ? zoomTarget : playerZoomTarget;
        for (int i = 0; i < steps; i++) {
            value *= ZOOM_STEP;
        }
        for (int i = 0; i > steps; i--) {
            value /= ZOOM_STEP;
        }
        setZoomTarget(value);
    }

    public void resetZoom() {
        setZoomTarget(DEFAULT_ZOOM);
    }

    public void setZoomTarget(float value) {
        playerZoomTarget = MathUtils.clamp(value, MIN_ZOOM, MAX_ZOOM);
        if (overridingZone() == null) {
            zoomTarget = playerZoomTarget;
        }
    }

    public float getX() {
        return camera.position.x;
    }

    public float getY() {
        return camera.position.y;
    }

    public Vector2 getFocus() {
        return focus;
    }

    public void addLookOffset(float dx, float dy) {
        lookOffsetTarget.add(dx, dy).limit(MAX_OFFSET);
    }

    public void releaseLook() {
        lookOffsetTarget.setZero();
    }

    public void setFreeLookActive(boolean active) {
        freeLookActive = active;
    }

    public boolean isFreeLookActive() {
        return freeLookActive;
    }

    public boolean isDeadzoneOverlayEnabled() {
        return deadzoneOverlayEnabled;
    }

    public void toggleDeadzoneOverlay() {
        deadzoneOverlayEnabled = !deadzoneOverlayEnabled;
    }

    public void drawDebug(ShapeRenderer shapeRenderer) {
        if (!deadzoneOverlayEnabled) {
            return;
        }
        shapeRenderer.rect(
                camera.position.x - deadzone.halfWidth,
                camera.position.y - deadzone.halfHeight,
                deadzone.halfWidth * 2f,
                deadzone.halfHeight * 2f);
    }

    public Vector2 getSmoothedVelocity() {
        return smoothedVelocity;
    }

    public float getZoom() {
        return camera.zoom;
    }

    public float getZoomTarget() {
        return zoomTarget;
    }

    protected float verticalBias() {
        CameraZone zone = activeZone();
        if (zone != null && zone.hasVerticalBias) {
            return zone.verticalBias;
        }
        return LevelLoader.getLevelProperties().verticalBias;
    }

    private CameraZone activeZone() {
        if (!Player.hasInstance()) {
            return null;
        }
        Player player = Player.getInstance();
        if (player.getRow() >= PhysicsWorld.getInstance().particles().rowCount()) {
            return null;
        }
        return CameraZones.getInstance().zoneAt(player.getX(), player.getY());
    }

    private CameraZone overridingZone() {
        CameraZone zone = activeZone();
        return zone != null && zone.hasZoom && zone.zoomControl == ZoomControl.OVERRIDE ? zone : null;
    }

    private void arbitrateZoom() {
        CameraZone zone = activeZone();
        boolean entering = zone != previousZone;

        if (zone != null && zone.hasZoom) {
            if (zone.zoomControl == ZoomControl.OVERRIDE || entering) {
                zoomTarget = MathUtils.clamp(zone.zoom, MIN_ZOOM, MAX_ZOOM);
            }
        } else if (entering && previousZone != null) {
            zoomTarget = playerZoomTarget;
        }
        previousZone = zone;
    }

    private float airborneDeadzoneScale() {
        float risingRatio = MathUtils.clamp(rawVelocity.y / Player.JUMP_SPEED, 0f, 1f);
        return MathUtils.lerp(FALLING_DEADZONE_SCALE, RISING_DEADZONE_SCALE, risingRatio);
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
            out.set(sumX / sumWeight, sumY / sumWeight + verticalBias() - fallPan);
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

    private void populateConfiner() {
        Rectangle declared = LevelLoader.getLevelProperties().bounds;
        if (declared != null) {
            confiner.set(declared);
            confinedX = true;
            confinedY = true;
            return;
        }
        populateGeometryConfiner();
    }

    private void populateGeometryConfiner() {
        boolean any = false;
        for (Solid solid : Solids.getInstance().getSolids()) {
            Vector2 offset = solid.getPosition();
            for (Vector2 vertex : solid.getBaseVertices()) {
                float x = vertex.x + offset.x;
                float y = vertex.y + offset.y;
                if (any) {
                    confiner.merge(x, y);
                } else {
                    confiner.set(x, y, 0f, 0f);
                    any = true;
                }
            }
        }
        if (!any) {
            confinedX = false;
            confinedY = false;
            return;
        }

        float halfWidth = camera.viewportWidth * camera.zoom * .5f;
        float halfHeight = camera.viewportHeight * camera.zoom * .5f;
        confinedX = confiner.width >= halfWidth * 2f;
        confinedY = confiner.height >= halfHeight * 2f;
        confiner.set(
                confiner.x - halfWidth,
                confiner.y - halfHeight,
                confiner.width + halfWidth * 2f,
                confiner.height + halfHeight * 2f);
    }

    private void clampToBounds(Vector2 target) {
        if (!confinedX && !confinedY) {
            return;
        }

        float halfWidth = camera.viewportWidth * camera.zoom * .5f;
        float halfHeight = camera.viewportHeight * camera.zoom * .5f;

        if (confinedX) {
            float minX = confiner.x + halfWidth;
            float maxX = confiner.x + confiner.width - halfWidth;
            target.x = minX > maxX
                    ? confiner.x + confiner.width * .5f
                    : MathUtils.clamp(target.x, minX, maxX);
        }

        if (confinedY) {
            float minY = confiner.y + halfHeight;
            float maxY = confiner.y + confiner.height - halfHeight;
            target.y = minY > maxY
                    ? confiner.y + confiner.height * .5f
                    : MathUtils.clamp(target.y, minY, maxY);
        }
    }
}
