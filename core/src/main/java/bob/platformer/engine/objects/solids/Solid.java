package bob.platformer.engine.objects.solids;

import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import util.geometry.Polygon2;

import java.util.Objects;

import static bob.platformer.engine.PhysicsConstants.DEFAULT_FRICTION;

public class Solid {

    private Vector2 position;
    public Vector2 velocity;

    private final Polygon2 baseShape;
    private final float friction;

    Solid() {
        baseShape = new Polygon2();
        friction = DEFAULT_FRICTION.getValue();
        velocity = new Vector2(0, 0);
        position = new Vector2(0, 0);
    }

    public void logic() {
        position.add(velocity);
        if (Player.onSolid == this) {
            Player.getInstance().translate(velocity.x, velocity.y);
        }
    }

    public Vector2 getPosition() {
        return position;
    }

    public Polygon2 getBaseShape() {
        // returns the base shape of the solid i.e. without any transformations
        return baseShape;
    }

    public Polygon2 getShape() {
        return baseShape.cpy().transform(position);
    }

    public float getFriction() {
        return this.friction;
    }

    public void drawDebug(ShapeRenderer shapeRenderer) {
        getShape().getVertices().forEach(vertex -> shapeRenderer.circle(vertex.x, vertex.y, .1f, 10));
        getShape().getEdges().forEach(line -> shapeRenderer.line(line.vector1, line.vector2));
    }

}
