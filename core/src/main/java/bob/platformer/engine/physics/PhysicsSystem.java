package bob.platformer.engine.physics;

import bob.platformer.engine.ecs.EdgeBlockRef;

/**
 * The collision sweep, ported from the old {@code Particle.physicsStep()} to operate purely over
 * {@link ParticleTable}/{@link EdgeTable} rows via {@link EdgeMath} - no polygon rebuild and no
 * per-edge allocation on the hot path.
 *
 * <p>Nearest-hit-wins (smallest fraction of the remaining displacement, not first-iterated edge),
 * and only a trajectory crossing an edge from the correctly wound (clockwise) side counts as a hit
 * - see docs/physics-and-collision.md. Resolving a hit consumes only the part of the frame up to the
 * time of impact, and the leftover slide is swept again, so a slide that runs off the end of one
 * facet into the next is caught instead of ending the frame inside the solid;
 * {@code SolidPenetrationTest} pins that against real level geometry.
 *
 * <p>Collision resolves against a single point (the particle's position) - this port keeps that
 * behaviour rather than introducing the 4-corner sweep some now-removed tests assumed; a future
 * circle-based model is the intended path for real particle extent (see
 * {@code ParticleTable.COL_RADIUS}).
 */
public final class PhysicsSystem {

    private static final float GRAVITY = -12f;
    private static final float AIR_RESISTANCE = 1f;

    private static final int MAX_COLLISIONS_PER_STEP = 4;

    private PhysicsSystem() {
    }

    /** Steps every registered particle row once, in row order. */
    public static void stepAll(PhysicsWorld physicsWorld, float delta) {
        ParticleTable particles = physicsWorld.particles();
        for (int row = 0; row < particles.rowCount(); row++) {
            step(physicsWorld, row, delta);
        }
    }

    /**
     * Steps a single particle row: gravity/air-resistance integration, then the collision sweep.
     *
     * @return the first hit's fraction of this frame's displacement, or
     *         {@link Float#POSITIVE_INFINITY} if nothing was hit. Returned rather than recorded
     *         anywhere: the value drives nothing in the game (resolution snaps to the hit point, and
     *         the fraction only picks the winner and splits the frame), so returning it is the only
     *         way a test can pin that it is a genuine time of impact - see {@code PhysicsSystemTest}.
     */
    static float step(PhysicsWorld physicsWorld, int row, float delta) {
        ParticleTable particles = physicsWorld.particles();
        EdgeTable edges = physicsWorld.edges();

        float vx = particles.vx(row);
        float vy = particles.vy(row);

        vy += GRAVITY * delta;
        vx += vx * -AIR_RESISTANCE * delta;
        vy += vy * -AIR_RESISTANCE * delta;

        Sweep sweep = new Sweep(particles.x(row), particles.y(row), vx, vy, delta);
        NearestHitSearch search = new NearestHitSearch();

        float firstFraction = Float.POSITIVE_INFINITY;
        float maxImpactSpeed = 0f;
        int contactEdge = -1;
        EdgeBlockRef contactBlock = null;
        int collisions = 0;

        EdgeHit hit;
        while ((hit = search.findNearest(physicsWorld, sweep, contactEdge)) != null) {
            if (collisions == 0) {
                firstFraction = hit.fraction;
            }
            contactEdge = hit.edge;
            contactBlock = hit.block;

            maxImpactSpeed = Math.max(maxImpactSpeed, sweep.impactSpeed(hit, edges));
            sweep.resolve(hit, edges, particles.bounce(row));

            if (!sweep.hasTimeLeft()) {
                break;
            }
            if (++collisions == MAX_COLLISIONS_PER_STEP) {
                sweep.parkOnLastContact();
                break;
            }
        }

        if (contactEdge >= 0) {
            particles.setContact(row, edges.ownerEntity(contactEdge), contactEdge - contactBlock.start);
        } else {
            particles.clearContact(row);
        }

        particles.setImpactSpeed(row, maxImpactSpeed);
        sweep.writeTo(particles, row);

        return firstFraction;
    }

}
