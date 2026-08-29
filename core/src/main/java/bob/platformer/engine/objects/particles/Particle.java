package bob.platformer.engine.objects.particles;

import bob.platformer.engine.ecs.ParticleRef;
import bob.platformer.engine.ecs.SolidRef;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.physics.PhysicsWorld;
import bob.platformer.engine.render.Positioned;
import com.badlogic.gdx.math.Vector2;
import util.geometry.Line2;

/**
 * A physics body: an ECS entity backed by a row in the shared {@code ParticleTable}.
 *
 * <p><b>Position</b> is buffer-only truth - {@link #getX()}/{@link #getY()} read straight from the
 * particle row, and {@link #setPosition}/{@link #translate} write straight to it; there is no
 * separate position field to drift out of sync. This is also why {@code Particle} no longer extends
 * libGDX's {@code Sprite}: rendering is decoupled from physics entirely (see {@link Positioned}),
 * with only the render-facing subclass ({@code Player}) still touching a {@code Batch}.
 *
 * <p><b>Velocity</b> is buffer-only truth for the same reason. It was briefly kept as a plain
 * {@code Vector2} field synchronised into the row by a per-particle step method, but that only
 * worked while stepping went <i>through</i> a {@code Particle}: once {@code Main.logic()} started
 * stepping every row at once via {@link PhysicsWorld#step(float)}, gameplay writes to the field were
 * silently discarded each frame (all input stopped having any effect, while gravity and collision -
 * which live entirely in the row - kept working). {@link #getVx()}/{@link #getVy()},
 * {@link #setVelocity}, and {@link #addVelocity} go straight to the row, so there is exactly one
 * copy and no way to write to the wrong one.
 *
 * <p>Note that {@code Particle} exposes <b>no step method of its own</b>. Stepping is
 * {@link PhysicsWorld#step(float)}'s job, over every row at once; a per-particle
 * {@code physicsStep()} used to exist alongside it and was called only by tests, which is precisely
 * how the discarded-velocity bug above went unnoticed - the tests pinned a code path the game never
 * ran. Tests drive {@link PhysicsWorld#step(float)} like {@code Main} does.
 *
 * <p><b>Contact state</b> ({@code onSolid}/{@code onSolidEdge} in the old design) is now derived
 * per-instance from the row's contact-edge index rather than stored in a field shared by every
 * particle that will ever exist - see {@link #getContactSolid()}/{@link #getContactEdge()}.
 */
public class Particle implements Positioned {

    private final int entity;
    private final int row;

    public Particle() {
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();

        entity = physicsWorld.world().createEntity();
        row = physicsWorld.particles().addParticle();
        physicsWorld.world().set(entity, new ParticleRef(row));
    }

    public int getEntity() {
        return entity;
    }

    public int getRow() {
        return row;
    }

    @Override
    public float getX() {
        return PhysicsWorld.getInstance().particles().x(row);
    }

    @Override
    public float getY() {
        return PhysicsWorld.getInstance().particles().y(row);
    }

    public float getVx() {
        return PhysicsWorld.getInstance().particles().vx(row);
    }

    public float getVy() {
        return PhysicsWorld.getInstance().particles().vy(row);
    }

    public void setVelocity(float vx, float vy) {
        PhysicsWorld.getInstance().particles().setVelocity(row, vx, vy);
    }

    public void addVelocity(float dvx, float dvy) {
        setVelocity(getVx() + dvx, getVy() + dvy);
    }

    public void setPosition(float x, float y) {
        PhysicsWorld.getInstance().particles().setPosition(row, x, y);
    }

    public void setBounce(float bounce) {
        PhysicsWorld.getInstance().particles().setBounce(row, bounce);
    }

    public float getImpactSpeed() {
        return PhysicsWorld.getInstance().particles().impactSpeed(row);
    }

    public void translate(float dx, float dy) {
        setPosition(getX() + dx, getY() + dy);
    }

    /**
     * The {@code Solid} this particle is currently resting on, or {@code null} if airborne.
     */
    public Solid getContactSolid() {
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        int ownerEntity = physicsWorld.particles().contactOwnerEntity(row);
        if (ownerEntity < 0) {
            return null;
        }
        SolidRef solidRef = physicsWorld.world().get(ownerEntity, SolidRef.class);
        return solidRef == null ? null : solidRef.solid;
    }

    /**
     * The edge this particle is currently resting on, or {@code null} if airborne.
     */
    public Line2 getContactEdge() {
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        int edgeRow = physicsWorld.resolveContactEdgeRow(row);
        if (edgeRow < 0) {
            return null;
        }
        var edges = physicsWorld.edges();
        return new Line2(
            new Vector2(edges.x1(edgeRow), edges.y1(edgeRow)),
            new Vector2(edges.x2(edgeRow), edges.y2(edgeRow)));
    }

}
