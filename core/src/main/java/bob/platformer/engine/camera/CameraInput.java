package bob.platformer.engine.camera;

import bob.platformer.engine.menu.Menus;
import bob.platformer.engine.menu.levelEditor.EditorMenu;
import bob.platformer.engine.menu.levelEditor.EditorTool;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.utils.viewport.Viewport;

public class CameraInput {

    private final PlayerCamera camera;
    private final Viewport viewport;
    private final CameraInputProcessor processor = new CameraInputProcessor();

    private boolean looking = false;

    public CameraInput(PlayerCamera camera, Viewport viewport) {
        this.camera = camera;
        this.viewport = viewport;
    }

    public CameraInputProcessor getProcessor() {
        return processor;
    }

    public void input() {
        int scrollSteps = processor.drainScrollSteps();

        freeLook();

        if (Menus.isAnySelected()) {
            return;
        }
        if (scrollSteps != 0) {
            camera.stepZoom(scrollSteps);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.EQUALS)
                || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_ADD)) {
            camera.stepZoom(-1);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.MINUS)
                || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_SUBTRACT)) {
            camera.stepZoom(1);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_0)) {
            camera.resetZoom();
        }
    }

    private void freeLook() {
        if (!Gdx.input.isButtonPressed(Input.Buttons.RIGHT) || freeLookBlocked()) {
            if (looking) {
                camera.releaseLook();
                camera.setFreeLookActive(false);
                looking = false;
            }
            return;
        }

        boolean firstFrame = !looking || Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT);
        looking = true;
        camera.setFreeLookActive(true);
        if (firstFrame) {
            return;
        }

        float worldPerPixel = viewport.getWorldWidth() * camera.getZoom() / viewport.getScreenWidth();
        camera.addLookOffset(
                Gdx.input.getDeltaX() * worldPerPixel * PlayerCamera.SENSITIVITY,
                -Gdx.input.getDeltaY() * worldPerPixel * PlayerCamera.SENSITIVITY);
    }

    private boolean freeLookBlocked() {
        return Menus.selected() instanceof EditorMenu editor && editor.getTool() != EditorTool.NONE;
    }
}
