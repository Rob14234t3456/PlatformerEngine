package bob.platformer.engine.camera;

import com.badlogic.gdx.math.Vector2;

public final class Deadzone {

    public static final float HALF_WIDTH = 1.2f;
    public static final float HALF_HEIGHT = .9f;

    public float halfWidth;
    public float halfHeight;

    public Deadzone() {
        this(HALF_WIDTH, HALF_HEIGHT);
    }

    public Deadzone(float halfWidth, float halfHeight) {
        this.halfWidth = halfWidth;
        this.halfHeight = halfHeight;
    }

    public boolean contains(Vector2 cameraPosition, float x, float y) {
        return Math.abs(x - cameraPosition.x) <= halfWidth
                && Math.abs(y - cameraPosition.y) <= halfHeight;
    }

    public Vector2 solve(Vector2 cameraPosition, float targetX, float targetY, Vector2 out) {
        out.set(cameraPosition);
        float dx = targetX - cameraPosition.x;
        if (dx > halfWidth) {
            out.x += dx - halfWidth;
        } else if (dx < -halfWidth) {
            out.x += dx + halfWidth;
        }
        float dy = targetY - cameraPosition.y;
        if (dy > halfHeight) {
            out.y += dy - halfHeight;
        } else if (dy < -halfHeight) {
            out.y += dy + halfHeight;
        }
        return out;
    }
}
