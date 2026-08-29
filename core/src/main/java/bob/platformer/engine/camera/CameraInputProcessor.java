package bob.platformer.engine.camera;

import com.badlogic.gdx.InputAdapter;

public class CameraInputProcessor extends InputAdapter {

    private float pendingScroll;

    @Override
    public boolean scrolled(float amountX, float amountY) {
        pendingScroll += amountY;
        return true;
    }

    public int drainScrollSteps() {
        int steps = Math.round(pendingScroll);
        pendingScroll -= steps;
        return steps;
    }
}
