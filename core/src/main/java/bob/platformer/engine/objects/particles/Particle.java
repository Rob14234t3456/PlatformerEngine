package bob.platformer.engine.objects.particles;

import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.math.Vector2;
import util.geometry.Line2;

import java.util.Objects;
import java.util.Optional;

import static bob.platformer.engine.PhysicsConstants.*;

public class Particle extends Sprite {

    private final Solids solids;

    public Vector2 velocity;

    public static Solid onSolid;
    public Line2 onSolidEdge;

    public Particle() {
        super();
        setSize(1, 1);

        velocity = new Vector2(0, 0);

        solids = Solids.getInstance();
        onSolid = null;
    }

    public void physicsStep() {
        float delta = Gdx.graphics.getDeltaTime();

        velocity.y += (GRAVITY.getValue() * delta);
        velocity.add(velocity.cpy().scl(-AIR_RESISTANCE.getValue()).scl(delta));

        // scale velocity by delta to check for intersection on this frame only
        Vector2 displacement = velocity.cpy().scl(delta);
        Line2 trajectory = new Line2(new Vector2(getX(), getY()), new Vector2(getX(), getY()).add(displacement));

        onSolid = null;
        onSolidEdge = null;

        Solid bestSolid = null;
        Line2 bestEdge = null;
        Vector2 bestIntersection = null;
        float bestFraction = Float.POSITIVE_INFINITY;

        for (Solid solid : solids.getSolids()) {
            for (Line2 edge : solid.getShape().getEdges()) {
                Optional<Vector2> intersection = edge.intersection(trajectory);
                if (intersection.isPresent()) {
                    float determinant = edge.intersectionDeterminant(trajectory);

                    // check if vectors are oriented with the normal i.e. ignore "escape" vectors
                    // for this reason, we insist solid shapes are oriented clockwise
                    // TODO check afterwards that the angle between the solid edge normal and the player position
                    //  is positively oriented, so that the player doesn't get "caught" on the sharp corners of
                    //  triangles
                    if (determinant > 0) {
                        // fraction of this frame's displacement at which the particle reaches the
                        // intersection point, so that the nearest hit wins instead of whichever
                        // solid/edge/corner happens to be iterated first
                        float fraction = displacement.isZero() ? 0
                            : intersection.get().cpy().dot(displacement) / displacement.len2();

                        if (fraction < bestFraction) {
                            bestFraction = fraction;
                            bestSolid = solid;
                            bestEdge = edge;
                            bestIntersection = intersection.get();
                        }
                    }
                }
            }
        }

        if (Objects.nonNull(bestSolid)) {
            velocity = new Line2(new Vector2(0, 0), displacement).parralelize(bestEdge)
                .scl(1 - bestSolid.getFriction())
                .scl(1 / delta); // unscale velocity by delta to give actual velocity
            setPosition(bestIntersection.x, bestIntersection.y);

            onSolid = bestSolid;
            onSolidEdge = bestEdge;
        }

        translate(velocity.x * delta, velocity.y * delta);
    }

}
