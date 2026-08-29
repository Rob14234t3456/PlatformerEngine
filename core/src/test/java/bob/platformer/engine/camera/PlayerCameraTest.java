package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import static bob.platformer.engine.camera.PlayerCamera.VERTICAL_BIAS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static testsupport.Grounding.ground;

class PlayerCameraTest extends AcceptanceTest {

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
        ground(player);
        return player;
    }

    private void placeCameraAt(float x, float y) {
        camera().position.set(x, y, 0f);
        camera().update();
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

    @Test
    void stationaryPlayerLeavesTheCameraExactlyWhereItStarted() {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);

        run(2f, 1f / 60f);

        assertThat(camera().position.x).isEqualTo(12f);
        assertThat(camera().position.y).isEqualTo(12f);
        assertThat(camera().position.z).isEqualTo(0f);
    }

    @Test
    void movementInsideTheDeadzoneDoesNotLeakIntoTheCameraPosition() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);

        for (int i = 0; i < 600; i++) {
            float offset = (i % 2 == 0 ? 1f : -1f) * Deadzone.HALF_WIDTH * .9f;
            player.setPosition(12f + offset, 12f);
            playerCamera.update(1f / 60f);
        }

        assertThat(camera().position.x).isEqualTo(12f);
        assertThat(camera().position.y).isEqualTo(12f);
    }

    @Test
    void movingThePlayerFarRightConvergesOnTheSolvedTarget() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        player.setPosition(32f, 12f);

        run(2f, 1f / 60f);

        assertThat(camera().position.x).isCloseTo(32f - Deadzone.HALF_WIDTH, within(1e-3f));
    }

    @Test
    void movingThePlayerFarRightApproachesMonotonicallyWithoutOvershoot() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        player.setPosition(32f, 12f);

        float solvedTarget = 32f - Deadzone.HALF_WIDTH;
        float previous = camera().position.x;
        for (int i = 0; i < 120; i++) {
            playerCamera.update(1f / 60f);
            float current = camera().position.x;
            assertThat(current).isGreaterThanOrEqualTo(previous);
            assertThat(current).isLessThanOrEqualTo(solvedTarget + 1e-4f);
            previous = current;
        }
    }

    @Test
    void verticalSettleIsBiasedAboveThePlayerByVerticalBias() {
        createPlayerAt(12f, 12f);

        placeCameraAt(12f, -40f);
        run(6f, 1f / 240f);
        float fromBelow = camera().position.y;

        placeCameraAt(12f, 44f);
        run(6f, 1f / 240f);
        float fromAbove = camera().position.y;

        assertThat(fromBelow).isCloseTo(12f + VERTICAL_BIAS - Deadzone.HALF_HEIGHT, within(1e-3f));
        assertThat(fromAbove).isCloseTo(12f + VERTICAL_BIAS + Deadzone.HALF_HEIGHT, within(1e-3f));
        assertThat((fromBelow + fromAbove) * .5f).isCloseTo(12f + VERTICAL_BIAS, within(1e-3f));
        assertThat((fromBelow + fromAbove) * .5f).isNotCloseTo(12f, within(1e-3f));
    }

    @Test
    void theSameSimulatedTimeLandsInTheSamePlaceAtDifferentFrameRates() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        player.setPosition(32f, 19f);

        run(1f, 1f / 60f);
        float coarseX = camera().position.x;
        float coarseY = camera().position.y;

        placeCameraAt(12f, 12f);
        run(1f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(coarseX, within(1e-3f));
        assertThat(camera().position.y).isCloseTo(coarseY, within(1e-3f));
    }

    @Test
    void updateDoesNothingWhenThereIsNoPlayer() {
        placeCameraAt(12f, 12f);

        assertThat(Player.hasInstance()).isFalse();

        run(2f, 1f / 60f);

        assertThat(camera().position.x).isEqualTo(12f);
        assertThat(camera().position.y).isEqualTo(12f);
        assertThat(Player.hasInstance()).isFalse();
    }

    @Test
    void snapToTargetPlacesTheCameraOnTheTargetImmediately() {
        createPlayerAt(12f, 12f);
        placeCameraAt(-30f, 40f);

        playerCamera.snapToTarget();

        assertThat(camera().position.x).isEqualTo(12f);
        assertThat(camera().position.y).isEqualTo(12f + VERTICAL_BIAS);
        assertThat(camera().position.z).isEqualTo(0f);
    }

    @Test
    void aSnappedCameraIsAlreadyAtRestSoTheNextUpdateDoesNotMoveIt() {
        createPlayerAt(12f, 12f);
        placeCameraAt(-30f, 40f);

        playerCamera.snapToTarget();
        float snappedX = camera().position.x;
        float snappedY = camera().position.y;

        run(2f, 1f / 60f);

        assertThat(camera().position.x).isEqualTo(snappedX);
        assertThat(camera().position.y).isEqualTo(snappedY);
    }

    @Test
    void snapAppliesTheVerticalBiasSoSettlingDoesNotDriftVertically() {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);

        playerCamera.snapToTarget();
        run(4f, 1f / 240f);

        assertThat(camera().position.y).isCloseTo(12f + VERTICAL_BIAS, within(1e-4f));
    }

    @Test
    void snapCentresThePlayerInTheDeadzoneRatherThanLeavingItAtTheEdge() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        player.setPosition(32f, 12f);

        playerCamera.snapToTarget();

        assertThat(camera().position.x).isEqualTo(32f);
        assertThat(camera().position.x).isNotEqualTo(32f - Deadzone.HALF_WIDTH);
        assertThat(new Deadzone().contains(
                new Vector2(camera().position.x, camera().position.y), 32f, 12f + VERTICAL_BIAS)).isTrue();
    }

    @Test
    void snapToTargetDoesNothingWhenThereIsNoPlayer() {
        placeCameraAt(12f, 12f);

        assertThat(Player.hasInstance()).isFalse();

        playerCamera.snapToTarget();

        assertThat(camera().position.x).isEqualTo(12f);
        assertThat(camera().position.y).isEqualTo(12f);
        assertThat(Player.hasInstance()).isFalse();
    }
}
