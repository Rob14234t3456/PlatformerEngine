package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class LookAheadTest extends AcceptanceTest {

    private static final float FOLLOW_STIFFNESS = 6f;
    private static final float LOOK_AHEAD_DISTANCE = 2f;
    private static final float FULL_OFFSET =
            LOOK_AHEAD_DISTANCE + Deadzone.HALF_WIDTH + Player.MOVE_SPEED / FOLLOW_STIFFNESS;

    private Viewport viewport;
    private PlayerCamera playerCamera;

    @BeforeEach
    void createCamera() {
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

    private static float offsetAt(float velocityX) {
        return MathUtils.clamp(velocityX / Player.MOVE_SPEED, -1f, 1f) * FULL_OFFSET;
    }

    private void run(float seconds, float delta) {
        int steps = Math.round(seconds / delta);
        for (int i = 0; i < steps; i++) {
            playerCamera.update(delta);
        }
    }

    @Test
    void atRestTheOffsetSettlesToZeroAndTheCameraDoesNotMove() {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);

        run(3f, 1f / 60f);

        assertThat(playerCamera.getFocus().x).isCloseTo(12f, within(1e-3f));
        assertThat(camera().position.x).isEqualTo(12f);
        assertThat(camera().position.y).isEqualTo(12f);
    }

    @Test
    void runningRightAtTheReferenceSpeedSettlesTheOffsetAtTheFullDistance() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        player.setVelocity(Player.MOVE_SPEED, 0f);

        run(5f, 1f / 60f);

        assertThat(playerCamera.getFocus().x).isCloseTo(12f + offsetAt(Player.MOVE_SPEED), within(1e-2f));
    }

    @Test
    void runningRightAtTwiceTheReferenceSpeedIsCappedAtTheFullDistance() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        player.setVelocity(Player.MOVE_SPEED * 2f, 0f);

        run(5f, 1f / 60f);

        assertThat(playerCamera.getFocus().x).isCloseTo(12f + FULL_OFFSET, within(1e-2f));
    }

    @Test
    void runningLeftSettlesTheOffsetAtTheNegativeDistance() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        player.setVelocity(-Player.MOVE_SPEED, 0f);

        run(5f, 1f / 60f);

        assertThat(playerCamera.getFocus().x).isCloseTo(12f - FULL_OFFSET, within(1e-2f));
    }

    @Test
    void runningAtHalfTheReferenceSpeedSettlesAtHalfTheDistance() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        player.setVelocity(Player.MOVE_SPEED * .5f, 0f);

        run(5f, 1f / 60f);

        assertThat(playerCamera.getFocus().x).isCloseTo(12f + offsetAt(Player.MOVE_SPEED * .5f), within(1e-2f));
    }

    @Test
    void aDirectionReversalMovesTheCameraAcrossWithoutAnyLargeSingleFrameJump() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        player.setVelocity(8f, 0f);
        run(4f, 1f / 60f);

        player.setVelocity(-8f, 0f);
        float previous = camera().position.x;
        for (int i = 0; i < 240; i++) {
            playerCamera.update(1f / 60f);
            float current = camera().position.x;
            assertThat(Math.abs(current - previous)).isLessThan(0.15f);
            previous = current;
        }
        assertThat(playerCamera.getFocus().x).isCloseTo(12f + offsetAt(-8f), within(1e-2f));
    }

    @Test
    void theSameSimulatedTimeReachesTheSameOffsetAtDifferentFrameRates() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        player.setVelocity(6f, 0f);

        run(2f, 1f / 50f);
        float coarse = playerCamera.getFocus().x;

        createCamera();
        Player.setInstanceForTesting(player);
        placeCameraAt(12f, 12f);
        run(2f, 1f / 240f);

        assertThat(playerCamera.getFocus().x).isCloseTo(coarse, within(1e-2f));
    }
}
