package bob.platformer.engine.objects.solids;

import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.math.Vector2;
import lombok.AccessLevel;
import lombok.Getter;
import util.geometry.Polygon2;

import java.util.Collections;
import java.util.List;


@Getter
public class Solid {

    private static final float DEFAULT_FRICTION = .005f;
    // package-private rather than private so Solids.destroySolid can test against the constant
    // instead of a magic -1 in a second file
    static final int UNBOUND_ENTITY = -1;

    private final Vector2 position;
    private final Vector2 velocity;

    // the base shape of the solid i.e. without any transformations. Deliberately NOT exposed by a
    // generated getter (see getBaseVertices): handing out the live Polygon2 lets a caller add or
    // remove vertices without going through addVertex, and so without tripping shapeDirty.
    @Getter(AccessLevel.NONE)
    private final Polygon2 baseShape;
    private final float friction;

    // ECS entity id, assigned once by Solids at registration time (see Solids.registerSolid); -1
    // until then. This is the join key PhysicsWorld uses to flatten this solid's edges into the
    // shared EdgeTable and to resolve a hit edge back to the solid that owns it.
    private int entity = UNBOUND_ENTITY;

    // set whenever a vertex is added after construction, so PhysicsWorld.syncSolids knows this
    // solid's flattened edge rows are stale and must be rebuilt, rather than silently drifting out
    // of sync with baseShape.
    private boolean shapeDirty = true;

    Solid() {
        baseShape = new Polygon2();
        friction = DEFAULT_FRICTION;
        velocity = new Vector2(0, 0);
        position = new Vector2(0, 0);
    }

    public void logic() {
        position.add(velocity);
        if (Player.hasInstance() && Player.getInstance().getContactSolid() == this) {
            Player.getInstance().translate(velocity.x, velocity.y);
        }
    }

    public Polygon2 getShape() {
        return baseShape.cpy().transform(position);
    }

    /**
     * Adds a vertex to the base shape and marks it dirty, so the next {@code PhysicsWorld.syncSolids}
     * rebuilds this solid's edge rows. This is the <b>only</b> way to change the shape - see
     * {@link #getBaseVertices()}.
     */
    public void addVertex(Vector2 vertex) {
        baseShape.addVertex(vertex);
        shapeDirty = true;
    }

    /**
     * Reverses the base shape's vertex order and marks it dirty. Used by the level editor to enforce
     * the clockwise winding the collision sweep requires - see docs/physics-and-collision.md.
     *
     * <p>This has to live on {@code Solid} rather than being done through {@link #getBaseVertices()}
     * for the reason that method's javadoc gives. Setting {@code shapeDirty} is load-bearing:
     * without it {@code PhysicsWorld.syncSolids} takes the position-only path, which compares the
     * solid's position alone, so an unmoved reversed solid would keep its old, wrongly ordered rows.
     */
    public void reverseWinding() {
        baseShape.reverse();
        shapeDirty = true;
    }

    /**
     * This solid's untransformed vertices, as an unmodifiable view.
     *
     * <p>Deliberately not a handle on the underlying {@code Polygon2}. This solid's flattened rows in
     * {@code EdgeTable} are a <i>derived cache</i> of the base shape plus {@link #getPosition()},
     * invalidated only by {@link #addVertex} setting {@code shapeDirty}. A caller holding the live
     * polygon could add or remove vertices behind that flag, leaving the physics model silently
     * stale - or, if the shape shrank, making {@code PhysicsWorld}'s in-place block rewrite index
     * past the end of the edge list.
     *
     * <p>The {@code Vector2}s themselves are still the live instances, so this closes the
     * change-the-edge-count hole rather than making the shape properly immutable; the latter is part
     * of the wider "{@code Solid} as data" change.
     */
    public List<Vector2> getBaseVertices() {
        return Collections.unmodifiableList(baseShape.getVertices());
    }

    /** Assigns this solid's ECS entity id; called once by {@link Solids} at registration time. */
    void bindEntity(int entity) {
        this.entity = entity;
    }

    /** Clears the dirty flag once {@code PhysicsWorld.syncSolids} has rebuilt this solid's edges. */
    public void clearShapeDirty() {
        shapeDirty = false;
    }

}
