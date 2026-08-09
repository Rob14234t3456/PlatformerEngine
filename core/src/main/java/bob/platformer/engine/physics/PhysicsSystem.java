package bob.platformer.engine.physics;

import bob.platformer.engine.ecs.EdgeBlockRef;
import com.badlogic.gdx.math.Vector2;

/**
 * The collision sweep, ported from the old {@code Particle.physicsStep()} to operate purely over
 * {@link ParticleTable}/{@link EdgeTable} rows via {@link EdgeMath} - no polygon rebuild and no
 * per-edge allocation on the hot path (the scratch {@link Vector2}s below are allocated once per
 * particle-step and reused across the whole edge loop, not once per edge).
 *
 * <p>Behaviour is an exact port of the original object-graph version: nearest-hit-wins (smallest
 * fraction of this frame's displacement, not first-iterated edge), and only a trajectory crossing
 * an edge from the correctly wound (clockwise) side counts as a hit ({@code determinant > 0}) - see
 * docs/physics-and-collision.md. Collision resolves against a single point (the particle's
 * position) - this port keeps that behaviour rather than introducing the 4-corner sweep some
 * now-removed tests assumed; a future circle-based model is the intended path for real particle
 * extent (see {@code ParticleTable.COL_RADIUS}).
 */
public final class PhysicsSystem {

    private static final float GRAVITY = -12f;
    private static final float AIR_RESISTANCE = 1f;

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
     * @return the winning hit's fraction of this frame's displacement, or
     *         {@link Float#POSITIVE_INFINITY} if nothing was hit. Returned rather than recorded
     *         anywhere: the value drives nothing in the game (resolution snaps to the hit point, and
     *         the fraction only picks the winner), so returning it is the only way a test can pin
     *         that it is a genuine time of impact - see {@code PhysicsSystemTest}.
     */
    static float step(PhysicsWorld physicsWorld, int row, float delta) {
        ParticleTable particles = physicsWorld.particles();
        EdgeTable edges = physicsWorld.edges();

        float x = particles.x(row);
        float y = particles.y(row);
        float vx = particles.vx(row);
        float vy = particles.vy(row);

        vy += GRAVITY * delta;
        vx += vx * -AIR_RESISTANCE * delta;
        vy += vy * -AIR_RESISTANCE * delta;

        // scale velocity by delta to check for intersection on this frame only
        Vector2 displacement = new Vector2(vx * delta, vy * delta);
        float trajectoryEndX = x + displacement.x;
        float trajectoryEndY = y + displacement.y;

        int bestEdge = -1;
        EdgeBlockRef bestBlock = null;
        float bestFraction = Float.POSITIVE_INFINITY;
        Vector2 bestPoint = new Vector2();
        Vector2 candidatePoint = new Vector2();

        int edgeCount = edges.rowCount();
        for (int edge = 0; edge < edgeCount; edge++) {
            float ex1 = edges.x1(edge);
            float ey1 = edges.y1(edge);
            float ex2 = edges.x2(edge);
            float ey2 = edges.y2(edge);

            // check if vectors are oriented with the normal i.e. ignore "escape" vectors
            // for this reason, we insist solid shapes are oriented clockwise
            // TODO check afterwards that the angle between the solid edge normal and the player position
            //  is positively oriented, so that the player doesn't get "caught" on the sharp corners of
            //  triangles
            float determinant = EdgeMath.determinant(ex1, ey1, ex2, ey2, x, y, trajectoryEndX, trajectoryEndY);
            if (determinant <= 0) {
                continue;
            }

            boolean hit = EdgeMath.intersect(ex1, ey1, ex2, ey2, x, y, trajectoryEndX, trajectoryEndY, candidatePoint);
            if (!hit) {
                continue;
            }

            // fraction of this frame's displacement at which the particle reaches the intersection
            // point, so that the nearest hit wins instead of whichever solid/edge happens to be
            // iterated first. Measured from the trajectory origin S = (x, y), which is still the
            // pre-integration position here: ((X - S) . D) / |D|^2. That makes it a genuine time of
            // impact in [0, 1] rather than only an ordering key - P2-09 puts curve hits on this same
            // scale, and cannot reproduce an arbitrary offset.
            //
            // Dropping the origin term (as this did before P2-01) shifts every candidate by the same
            // constant (S . D) / |D|^2, since S and D are fixed for the whole edge loop, so argmin is
            // unchanged and nearest-hit-wins was already correct. That is why restoring the term
            // moves nothing observable and looks like a no-op - do not "simplify" it back out.
            float fraction = displacement.isZero() ? 0
                : ((candidatePoint.x - x) * displacement.x + (candidatePoint.y - y) * displacement.y)
                    / displacement.len2();

            if (fraction < bestFraction) {
                // A destroyed solid's rows survive in EdgeTable until the next syncSolids rebuild,
                // but its EdgeBlockRef is already gone (Solids.destroySolid). Such a row is not a
                // collider - the solid no longer exists - and resolving it below would NPE. Main
                // syncs before it steps, so the game never reaches this state; the guard is here so
                // that ordering is not load-bearing. Checked in this branch rather than per-edge:
                // only a candidate that beats the current best pays for the lookup, and caching the
                // block removes the one this method used to do after the loop.
                EdgeBlockRef block = physicsWorld.world().get(edges.ownerEntity(edge), EdgeBlockRef.class);
                if (block == null) {
                    continue;
                }
                bestFraction = fraction;
                bestEdge = edge;
                bestBlock = block;
                bestPoint.set(candidatePoint);
            }
        }

        if (bestEdge >= 0) {
            // Split this frame's displacement into the two components the surface treats
            // differently: tangent (along the edge) and normal (into the edge). parallelize gives
            // the tangent by projecting onto the edge direction, so the normal is simply whatever
            // it discarded - no need to build, orient, or normalise a normal vector, and no
            // dependence on which way round the edge's endpoints happen to be stored.
            Vector2 tangent = new Vector2();
            EdgeMath.parallelize(0, 0, displacement.x, displacement.y,
                edges.x1(bestEdge), edges.y1(bestEdge), edges.x2(bestEdge), edges.y2(bestEdge),
                tangent);
            float normalX = displacement.x - tangent.x;
            float normalY = displacement.y - tangent.y;

            // Friction damps the tangent (sliding); bounce reflects the normal (restitution).
            // bounce = 0 negates the normal component entirely, leaving pure tangential slide -
            // byte-for-byte the pre-bounce behaviour, and the default for every particle, since
            // ParticleTable rows are zero-initialised. bounce = 1 flips it, which makes the whole
            // vector the mirror image of the incoming one about the edge line: identical to the
            // textbook d - 2(d.n)n, because d - 2*normal == tangent - normal.
            float friction = edges.friction(bestEdge);
            float bounce = particles.bounce(row);
            // unscale velocity by delta to give actual velocity
            vx = (tangent.x * (1 - friction) - normalX * bounce) / delta;
            vy = (tangent.y * (1 - friction) - normalY * bounce) / delta;
            x = bestPoint.x;
            y = bestPoint.y;

            particles.setContact(row, edges.ownerEntity(bestEdge), bestEdge - bestBlock.start);
        } else {
            particles.clearContact(row);
        }

        x += vx * delta;
        y += vy * delta;

        particles.setPosition(row, x, y);
        particles.setVelocity(row, vx, vy);

        return bestFraction;
    }

}
