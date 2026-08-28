package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PlayerCameraZoomTest extends AcceptanceTest {

    private Viewport viewport;
    private PlayerCamera playerCamera;

    @BeforeEach
    void createCamera() {
        viewport = new ExtendViewport(12, 8);
        viewport.update(1280, 720, true);
        playerCamera = new PlayerCamera(viewport);
    }

    private void createStationaryPlayer() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setPosition(20f, 12f);
        camera().position.set(20f, 12f + PlayerCamera.VERTICAL_BIAS, 0f);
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
    void steppingOutAndBackInReturnsTheTargetToExactlyItsStartingValue() {
        float start = playerCamera.getZoomTarget();

        playerCamera.stepZoom(1);
        assertThat(playerCamera.getZoomTarget()).isNotEqualTo(start);
        playerCamera.stepZoom(-1);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(start);
    }

    @Test
    void steppingRepeatedlyOutClampsAtTheMaximumWithoutDrift() {
        for (int i = 0; i < 20; i++) {
            playerCamera.stepZoom(1);
            assertThat(playerCamera.getZoomTarget()).isLessThanOrEqualTo(2.5f);
        }

        assertThat(playerCamera.getZoomTarget()).isEqualTo(2.5f);
    }

    @Test
    void steppingRepeatedlyInClampsAtTheMinimumWithoutDrift() {
        for (int i = 0; i < 20; i++) {
            playerCamera.stepZoom(-1);
            assertThat(playerCamera.getZoomTarget()).isGreaterThanOrEqualTo(.5f);
        }

        assertThat(playerCamera.getZoomTarget()).isEqualTo(.5f);
    }

    @Test
    void steppingBackInFromTheClampAccumulatesNoError() {
        for (int i = 0; i < 20; i++) {
            playerCamera.stepZoom(1);
        }

        playerCamera.stepZoom(-1);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(2f);

        playerCamera.stepZoom(1);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(2.5f);
    }

    @Test
    void setZoomTargetOutsideTheRangeClamps() {
        playerCamera.setZoomTarget(99f);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(2.5f);

        playerCamera.setZoomTarget(-99f);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(.5f);
    }

    @Test
    void zoomConvergesTowardTheTargetWithoutOvershooting() {
        createStationaryPlayer();
        playerCamera.setZoomTarget(2f);

        float previous = playerCamera.getZoom();
        for (int i = 0; i < 240; i++) {
            playerCamera.update(1f / 60f);
            float current = playerCamera.getZoom();
            assertThat(current).isGreaterThanOrEqualTo(previous);
            assertThat(current).isLessThanOrEqualTo(2f);
            previous = current;
        }

        assertThat(playerCamera.getZoom()).isCloseTo(2f, within(1e-3f));
    }

    @Test
    void theSameSimulatedTimeReachesTheSameZoomAtDifferentFrameRates() {
        createStationaryPlayer();
        playerCamera.setZoomTarget(2f);

        run(1f, 1f / 60f);
        float coarse = playerCamera.getZoom();

        playerCamera.snapToTarget();
        playerCamera.setZoomTarget(1f);
        playerCamera.snapToTarget();
        playerCamera.setZoomTarget(2f);

        run(1f, 1f / 240f);

        assertThat(playerCamera.getZoom()).isCloseTo(coarse, within(1e-4f));
    }

    @Test
    void zoomSmoothingRunsWhileThePlayerIsStationary() {
        createStationaryPlayer();
        float restingX = camera().position.x;
        float restingY = camera().position.y;

        playerCamera.setZoomTarget(2f);
        run(1f, 1f / 60f);

        assertThat(playerCamera.getZoom()).isGreaterThan(1f);
        assertThat(camera().position.x).isEqualTo(restingX);
        assertThat(camera().position.y).isEqualTo(restingY);
    }

    @Test
    void snapToTargetSnapsZoomWithNoEasing() {
        createStationaryPlayer();
        playerCamera.setZoomTarget(2f);

        playerCamera.snapToTarget();

        assertThat(playerCamera.getZoom()).isEqualTo(2f);
    }
}
