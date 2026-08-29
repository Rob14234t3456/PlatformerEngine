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

class FallPanTest extends AcceptanceTest {

    private static final float FALL_PAN_EXTRA_BIAS = 1.5f;
    private static final float FALL_PAN_SPEED_THRESHOLD = 10f;
    private static final float GRAVITY = -12f;
    private static final float STEP = 1f / 60f;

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

    private void run(float seconds, float delta) {
        int steps = Math.round(seconds / delta);
        for (int i = 0; i < steps; i++) {
            playerCamera.update(delta);
        }
    }

    private float fallPan(Player player) {
        return player.getY() + VERTICAL_BIAS - playerCamera.getFocus().y;
    }

    @Test
    void anOrdinaryJumpArcNeverProducesAnyOffset() {
        Player player = createPlayerAt(12f, 12f);
        playerCamera.snapToTarget();

        float airtime = -2f * JUMP_SPEED / GRAVITY;
        int steps = Math.round(airtime / STEP);
        for (int i = 0; i <= steps; i++) {
            float t = i * STEP;
            player.setPosition(12f, 12f + JUMP_SPEED * t + .5f * GRAVITY * t * t);
            player.setVelocity(0f, JUMP_SPEED + GRAVITY * t);
            playerCamera.update(STEP);

            assertThat(playerCamera.getSmoothedVelocity().y).isGreaterThan(-FALL_PAN_SPEED_THRESHOLD);
            assertThat(fallPan(player)).isEqualTo(0f);
        }
    }

    @Test
    void aSustainedFallPastTheThresholdRampsTheOffsetToTheFullBias() {
        Player player = createPlayerAt(12f, 12f);
        player.setVelocity(0f, -2f * FALL_PAN_SPEED_THRESHOLD);

        run(5f, STEP);

        assertThat(fallPan(player)).isCloseTo(FALL_PAN_EXTRA_BIAS, within(1e-2f));
    }

    @Test
    void fallingFarFasterThanTheThresholdDoesNotExceedTheFullBias() {
        Player player = createPlayerAt(12f, 12f);
        player.setVelocity(0f, -10f * FALL_PAN_SPEED_THRESHOLD);

        run(5f, STEP);

        assertThat(fallPan(player)).isLessThanOrEqualTo(FALL_PAN_EXTRA_BIAS + 1e-3f);
        assertThat(fallPan(player)).isCloseTo(FALL_PAN_EXTRA_BIAS, within(1e-2f));
    }

    @Test
    void aFallJustPastTheThresholdRampsOnlyPartOfTheWay() {
        Player player = createPlayerAt(12f, 12f);
        player.setVelocity(0f, -1.5f * FALL_PAN_SPEED_THRESHOLD);

        run(5f, STEP);

        assertThat(fallPan(player)).isCloseTo(FALL_PAN_EXTRA_BIAS * .5f, within(1e-2f));
    }

    @Test
    void landingDecaysTheOffsetBackToZeroOverMoreThanOneFrame() {
        Player player = createPlayerAt(12f, 12f);
        player.setVelocity(0f, -2f * FALL_PAN_SPEED_THRESHOLD);
        run(5f, STEP);
        float panned = fallPan(player);
        assertThat(panned).isCloseTo(FALL_PAN_EXTRA_BIAS, within(1e-2f));

        player.setVelocity(0f, 0f);
        ground(player);

        playerCamera.update(STEP);
        assertThat(fallPan(player)).isCloseTo(panned, within(1e-2f));

        run(.5f, STEP);
        float midDecay = fallPan(player);
        assertThat(midDecay).isGreaterThan(0f);
        assertThat(midDecay).isLessThan(panned);

        run(5f, STEP);
        assertThat(fallPan(player)).isCloseTo(0f, within(1e-2f));
    }

    @Test
    void theOffsetIsPurelyVerticalAcrossAFall() {
        Player slowFall = createPlayerAt(12f, 12f);
        slowFall.setVelocity(6f, -1f);
        run(4f, STEP);
        float unpannedX = camera().position.x;
        assertThat(fallPan(slowFall)).isEqualTo(0f);

        createCamera();
        Player fastFall = createPlayerAt(12f, 12f);
        fastFall.setVelocity(6f, -2f * FALL_PAN_SPEED_THRESHOLD);
        run(4f, STEP);

        assertThat(fallPan(fastFall)).isCloseTo(FALL_PAN_EXTRA_BIAS, within(1e-2f));
        assertThat(camera().position.x).isCloseTo(unpannedX, within(1e-3f));
    }

    @Test
    void theRampInReachesTheSameOffsetAtDifferentFrameRates() {
        Player player = createPlayerAt(12f, 12f);
        player.setVelocity(0f, -2f * FALL_PAN_SPEED_THRESHOLD);
        run(1f, 1f / 50f);
        float coarse = fallPan(player);

        createCamera();
        Player.setInstanceForTesting(player);
        run(1f, 1f / 240f);
        float fine = fallPan(player);

        assertThat(coarse).isGreaterThan(0f);
        assertThat(fine).isCloseTo(coarse, within(1e-2f));
    }

    @Test
    void theRampOutReachesTheSameOffsetAtDifferentFrameRates() {
        Player player = createPlayerAt(12f, 12f);
        player.setVelocity(0f, -2f * FALL_PAN_SPEED_THRESHOLD);
        run(5f, 1f / 50f);
        player.setVelocity(0f, 0f);
        run(.5f, 1f / 50f);
        float coarse = fallPan(player);

        createCamera();
        Player.setInstanceForTesting(player);
        player.setVelocity(0f, -2f * FALL_PAN_SPEED_THRESHOLD);
        run(5f, 1f / 240f);
        player.setVelocity(0f, 0f);
        run(.5f, 1f / 240f);
        float fine = fallPan(player);

        assertThat(coarse).isGreaterThan(0f);
        assertThat(coarse).isLessThan(FALL_PAN_EXTRA_BIAS);
        assertThat(fine).isCloseTo(coarse, within(1e-2f));
    }
}
