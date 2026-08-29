package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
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
import static bob.platformer.engine.objects.particles.player.Player.JUMP_SPEED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static testsupport.Grounding.ground;

class VerticalFollowTest extends AcceptanceTest {

    private static final float GRAVITY = -12f;
    private static final float STEP = 1f / 240f;
    private static final float FALLING_DEADZONE_SCALE = 1.25f;
    private static final float AIRBORNE_HALF_HEIGHT = Deadzone.HALF_HEIGHT * FALLING_DEADZONE_SCALE;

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

    private void placeCameraAt(float x, float y) {
        camera().position.set(x, y, 0f);
        camera().update();
    }

    private Camera camera() {
        return viewport.getCamera();
    }

    private void run(float seconds) {
        int steps = Math.round(seconds / STEP);
        for (int i = 0; i < steps; i++) {
            playerCamera.update(STEP);
        }
    }

    @Test
    void aGroundedPlayerClimbingAStaircaseIsFollowedVertically() {
        Player player = createPlayerAt(12f, 12f);
        ground(player);
        playerCamera.snapToTarget();

        for (float step = 13f; step <= 15f; step += 1f) {
            player.setPosition(12f, step);
            run(2f);
        }

        assertThat(camera().position.y)
            .isCloseTo(15f + VERTICAL_BIAS - Deadzone.HALF_HEIGHT, within(1e-3f));
    }

    @Test
    void aJumpStraightUpAndBackDownSettlesBackToTheRestingHeightOnLanding() {
        Player player = createPlayerAt(12f, 12f);
        playerCamera.snapToTarget();
        assertThat(player.isGrounded()).isFalse();

        float resting = camera().position.y;
        float airtime = -2f * JUMP_SPEED / GRAVITY;
        float peakOffset = 0f;
        float peakCameraRise = 0f;

        int steps = Math.round(airtime / STEP);
        for (int i = 0; i <= steps; i++) {
            float t = i * STEP;
            float offset = JUMP_SPEED * t + .5f * GRAVITY * t * t;
            peakOffset = Math.max(peakOffset, offset);
            player.setPosition(12f, 12f + offset);
            playerCamera.update(STEP);

            peakCameraRise = Math.max(peakCameraRise, camera().position.y - resting);
            assertThat(camera().position.y - resting).isLessThanOrEqualTo(peakOffset);
        }

        assertThat(peakOffset).isGreaterThan(AIRBORNE_HALF_HEIGHT);
        assertThat(peakCameraRise).isGreaterThan(.5f);

        run(4f);

        assertThat(camera().position.y)
            .isCloseTo(resting + AIRBORNE_HALF_HEIGHT, within(1e-3f));

        ground(player);
        run(4f);

        assertThat(camera().position.y)
            .isCloseTo(resting + Deadzone.HALF_HEIGHT, within(1e-3f));
        assertThat(camera().position.x).isCloseTo(12f, within(1e-4f));
    }

    @Test
    void aFallDeeperThanTheAirborneDeadzoneIsStillFollowed() {
        Player player = createPlayerAt(12f, 12f);
        playerCamera.snapToTarget();
        assertThat(player.isGrounded()).isFalse();

        float resting = camera().position.y;
        player.setPosition(12f, 6f);
        run(6f);

        assertThat(camera().position.y).isLessThan(resting);
        assertThat(camera().position.y)
            .isCloseTo(6f + VERTICAL_BIAS + AIRBORNE_HALF_HEIGHT, within(1e-3f));
    }

    @Test
    void aSettledCameraSitsVerticalBiasAboveTheGroundedPlayer() {
        Player player = createPlayerAt(12f, 12f);
        ground(player);

        placeCameraAt(12f, 5f);
        run(6f);
        float fromBelow = camera().position.y;

        placeCameraAt(12f, 19f);
        run(6f);
        float fromAbove = camera().position.y;

        assertThat(fromBelow).isCloseTo(12f + VERTICAL_BIAS - Deadzone.HALF_HEIGHT, within(1e-3f));
        assertThat(fromAbove).isCloseTo(12f + VERTICAL_BIAS + Deadzone.HALF_HEIGHT, within(1e-3f));
        assertThat((fromBelow + fromAbove) * .5f).isCloseTo(12f + VERTICAL_BIAS, within(1e-3f));
        assertThat((fromBelow + fromAbove) * .5f).isNotCloseTo(12f, within(1e-3f));
    }

    @Test
    void theVerticalBiasDoesNotChangeHorizontalFollowing() {
        Player player = createPlayerAt(12f, 12f);
        ground(player);
        playerCamera.snapToTarget();

        float resting = camera().position.y;
        player.setPosition(20f, 12f);
        run(4f);

        assertThat(camera().position.x).isCloseTo(20f - Deadzone.HALF_WIDTH, within(1e-3f));
        assertThat(camera().position.y).isCloseTo(resting, within(1e-4f));
    }

    @Test
    void landingRestoresTheGroundedDeadzoneHeight() {
        Player player = createPlayerAt(12f, 12f);
        playerCamera.snapToTarget();

        float resting = camera().position.y;
        player.setPosition(12f, 14f);
        run(2f);

        assertThat(camera().position.y)
            .isCloseTo(14f + VERTICAL_BIAS - AIRBORNE_HALF_HEIGHT, within(1e-3f));

        ground(player);
        run(4f);

        assertThat(camera().position.y)
            .isCloseTo(14f + VERTICAL_BIAS - Deadzone.HALF_HEIGHT, within(1e-3f));
    }
}
