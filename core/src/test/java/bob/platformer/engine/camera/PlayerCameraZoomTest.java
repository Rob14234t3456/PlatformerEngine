package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static testsupport.Grounding.ground;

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
        ground(player);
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

    private float[] deadzoneExtents() {
        if (!playerCamera.isDeadzoneOverlayEnabled()) {
            playerCamera.toggleDeadzoneOverlay();
        }
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        ArgumentCaptor<Float> args = ArgumentCaptor.forClass(Float.class);
        playerCamera.drawDebug(shapeRenderer);
        verify(shapeRenderer).rect(args.capture(), args.capture(), args.capture(), args.capture());
        List<Float> values = args.getAllValues();
        return new float[] {values.get(2) / 2f, values.get(3) / 2f};
    }

    private void settleZoomAt(float target) {
        playerCamera.setZoomTarget(target);
        run(4f, 1f / 120f);
    }

    @Test
    void atZoomOneTheDeadzoneExtentsEqualTheConstantsExactly() {
        createStationaryPlayer();

        run(0.5f, 1f / 60f);

        float[] extents = deadzoneExtents();
        assertThat(playerCamera.getZoom()).isEqualTo(1f);
        assertThat(extents[0]).isEqualTo(Deadzone.HALF_WIDTH);
        assertThat(extents[1]).isEqualTo(Deadzone.HALF_HEIGHT);
    }

    @Test
    void atZoomTwoTheDeadzoneExtentsAreDoubledInWorldUnits() {
        createStationaryPlayer();

        settleZoomAt(2f);

        float[] extents = deadzoneExtents();
        assertThat(playerCamera.getZoom()).isCloseTo(2f, within(1e-3f));
        assertThat(extents[0]).isCloseTo(2f * Deadzone.HALF_WIDTH, within(5e-3f));
        assertThat(extents[1]).isCloseTo(2f * Deadzone.HALF_HEIGHT, within(5e-3f));
        assertThat(extents[0]).isEqualTo(Deadzone.HALF_WIDTH * playerCamera.getZoom());
        assertThat(extents[1]).isEqualTo(Deadzone.HALF_HEIGHT * playerCamera.getZoom());
    }

    @Test
    void theDeadzoneKeepsAConstantFractionOfTheVisibleViewportAcrossTheZoomRange() {
        createStationaryPlayer();

        settleZoomAt(.5f);
        float[] atMin = deadzoneExtents();
        float fractionAtMin = 2f * atMin[0] / (camera().viewportWidth * playerCamera.getZoom());

        settleZoomAt(2.5f);
        float[] atMax = deadzoneExtents();
        float fractionAtMax = 2f * atMax[0] / (camera().viewportWidth * playerCamera.getZoom());

        assertThat(fractionAtMax).isCloseTo(fractionAtMin, within(1e-6f));
    }

    @Test
    void aStationaryPlayerIsNotFollowedWhileTheCameraZoomsOut() {
        createStationaryPlayer();
        float restingX = camera().position.x;
        float restingY = camera().position.y;

        settleZoomAt(2.5f);

        assertThat(playerCamera.getZoom()).isGreaterThan(1f);
        assertThat(camera().position.x).isEqualTo(restingX);
        assertThat(camera().position.y).isEqualTo(restingY);
    }

    @Test
    void aPlayerAtTheDeadzoneEdgeIsFollowedWhenTheCameraZoomsIn() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setPosition(20f + Deadzone.HALF_WIDTH, 12f);
        camera().position.set(20f, 12f + PlayerCamera.VERTICAL_BIAS, 0f);
        camera().update();

        float startX = camera().position.x;
        settleZoomAt(.5f);

        assertThat(playerCamera.getZoom()).isLessThan(1f);
        assertThat(camera().position.x).isGreaterThan(startX + 1e-3f);
    }
}
