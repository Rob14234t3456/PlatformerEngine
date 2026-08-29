package bob.platformer.engine.physics;

import com.badlogic.gdx.math.Vector2;

final class SurfaceResponse {

    private final Vector2 tangent = new Vector2();
    private final Vector2 deflected = new Vector2();

    Vector2 deflect(float relativeVx, float relativeVy,
                    float ex1, float ey1, float ex2, float ey2,
                    float friction, float bounce) {
        EdgeMath.parallelize(0, 0, relativeVx, relativeVy, ex1, ey1, ex2, ey2, tangent);

        float normalX = relativeVx - tangent.x;
        float normalY = relativeVy - tangent.y;

        return deflected.set(
            (tangent.x * (1 - friction)) - (normalX * bounce),
            (tangent.y * (1 - friction)) - (normalY * bounce));
    }

    float normalSpeed(float relativeVx, float relativeVy,
                      float ex1, float ey1, float ex2, float ey2) {
        EdgeMath.parallelize(0, 0, relativeVx, relativeVy, ex1, ey1, ex2, ey2, tangent);

        return Vector2.len(relativeVx - tangent.x, relativeVy - tangent.y);
    }

}
