package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import java.lang.reflect.Field;

import static bob.platformer.engine.camera.PlayerCamera.VERTICAL_BIAS;
import static com.badlogic.gdx.Gdx.input;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static testsupport.Grounding.ground;

class FreeLookCharacterisationTest extends AcceptanceTest {

    private static final float MAX_OFFSET = 4f;
    private static final float DRAG_X_PIXELS = 200f;
    private static final float DRAG_Y_PIXELS = 150f;

    private Viewport viewport;
    private PlayerCamera playerCamera;
    private CameraInput cameraInput;

    @BeforeEach
    void createCamera() {
        Gdx.gl = mock(GL20.class);
        viewport = new ExtendViewport(12, 8);
        viewport.update(1280, 720, true);
        playerCamera = new PlayerCamera(viewport);
        cameraInput = new CameraInput(playerCamera, viewport);
    }

    private void createPlayerAt(float x, float y) {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setPosition(x, y);
        ground(player);
    }

    private Camera camera() {
        return viewport.getCamera();
    }

    private void placeCameraAt(float x, float y) {
        camera().position.set(x, y, 0f);
        camera().update();
    }

    private void run(float seconds, float delta) {
        int steps = Math.round(seconds / delta);
        for (int i = 0; i < steps; i++) {
            playerCamera.update(delta);
        }
    }

    private void drag(int dx, int dy) {
        when(input.isButtonPressed(Input.Buttons.RIGHT)).thenReturn(true);
        cameraInput.input();
        when(input.getDeltaX()).thenReturn(dx);
        when(input.getDeltaY()).thenReturn(dy);
        cameraInput.input();
    }

    private Vector2 readVector(String name) throws Exception {
        Field field = PlayerCamera.class.getDeclaredField(name);
        field.setAccessible(true);
        return (Vector2) field.get(playerCamera);
    }

    private float worldPerPixel() {
        return viewport.getWorldWidth() * playerCamera.getZoom() / viewport.getScreenWidth();
    }

    @Test
    void aRealisticRightDragMovesBothAxesInTheDragDirectionWithAFixedDeadzoneMargin() throws Exception {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f + VERTICAL_BIAS);
        run(1f, 1f / 240f);

        float restX = camera().position.x;
        float restY = camera().position.y;
        assertThat(restX).isCloseTo(12f, within(1e-3f));
        assertThat(restY).isCloseTo(12f + VERTICAL_BIAS, within(1e-3f));

        drag((int) DRAG_X_PIXELS, (int) DRAG_Y_PIXELS);
        run(6f, 1f / 240f);

        float offsetX = DRAG_X_PIXELS * worldPerPixel();
        float offsetY = DRAG_Y_PIXELS * worldPerPixel();

        Vector2 target = readVector("lookOffsetTarget");
        assertThat(target.x).isCloseTo(offsetX, within(1e-3f));
        assertThat(target.y).isCloseTo(-offsetY, within(1e-3f));

        float cameraDx = camera().position.x - restX;
        float cameraDy = restY - camera().position.y;

        assertThat(cameraDx).isCloseTo(offsetX - Deadzone.HALF_WIDTH, within(1e-2f));
        assertThat(cameraDy).isCloseTo(offsetY - Deadzone.HALF_HEIGHT, within(1e-2f));

        assertThat(offsetX - cameraDx).isCloseTo(Deadzone.HALF_WIDTH, within(1e-2f));
        assertThat(offsetY - cameraDy).isCloseTo(Deadzone.HALF_HEIGHT, within(1e-2f));

        assertThat(cameraDx).isGreaterThan(0.9f);
        assertThat(cameraDy).isGreaterThan(0.6f);
    }

    @Test
    void draggingTheMouseUpwardMovesTheCameraUpwardNotDownward() {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f + VERTICAL_BIAS);
        run(1f, 1f / 240f);
        float restY = camera().position.y;

        drag(0, -120);
        run(6f, 1f / 240f);

        assertThat(camera().position.y).isGreaterThan(restY + 0.3f);
    }

    @Test
    void releasingTheButtonReturnsTheOffsetToZeroAndTheCameraIntoTheFollowDeadzone() throws Exception {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f + VERTICAL_BIAS);
        run(1f, 1f / 240f);

        drag((int) DRAG_X_PIXELS, (int) DRAG_Y_PIXELS);
        run(6f, 1f / 240f);

        when(input.isButtonPressed(Input.Buttons.RIGHT)).thenReturn(false);
        cameraInput.input();
        run(6f, 1f / 240f);

        assertThat(readVector("lookOffset").len()).isCloseTo(0f, within(1e-3f));
        assertThat(Math.abs(camera().position.x - 12f))
                .isLessThanOrEqualTo(Deadzone.HALF_WIDTH + 1e-3f);
        assertThat(Math.abs(camera().position.y - (12f + VERTICAL_BIAS)))
                .isLessThanOrEqualTo(Deadzone.HALF_HEIGHT + 1e-3f);
    }

    @Test
    void aLargeDragIsStillBoundedRadiallyByTheOffsetCap() throws Exception {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f + VERTICAL_BIAS);

        drag(2000, 2000);

        Vector2 target = readVector("lookOffsetTarget");
        assertThat(target.len()).isCloseTo(MAX_OFFSET, within(1e-3f));
        assertThat(target.x / target.y).isCloseTo(-1f, within(1e-4f));
    }
}
