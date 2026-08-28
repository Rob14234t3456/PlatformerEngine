package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static testsupport.Grounding.ground;

class ConfinerPinTest extends AcceptanceTest {

    private static final float START_X = 1f;
    private static final float START_Y = 5f;
    private static final float STEP = 1f / 60f;

    private Viewport viewport;
    private PlayerCamera playerCamera;
    private Player player;

    @BeforeEach
    void createShippedStartingArea() {
        Gdx.gl = mock(GL20.class);
        viewport = new ExtendViewport(12, 8);
        viewport.update(1280, 720, true);
        playerCamera = new PlayerCamera(viewport);

        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(.5f, .5f));
        solid.addVertex(new Vector2(.5f, 1.5f));
        solid.addVertex(new Vector2(3.5f, 1.5f));
        solid.addVertex(new Vector2(3.5f, .5f));
        Solids.createOscillatingSquare();

        player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setPosition(START_X, START_Y);
        player.setVelocity(0f, 0f);
        ground(player);

        playerCamera.snapToTarget();
    }

    @Test
    void theCameraDoesNotMoveWhileThePlayerWalksAcrossTheShippedStartingArea() {
        float startX = camera().position.x;
        float startY = camera().position.y;

        for (int i = 1; i <= 10; i++) {
            player.setPosition(START_X + (i * .25f), START_Y);
            run(.5f);
        }

        assertThat(camera().position.x).isCloseTo(startX, within(1e-4f));
        assertThat(camera().position.y).isCloseTo(startY, within(1e-4f));
    }

    @Test
    void snappingAtTheStartPositionLandsOnAClampCornerRatherThanOnThePlayer() {
        assertThat(camera().position.x).isCloseTo(camera().viewportWidth * .5f, within(1e-3f));
        assertThat(camera().position.x).isNotCloseTo(START_X, within(1f));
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
}
