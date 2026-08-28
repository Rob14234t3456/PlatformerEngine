package bob.platformer.engine.camera;

import bob.platformer.engine.menu.Menus;
import bob.platformer.engine.menu.levelEditor.EditorMenu;
import bob.platformer.engine.menu.levelEditor.EditorTool;
import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import java.lang.reflect.Field;

import static bob.platformer.engine.camera.PlayerCamera.VERTICAL_BIAS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static testsupport.Grounding.ground;

class FreeLookInputTest extends AcceptanceTest {

    private Viewport viewport;
    private PlayerCamera playerCamera;
    private CameraInput cameraInput;

    @BeforeEach
    void createCamera() {
        viewport = new ExtendViewport(12, 8);
        viewport.update(1280, 720, true);
        playerCamera = spy(new PlayerCamera(viewport));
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

    private void holdRight() {
        when(Gdx.input.isButtonPressed(Input.Buttons.RIGHT)).thenReturn(true);
    }

    private void mouseDelta(int dx, int dy) {
        when(Gdx.input.getDeltaX()).thenReturn(dx);
        when(Gdx.input.getDeltaY()).thenReturn(dy);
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
    void buttonHeldPlusMouseDeltaProducesAProportionalOffset() throws Exception {
        holdRight();
        cameraInput.input();

        mouseDelta(100, -50);
        cameraInput.input();

        Vector2 target = readVector("lookOffsetTarget");
        assertThat(target.x).isCloseTo(100 * worldPerPixel(), within(1e-4f));
        assertThat(target.y).isCloseTo(50 * worldPerPixel(), within(1e-4f));

        mouseDelta(200, -100);
        cameraInput.input();

        Vector2 doubled = readVector("lookOffsetTarget");
        assertThat(doubled.x).isCloseTo(300 * worldPerPixel(), within(1e-4f));
        assertThat(doubled.y).isCloseTo(150 * worldPerPixel(), within(1e-4f));
    }

    @Test
    void pushingTheMouseUpMovesTheOffsetUp() throws Exception {
        holdRight();
        cameraInput.input();

        mouseDelta(0, -40);
        cameraInput.input();

        assertThat(readVector("lookOffsetTarget").y).isGreaterThan(0f);
    }

    @Test
    void buttonReleasedCallsReleaseLookOnceNotEveryFrame() {
        holdRight();
        cameraInput.input();
        mouseDelta(30, 20);
        cameraInput.input();

        when(Gdx.input.isButtonPressed(Input.Buttons.RIGHT)).thenReturn(false);
        for (int i = 0; i < 5; i++) {
            cameraInput.input();
        }

        verify(playerCamera, times(1)).releaseLook();
    }

    @Test
    void theFirstFrameTheButtonGoesDownProducesNoOffset() throws Exception {
        holdRight();
        when(Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)).thenReturn(true);
        mouseDelta(250, 250);

        cameraInput.input();

        verify(playerCamera, never()).addLookOffset(org.mockito.ArgumentMatchers.anyFloat(),
                org.mockito.ArgumentMatchers.anyFloat());
        assertThat(readVector("lookOffsetTarget").isZero()).isTrue();
    }

    @Test
    void withTheEditorSelectedAndAToolActiveHoldingTheButtonProducesNoOffset() throws Exception {
        EditorMenu editor = new EditorMenu(viewport);
        Menus.selectMenu(editor);
        editor.getPointedOption().runAction();
        assertThat(editor.getTool()).isEqualTo(EditorTool.POLYGON);

        holdRight();
        cameraInput.input();
        mouseDelta(120, -80);
        cameraInput.input();
        cameraInput.input();

        assertThat(readVector("lookOffsetTarget").isZero()).isTrue();
        verify(playerCamera, never()).addLookOffset(org.mockito.ArgumentMatchers.anyFloat(),
                org.mockito.ArgumentMatchers.anyFloat());
    }

    @Test
    void withTheEditorSelectedAndToolNoneFreeLookWorks() throws Exception {
        EditorMenu editor = new EditorMenu(viewport);
        Menus.selectMenu(editor);
        assertThat(editor.getTool()).isEqualTo(EditorTool.NONE);

        holdRight();
        cameraInput.input();
        mouseDelta(120, -80);
        cameraInput.input();

        assertThat(readVector("lookOffsetTarget").x).isCloseTo(120 * worldPerPixel(), within(1e-4f));
    }

    @Test
    void selectingAToolMidLookReleasesTheLook() {
        holdRight();
        cameraInput.input();
        mouseDelta(60, 40);
        cameraInput.input();

        EditorMenu editor = new EditorMenu(viewport);
        Menus.selectMenu(editor);
        editor.getPointedOption().runAction();
        cameraInput.input();

        verify(playerCamera, times(1)).releaseLook();
    }

    @Test
    void aTeleportWhileLookingLeavesTheOffsetTargetUnchangedAndTheCameraSettlesAtPlayerPlusOffset()
            throws Exception {
        createPlayerAt(12f, 12f);
        camera().position.set(12f, 12f, 0f);
        camera().update();

        holdRight();
        cameraInput.input();
        mouseDelta(200, -150);
        cameraInput.input();

        Vector2 target = readVector("lookOffsetTarget");
        float offsetX = target.x;
        float offsetY = target.y;
        assertThat(offsetX).isGreaterThan(0f);

        playerCamera.snapToTarget();

        assertThat(target.x).isEqualTo(offsetX);
        assertThat(target.y).isEqualTo(offsetY);

        Player.getInstance().setPosition(18f, 12f);
        for (int i = 0; i < 1440; i++) {
            playerCamera.update(1f / 240f);
        }

        assertThat(camera().position.x)
                .isCloseTo(18f + offsetX - Deadzone.HALF_WIDTH, within(1e-2f));
        assertThat(camera().position.y)
                .isCloseTo(12f + VERTICAL_BIAS + offsetY - Deadzone.HALF_HEIGHT, within(1e-2f));
    }
}
