package bob.platformer.engine.camera;

import bob.platformer.engine.menu.AbstractMenu;
import bob.platformer.engine.menu.Menus;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

class CameraInputTest extends AcceptanceTest {

    private PlayerCamera playerCamera;
    private CameraInput cameraInput;

    @BeforeEach
    void createCamera() {
        Viewport viewport = new ExtendViewport(12, 8);
        viewport.update(1280, 720, true);
        playerCamera = new PlayerCamera(viewport);
        cameraInput = new CameraInput(playerCamera, viewport);
    }

    private void hold(int key, int frames) {
        when(Gdx.input.isKeyJustPressed(key)).thenReturn(true).thenReturn(false);
        for (int i = 0; i < frames; i++) {
            cameraInput.input();
        }
        when(Gdx.input.isKeyJustPressed(key)).thenReturn(false);
    }

    @Test
    void oneFrameWithTheZoomInKeyDownProducesExactlyOneStep() {
        float start = playerCamera.getZoomTarget();

        hold(Input.Keys.EQUALS, 1);

        assertThat(playerCamera.getZoomTarget()).isLessThan(start);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(start / 1.25f);
    }

    @Test
    void holdingTheZoomInKeyForTenFramesStillProducesExactlyOneStep() {
        float start = playerCamera.getZoomTarget();

        hold(Input.Keys.EQUALS, 10);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(start / 1.25f);
    }

    @Test
    void releasingAndPressingAgainProducesASecondStep() {
        float start = playerCamera.getZoomTarget();

        hold(Input.Keys.EQUALS, 3);
        hold(Input.Keys.EQUALS, 3);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(start / 1.25f / 1.25f);
    }

    @Test
    void theZoomOutKeyStepsTheOtherWayAndInThenOutReturnsToTheStart() {
        float start = playerCamera.getZoomTarget();

        hold(Input.Keys.MINUS, 1);
        assertThat(playerCamera.getZoomTarget()).isGreaterThan(start);

        hold(Input.Keys.EQUALS, 1);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(start);
    }

    @Test
    void theNumpadKeysStepToo() {
        float start = playerCamera.getZoomTarget();

        hold(Input.Keys.NUMPAD_ADD, 1);
        assertThat(playerCamera.getZoomTarget()).isLessThan(start);

        hold(Input.Keys.NUMPAD_SUBTRACT, 1);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(start);
    }

    @Test
    void resetSetsTheTargetToTheDefaultRegardlessOfCurrentValue() {
        float start = playerCamera.getZoomTarget();
        playerCamera.setZoomTarget(2.5f);

        hold(Input.Keys.NUM_0, 1);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(start);
    }

    @Test
    void withAMenuSelectedNoneOfTheKeysDoAnything() {
        float start = playerCamera.getZoomTarget();
        AbstractMenu menu = new AbstractMenu(Input.Keys.F5) {
        };
        Menus.selectMenu(menu);

        hold(Input.Keys.EQUALS, 5);
        hold(Input.Keys.MINUS, 5);
        hold(Input.Keys.NUMPAD_ADD, 5);
        hold(Input.Keys.NUMPAD_SUBTRACT, 5);

        playerCamera.setZoomTarget(2f);
        hold(Input.Keys.NUM_0, 5);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(2f);
        assertThat(start).isEqualTo(1f);
    }

    @Test
    void oneScrollTickUpProducesExactlyOneStepInTheSameDirectionAsTheZoomInKey() {
        float start = playerCamera.getZoomTarget();

        cameraInput.getProcessor().scrolled(0, -1);
        cameraInput.input();

        assertThat(playerCamera.getZoomTarget()).isLessThan(start);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(start / 1.25f);
    }

    @Test
    void scrollTicksWithinOneFrameAccumulate() {
        float start = playerCamera.getZoomTarget();

        cameraInput.getProcessor().scrolled(0, -1);
        cameraInput.getProcessor().scrolled(0, -1);
        cameraInput.getProcessor().scrolled(0, -1);
        cameraInput.input();

        assertThat(playerCamera.getZoomTarget()).isEqualTo(start / 1.25f / 1.25f / 1.25f);
    }

    @Test
    void scrollingDownStepsTheOtherWay() {
        float start = playerCamera.getZoomTarget();

        cameraInput.getProcessor().scrolled(0, 1);
        cameraInput.input();

        assertThat(playerCamera.getZoomTarget()).isGreaterThan(start);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(start * 1.25f);
    }

    @Test
    void aScrollTickIsNotReappliedOnLaterFrames() {
        float start = playerCamera.getZoomTarget();

        cameraInput.getProcessor().scrolled(0, -1);
        cameraInput.input();
        float afterFirstFrame = playerCamera.getZoomTarget();

        for (int i = 0; i < 10; i++) {
            cameraInput.input();
        }

        assertThat(afterFirstFrame).isEqualTo(start / 1.25f);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(afterFirstFrame);
    }

    @Test
    void aFrameWithNoScrollEventsProducesNoSteps() {
        float start = playerCamera.getZoomTarget();

        cameraInput.input();

        assertThat(playerCamera.getZoomTarget()).isEqualTo(start);
    }

    @Test
    void withAMenuSelectedScrollingDoesNothing() {
        float start = playerCamera.getZoomTarget();
        AbstractMenu menu = new AbstractMenu(Input.Keys.F5) {
        };
        Menus.selectMenu(menu);

        cameraInput.getProcessor().scrolled(0, -1);
        cameraInput.getProcessor().scrolled(0, -1);
        cameraInput.input();
        cameraInput.input();

        assertThat(playerCamera.getZoomTarget()).isEqualTo(start);
    }
}
