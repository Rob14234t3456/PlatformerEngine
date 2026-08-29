package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import static bob.platformer.engine.camera.PlayerCamera.VERTICAL_BIAS;
import static bob.platformer.engine.objects.particles.player.Player.GROUND_MEMORY_SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static testsupport.Grounding.ground;

class LandingSettleTest extends AcceptanceTest {

    private static final float FOLLOW_STIFFNESS = 6f;
    private static final float LANDING_SETTLE_STIFFNESS = 12f;
    private static final float STEP = 1f / 240f;

    private Viewport viewport;
    private PlayerCamera playerCamera;

    @BeforeEach
    void createCamera() {
        Gdx.gl = mock(GL20.class);
        Gdx.graphics = mock(Graphics.class);
        when(Gdx.graphics.getDeltaTime()).thenReturn(STEP);

        viewport = new ExtendViewport(12, 8);
        viewport.update(1280, 720, true);
        playerCamera = new PlayerCamera(viewport);
    }

    private Player createPlayerAt(float x, float y) {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setPosition(x, y);
        return player;
    }

    private Camera camera() {
        return viewport.getCamera();
    }

    private void placeCameraAt(float x, float y) {
        camera().position.set(x, y, 0f);
        camera().update();
    }

    private int stepCount(float seconds, float delta) {
        return Math.round(seconds / delta);
    }

    private void run(float seconds, float delta) {
        int steps = stepCount(seconds, delta);
        for (int i = 0; i < steps; i++) {
            playerCamera.update(delta);
        }
    }

    private void unground(Player player) {
        PhysicsWorld.getInstance().particles().clearContact(player.getRow());
        when(Gdx.graphics.getDeltaTime()).thenReturn(2f * GROUND_MEMORY_SECONDS);
        player.controls();
        when(Gdx.graphics.getDeltaTime()).thenReturn(STEP);
        assertThat(player.isGrounded()).isFalse();
    }

    private float dampedReference(float from, float to, float stiffness, int steps, float delta) {
        float value = from;
        for (int i = 0; i < steps; i++) {
            value = Damping.towards(value, to, stiffness, delta);
        }
        return value;
    }

    private Player landBelow() {
        Player player = createPlayerAt(12f, 12f);
        playerCamera.snapToTarget();
        run(.2f, STEP);
        player.setPosition(12f, 8f);
        player.setVelocity(0f, 0f);
        ground(player);
        return player;
    }

    @Test
    void landingWellBelowTheTakeOffHeightResolvesFasterThanFollowStiffnessAlone() {
        landBelow();

        float start = camera().position.y;
        float resolved = 8f + VERTICAL_BIAS + Deadzone.HALF_HEIGHT;
        assertThat(start).isCloseTo(12f + VERTICAL_BIAS, within(1e-4f));

        int steps = stepCount(.3f, STEP);
        run(.3f, STEP);

        float unsettled = dampedReference(start, resolved, FOLLOW_STIFFNESS, steps, STEP);
        float settledGap = camera().position.y - resolved;
        float unsettledGap = unsettled - resolved;

        assertThat(unsettledGap).isGreaterThan(0f);
        assertThat(settledGap).isGreaterThan(0f);
        assertThat(settledGap).isLessThan(unsettledGap * .6f);
    }

    @Test
    void landingAtTheSameHeightProducesNoVerticalMotion() {
        Player player = createPlayerAt(12f, 12f);
        playerCamera.snapToTarget();
        run(.2f, STEP);

        float before = camera().position.y;
        player.setVelocity(0f, 0f);
        ground(player);
        run(1f, STEP);

        assertThat(camera().position.y).isCloseTo(before, within(1e-4f));
    }

    @Test
    void aLandingDoesNotChangeHorizontalFollowing() {
        Player player = createPlayerAt(12f, 12f);
        float airborneOnly = driveAcrossALanding(player, false);

        createCamera();
        Player.setInstanceForTesting(player);
        unground(player);
        float withLanding = driveAcrossALanding(player, true);

        assertThat(withLanding).isCloseTo(airborneOnly, within(1e-4f));
    }

    private float driveAcrossALanding(Player player, boolean land) {
        player.setPosition(12f, 12f);
        player.setVelocity(6f, 0f);
        playerCamera.snapToTarget();

        int steps = stepCount(1f, STEP);
        for (int i = 0; i < steps; i++) {
            if (land && i == steps / 2) {
                ground(player);
            }
            player.setPosition(12f + 6f * i * STEP, 12f);
            player.setVelocity(6f, 0f);
            playerCamera.update(STEP);
        }
        return camera().position.x;
    }

    @Test
    void theVerticalStiffnessReturnsToFollowStiffnessOnceTheWindowElapses() {
        Player player = landBelow();
        run(3f, STEP);

        float start = camera().position.y;
        player.setPosition(12f, 6f);
        assertThat(player.isGrounded()).isTrue();

        int steps = stepCount(.2f, STEP);
        run(.2f, STEP);

        float resolved = 6f + VERTICAL_BIAS + Deadzone.HALF_HEIGHT;
        assertThat(camera().position.y)
            .isCloseTo(dampedReference(start, resolved, FOLLOW_STIFFNESS, steps, STEP), within(1e-3f));
    }

    @Test
    void repeatedRapidLandingsDoNotStackIntoAnEverStifferCamera() {
        Player player = createPlayerAt(12f, 18f);
        placeCameraAt(12f, 6f);

        float start = camera().position.y;
        float resolved = 18f + VERTICAL_BIAS - Deadzone.HALF_HEIGHT;
        int steps = 0;

        for (int i = 0; i < 2; i++) {
            player.setPosition(12f, 18f);
            player.setVelocity(0f, 0f);
            ground(player);
            run(.1f, STEP);
            unground(player);
            playerCamera.update(STEP);
            steps += stepCount(.1f, STEP) + 1;
        }

        float repeated = camera().position.y;
        float ceiling = dampedReference(start, resolved, LANDING_SETTLE_STIFFNESS, steps, STEP);
        float floor = dampedReference(start, resolved, FOLLOW_STIFFNESS, steps, STEP);

        assertThat(repeated).isLessThan(resolved);
        assertThat(repeated).isGreaterThan(floor);
        assertThat(repeated).isLessThan(ceiling);
    }

    @Test
    void theSettleWindowIsMeasuredInSecondsNotFrames() {
        Player player = landBelow();
        run(.3f, STEP);
        float fine = camera().position.y;

        createCamera();
        Player.setInstanceForTesting(player);
        landBelowAt(player, 1f / 50f);
        run(.3f, 1f / 50f);
        float coarse = camera().position.y;

        assertThat(fine).isLessThan(12f + VERTICAL_BIAS);
        assertThat(coarse).isCloseTo(fine, within(1e-2f));
    }

    private void landBelowAt(Player player, float delta) {
        player.setPosition(12f, 12f);
        player.setVelocity(0f, 0f);
        unground(player);
        playerCamera.snapToTarget();
        run(.2f, delta);
        player.setPosition(12f, 8f);
        player.setVelocity(0f, 0f);
        ground(player);
    }
}
