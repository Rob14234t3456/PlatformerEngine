package bob.platformer.engine.camera;

import com.badlogic.gdx.math.Vector2;

public final class Damping {

    private Damping() {
    }

    public static float factor(float stiffness, float delta) {
        return 1f - (float) Math.exp(-stiffness * delta);
    }

    public static float towards(float current, float target, float stiffness, float delta) {
        return current + (target - current) * factor(stiffness, delta);
    }

    public static Vector2 towards(Vector2 current, Vector2 target, float stiffness, float delta) {
        return current.lerp(target, factor(stiffness, delta));
    }
}
