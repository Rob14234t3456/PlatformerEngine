package bob.platformer.engine.camera;

import bob.platformer.engine.files.LevelLoader;
import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ConfinerTest extends AcceptanceTest {

    private static final float CONFINER_WIDTH = 40f;
    private static final float CONFINER_HEIGHT = 24f;

    private static final float WORLD_WIDTH = 12f;
    private static final float WORLD_HEIGHT = 8f;

    private Viewport viewport;
    private PlayerCamera playerCamera;
    private Player player;

    @BeforeEach
    void createCamera() {
        LevelLoader.getLevelProperties().bounds =
            new Rectangle(0f, 0f, CONFINER_WIDTH, CONFINER_HEIGHT);
        viewport = new ExtendViewport(WORLD_WIDTH, WORLD_HEIGHT);
        viewport.update(1200, 800, true);
        playerCamera = new PlayerCamera(viewport);
        player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setPosition(20f, 12f);
        playerCamera.snapToTarget();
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

    private float halfWidth() {
        return camera().viewportWidth * playerCamera.getZoom() * .5f;
    }

    private float halfHeight() {
        return camera().viewportHeight * playerCamera.getZoom() * .5f;
    }

    @Test
    void theViewportWorldSizeIsTheOneTheseExpectationsAreDerivedFrom() {
        assertThat(camera().viewportWidth).isCloseTo(WORLD_WIDTH, within(1e-4f));
        assertThat(camera().viewportHeight).isCloseTo(WORLD_HEIGHT, within(1e-4f));
    }

    @Test
    void walkingPastTheLeftEdgeStopsTheCameraAtTheEdge() {
        player.setPosition(-40f, 12f);
        run(8f, 1f / 60f);

        assertThat(camera().position.x).isCloseTo(halfWidth(), within(1e-3f));

        float atEdge = camera().position.x;
        player.setPosition(-400f, 12f);
        run(8f, 1f / 60f);

        assertThat(camera().position.x).isCloseTo(atEdge, within(1e-3f));
    }

    @Test
    void walkingPastTheRightEdgeStopsTheCameraAtTheEdge() {
        player.setPosition(80f, 12f);
        run(8f, 1f / 60f);

        assertThat(camera().position.x).isCloseTo(CONFINER_WIDTH - halfWidth(), within(1e-3f));

        float atEdge = camera().position.x;
        player.setPosition(400f, 12f);
        run(8f, 1f / 60f);

        assertThat(camera().position.x).isCloseTo(atEdge, within(1e-3f));
    }

    @Test
    void risingPastTheTopEdgeStopsTheCameraAtTheEdge() {
        player.setPosition(20f, 80f);
        run(8f, 1f / 60f);

        assertThat(camera().position.y).isCloseTo(CONFINER_HEIGHT - halfHeight(), within(1e-3f));

        float atEdge = camera().position.y;
        player.setPosition(20f, 400f);
        run(8f, 1f / 60f);

        assertThat(camera().position.y).isCloseTo(atEdge, within(1e-3f));
    }

    @Test
    void fallingPastTheBottomEdgeStopsTheCameraAtTheEdge() {
        player.setPosition(20f, -40f);
        run(8f, 1f / 60f);

        assertThat(camera().position.y).isCloseTo(halfHeight(), within(1e-3f));

        float atEdge = camera().position.y;
        player.setPosition(20f, -400f);
        run(8f, 1f / 60f);

        assertThat(camera().position.y).isCloseTo(atEdge, within(1e-3f));
    }

    @Test
    void theClampIsTighterAtMaximumZoomThanAtMinimumZoom() {
        player.setPosition(-40f, 12f);

        playerCamera.setZoomTarget(-99f);
        playerCamera.snapToTarget();
        float minimumZoom = playerCamera.getZoom();
        float atMinimumZoom = camera().position.x;

        playerCamera.setZoomTarget(99f);
        playerCamera.snapToTarget();
        float maximumZoom = playerCamera.getZoom();
        float atMaximumZoom = camera().position.x;

        assertThat(maximumZoom).isGreaterThan(minimumZoom);
        assertThat(atMaximumZoom).isGreaterThan(atMinimumZoom);
        assertThat(atMinimumZoom).isCloseTo(WORLD_WIDTH * minimumZoom * .5f, within(1e-3f));
        assertThat(atMaximumZoom).isCloseTo(WORLD_WIDTH * maximumZoom * .5f, within(1e-3f));
    }

    @Test
    void aViewWiderThanTheConfinerCentresHorizontallyWhileTheVerticalAxisStillClamps() {
        Viewport wide = new ExtendViewport(20f, 8f);
        wide.update(2000, 800, true);
        PlayerCamera wideCamera = new PlayerCamera(wide);
        player.setPosition(-40f, -40f);

        wideCamera.setZoomTarget(99f);
        wideCamera.snapToTarget();

        float zoom = wideCamera.getZoom();
        assertThat(20f * zoom).isGreaterThan(CONFINER_WIDTH);
        assertThat(8f * zoom).isLessThan(CONFINER_HEIGHT);

        assertThat(wide.getCamera().position.x).isCloseTo(CONFINER_WIDTH * .5f, within(1e-3f));
        assertThat(wide.getCamera().position.y).isCloseTo(8f * zoom * .5f, within(1e-3f));
    }

    @Test
    void aCameraHeldAgainstABoundaryIsBitStableAcrossManyFrames() {
        player.setPosition(-40f, -40f);
        playerCamera.snapToTarget();

        float restingX = camera().position.x;
        float restingY = camera().position.y;

        for (int i = 0; i < 600; i++) {
            playerCamera.update(1f / 60f);
            assertThat(camera().position.x).isEqualTo(restingX);
            assertThat(camera().position.y).isEqualTo(restingY);
        }
    }

    @Test
    void aCameraSettlingIntoABoundaryStopsMovingOnceItArrives() {
        player.setPosition(-40f, 12f);
        run(20f, 1f / 60f);

        float settled = camera().position.x;
        for (int i = 0; i < 600; i++) {
            playerCamera.update(1f / 60f);
            assertThat(camera().position.x).isEqualTo(settled);
        }
    }
}
