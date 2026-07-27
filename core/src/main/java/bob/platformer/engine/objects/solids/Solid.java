package bob.platformer.engine.objects.solids;

import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import lombok.Getter;
import util.geometry.Polygon2;

import static bob.platformer.engine.PhysicsConstants.DEFAULT_FRICTION;

@Getter
public class Solid {

    private final Vector2 position;
    private final Vector2 velocity;

    // returns the base shape of the solid i.e. without any transformations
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

    public Polygon2 getShape() {
        return baseShape.cpy().transform(position);
    }

    public void drawDebug(ShapeRenderer shapeRenderer) {
        //getShape().getVertices().forEach(vertex -> shapeRenderer.circle(vertex.x, vertex.y, .1f, 10));
        getShape().getEdges().forEach(line -> shapeRenderer.line(line.vector1, line.vector2));
    }

}
