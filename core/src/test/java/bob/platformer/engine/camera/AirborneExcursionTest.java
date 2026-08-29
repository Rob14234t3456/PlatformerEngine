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

import static bob.platformer.engine.objects.particles.player.Player.JUMP_SPEED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AirborneExcursionTest extends AcceptanceTest {

    private static final float GRAVITY = -12f;
    private static final float STEP = 1f / 60f;
    private static final float START_X = 0f;
    private static final float START_Y = 400f;

    private Viewport viewport;
    private PlayerCamera playerCamera;
    private Player player;

    @BeforeEach
    void createFixture() {
        Gdx.gl = mock(GL20.class);
        Gdx.graphics = mock(Graphics.class);
        when(Gdx.graphics.getDeltaTime()).thenReturn(STEP);

        player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        createCamera();
    }

    private void createCamera() {
        viewport = new ExtendViewport(12, 8);
        viewport.update(1200, 800, true);
        playerCamera = new PlayerCamera(viewport);
    }

    private Camera camera() {
        return viewport.getCamera();
    }

    private float maxExcursion() {
        return camera().viewportHeight * .5f * .8f;
    }

    private void launch(float vy) {
        player.setPosition(START_X, START_Y);
        player.setVelocity(0f, 0f);
        playerCamera.snapToTarget();
        player.setVelocity(0f, vy);
    }

    private float excursion() {
        return Math.abs(player.getY() - camera().position.y);
    }

    private float integrate(float seconds, float delta) {
        int steps = Math.round(seconds / delta);
        float worst = 0f;
        for (int i = 0; i < steps; i++) {
            float vy = player.getVy() + GRAVITY * delta;
            player.setVelocity(player.getVx(), vy);
            player.setPosition(player.getX() + player.getVx() * delta, player.getY() + vy * delta);
            playerCamera.update(delta);
            worst = Math.max(worst, excursion());
        }
        return worst;
    }

    private float driftAtConstantSpeed(float vy, float seconds) {
        int steps = Math.round(seconds / STEP);
        float worst = 0f;
        for (int i = 0; i < steps; i++) {
            player.setVelocity(0f, vy);
            player.setPosition(player.getX(), player.getY() + vy * STEP);
            playerCamera.update(STEP);
            worst = Math.max(worst, excursion());
        }
        return worst;
    }

    private float travelBeforeTheCameraReacts(float vy) {
        createCamera();
        launch(vy);
        float startY = player.getY();
        float startCameraY = camera().position.y;

        for (int i = 0; i < 600; i++) {
            player.setVelocity(0f, vy);
            player.setPosition(player.getX(), player.getY() + vy * STEP);
            playerCamera.update(STEP);
            if (Math.abs(camera().position.y - startCameraY) > 1e-3f) {
                return Math.abs(player.getY() - startY);
            }
        }
        throw new AssertionError("the camera never reacted to a vertical speed of " + vy);
    }

    @Test
    void aLongFallKeepsThePlayerWellInsideTheViewport() {
        launch(0f);

        float worst = integrate(6f, STEP);

        assertThat(worst).isLessThan(maxExcursion());
    }

    @Test
    void anExtremeFallSpeedStillKeepsThePlayerWellInsideTheViewport() {
        launch(-80f);

        float worst = driftAtConstantSpeed(-80f, 4f);

        assertThat(worst).isLessThan(maxExcursion());
    }

    @Test
    void aFullHeightJumpKeepsThePlayerWellInsideTheViewport() {
        launch(JUMP_SPEED);

        float worst = integrate(-2f * JUMP_SPEED / GRAVITY, STEP);

        assertThat(worst).isLessThan(maxExcursion());
    }

    @Test
    void aFullHeightJumpActuallyMovesTheCamera() {
        launch(JUMP_SPEED);
        float startCameraY = camera().position.y;

        integrate(-JUMP_SPEED / GRAVITY, STEP);

        assertThat(camera().position.y - startCameraY).isGreaterThan(.25f);
    }

    @Test
    void theFallingDeadzoneIsMuchSmallerThanTheRisingOne() {
        float rising = travelBeforeTheCameraReacts(JUMP_SPEED);
        float falling = travelBeforeTheCameraReacts(-JUMP_SPEED);

        assertThat(falling).isLessThan(rising * .6f);
        assertThat(falling).isLessThan(Deadzone.HALF_HEIGHT * 2f);
        assertThat(rising).isLessThan(Deadzone.HALF_HEIGHT * 3.5f);
    }

    @Test
    void theFallExcursionIsTheSameAtDifferentFrameRates() {
        launch(0f);
        float coarse = integrate(4f, 1f / 50f);

        createCamera();
        launch(0f);
        float fine = integrate(4f, 1f / 240f);

        assertThat(fine).isCloseTo(coarse, within(.2f));
    }
}
