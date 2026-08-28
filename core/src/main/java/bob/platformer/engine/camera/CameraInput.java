package bob.platformer.engine.camera;

import bob.platformer.engine.menu.Menus;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;

public class CameraInput {

    private final PlayerCamera camera;

    public CameraInput(PlayerCamera camera) {
        this.camera = camera;
    }

    public void input() {
        if (Menus.isAnySelected()) {
            return;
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
}
