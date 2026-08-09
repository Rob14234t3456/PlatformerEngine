package bob.platformer.engine.objects.particles;

import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.math.Vector;
import com.badlogic.gdx.math.Vector2;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ParticleTest extends AcceptanceTest {

    private static final float DELTA = 0.1f;
    private static final Offset<Float> REASONABLE_OFFSET = within(0.0001f);

    /**
     * A real physics step only sees solids that have been flattened into the shared edge table, so
     * every test that expects a collision must sync after setting up its solids - this is exactly
     * what {@code Main.logic()} does every frame ({@code Solids.logic()} -> {@code syncSolids} ->
     * {@code step}), just invoked directly instead of through the frame loop.
     */
    private void syncSolids() {
        PhysicsWorld.getInstance().syncSolids(Solids.getInstance().getSolids());
    }

    /**
     * Steps every registered particle row, exactly as {@code Main.logic()} does. {@code Particle}
     * has no step method of its own: one used to exist and was called only from tests, so these
     * tests passed while the game's actual path was broken (see
     * {@code PlayerTest.inputIsVisibleToAWorldLevelPhysicsStep}). Driving the real entry point is
     * the point.
     */
    private void step() {
        PhysicsWorld.getInstance().step(DELTA);
    }

    private void moveSolids() {
        Solids.logic();
    }

    private Solid createWallWithFaceAtX(float faceX) {
        Solid wall = Solids.createSolid();
        wall.addVertex(new Vector2(faceX, -5f));
        wall.addVertex(new Vector2(faceX, 5f));
        wall.addVertex(new Vector2(faceX + 5f, 5f));
        wall.addVertex(new Vector2(faceX + 5f, -5f));
        return wall;
    }

    @Test
    void stepIntegratesGravityAndAirResistanceWithNoSolidsRegistered() {
        Particle particle = new Particle();
        particle.setPosition(0f, 0f);
        particle.setVelocity(2f, 5f);

        step();

        // vy = 5 + (-12 * 0.1) = 3.8; then air resistance: v += v * -1 * 0.1
        // vx = 2 + (2 * -1 * 0.1) = 1.8, vy = 3.8 + (3.8 * -1 * 0.1) = 3.42
        assertThat(particle.getVx()).isCloseTo(1.8f, within(0.0001f));
        assertThat(particle.getVy()).isCloseTo(3.42f, within(0.0001f));
        assertThat(particle.getX()).isCloseTo(0.18f, within(0.0001f));
        assertThat(particle.getY()).isCloseTo(0.342f, within(0.0001f));
        assertThat(particle.getContactSolid()).isNull();
        assertThat(particle.getContactEdge()).isNull();
    }

    @Test
    void stepLandsOnAFlatSolidAndSnapsToTheIntersectionPoint() {
        Solid floor = Solids.createSolid();
        floor.addVertex(new Vector2(-5f, -0.5f));
        floor.addVertex(new Vector2(5f, -0.5f));
        floor.addVertex(new Vector2(5f, -3f));
        floor.addVertex(new Vector2(-5f, -3f));
        syncSolids();

        // the particle starts exactly on the floor's top edge (y = -0.5): Line2's intersection
        // tolerance (see Line2Test) only accepts a hit whose "otherIntersection" fraction is close
        // to zero, which in practice means the particle must already be touching the edge at the
        // start of the frame - a particle merely approaching the floor this frame will not register
        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.setVelocity(0f, -1f);

        step();

        assertParticleCollidedWithSolid(particle, floor);
        assertThat(particle.getContactEdge().vector1.x).isCloseTo(-5f, REASONABLE_OFFSET);
        assertThat(particle.getContactEdge().vector1.y).isCloseTo(-0.5f, REASONABLE_OFFSET);
        assertThat(particle.getContactEdge().vector2.x).isCloseTo(5f, REASONABLE_OFFSET);
        assertThat(particle.getContactEdge().vector2.y).isCloseTo(-0.5f, REASONABLE_OFFSET);
        assertThat(particle.getX()).isCloseTo(0f, REASONABLE_OFFSET);
        assertThat(particle.getY()).isCloseTo(-0.5f, REASONABLE_OFFSET);
        assertThat(particle.getVx()).isCloseTo(0f, REASONABLE_OFFSET);
        assertThat(particle.getVy()).isCloseTo(0f, REASONABLE_OFFSET);
    }

    @Test
    void stepBouncesOffASlopeAtTheReflectedAngle_whenParticleIsFullyBouncy() {
        // A clockwise right-triangle whose hypotenuse runs from (-1, 1) to (1, -1) - the line
        // x + y = 0, with outward normal (1, 1)/sqrt(2). A particle travelling left into that
        // surface should come off it travelling straight up.
        Solid ramp = Solids.createSolid();
        ramp.addVertex(new Vector2(-1f, 1f));
        ramp.addVertex(new Vector2(1f, -1f));
        ramp.addVertex(new Vector2(-1f, -1f));
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(0f, 0f); // the hypotenuse's midpoint - see the note on the flat-floor
        particle.setVelocity(-1f, 1.2f); // test above for why contact must start on the edge
        particle.setBounce(1f);

        step();

        // The sweep runs on post-integration velocity, so the vy = 1.2 above is chosen to be exactly
        // cancelled by this frame's gravity: vy = 1.2 + (-12 * 0.1) = 0, then air resistance leaves
        // it at 0, and vx = -1 + (-1 * 0.1) = -0.9. So the velocity actually presented to the
        // surface is (-0.9, 0) - purely leftward, which is the case the reflection is being pinned
        // for. Reflecting about x + y = 0 maps (a, b) -> (-b, -a), giving (0, 0.9): straight up,
        // same speed. The residual vx is the tangential component surviving the ramp's friction:
        // tangent = (-0.045, 0.045) per frame, scaled by (1 - 0.005), leaves +0.000225 of x
        // displacement uncancelled, i.e. vx = 0.00225.
        assertParticleCollidedWithSolid(particle, ramp);
        assertThat(particle.getVx()).isCloseTo(0.00225f, REASONABLE_OFFSET);
        assertThat(particle.getVy()).isCloseTo(0.89775f, REASONABLE_OFFSET);
        assertThat(particle.getX()).isCloseTo(0.000225f, REASONABLE_OFFSET);
        assertThat(particle.getY()).isCloseTo(0.089775f, REASONABLE_OFFSET);
    }

    @Test
    void stepReturnsHalfTheApproachSpeed_whenParticleIsHalfBouncy() {
        // Restitution scales the normal component, so the same landing that stops dead at bounce = 0
        // (stepLandsOnAFlatSolidAndSnapsToTheIntersectionPoint) leaves at half its approach speed at
        // bounce = 0.5. A flat floor makes this exact: the tangential component is zero, so friction
        // has nothing to act on and the whole result is the reflected normal.
        Solid floor = Solids.createSolid();
        floor.addVertex(new Vector2(-5f, -0.5f));
        floor.addVertex(new Vector2(5f, -0.5f));
        floor.addVertex(new Vector2(5f, -3f));
        floor.addVertex(new Vector2(-5f, -3f));
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.setVelocity(0f, -1f);
        particle.setBounce(0.5f);

        step();

        // approach velocity after integration: vy = (-1 + (-12 * 0.1)) * 0.9 = -1.98
        assertParticleCollidedWithSolid(particle, floor);
        assertThat(particle.getVx()).isCloseTo(0f, REASONABLE_OFFSET);
        assertThat(particle.getVy()).isCloseTo(0.99f, REASONABLE_OFFSET);
    }

    @Test
    void step_resolvesAgainstNearestIntersection_notFirstIteratedOne() {
        // Pins code-review-report.md bug #3: PhysicsSystem.step() picks whichever qualifying
        // intersection is nearest along the trajectory, not whichever solid/edge/corner happens to
        // be iterated first. Both solids below sit within Line2's intersection tolerance of the
        // particle's start position, so both qualify; "near" (E = -0.002) is genuinely closer than
        // "far" (E = -0.008) and should win.
        Solid far = Solids.createSolid();
        far.addVertex(new Vector2(-5f, -0.008f));
        far.addVertex(new Vector2(5f, -0.008f));

        Solid near = Solids.createSolid();
        near.addVertex(new Vector2(-5f, -0.002f));
        near.addVertex(new Vector2(5f, -0.002f));
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(0f, 0f);
        particle.setVelocity(0f, -1f);

        step();

        assertThat(particle.getContactSolid()).isSameAs(near);
    }

    @Test
    void eachParticleHasIndependentContactState() {
        // Documents the fix for code-review-report.md bug #5: contact state used to be
        // "public static Solid onSolid", one slot shared by every Particle that will ever exist, so
        // stepping particleB would silently clobber particleA's grounded status back to null even
        // though particleB never touched particleA's solid. Contact is now derived per-instance from
        // each particle's own row, so both particles keep independent, simultaneously-correct state.
        Solid floor = Solids.createSolid();
        floor.addVertex(new Vector2(-5f, -0.5f));
        floor.addVertex(new Vector2(5f, -0.5f));
        floor.addVertex(new Vector2(5f, -3f));
        floor.addVertex(new Vector2(-5f, -3f));
        syncSolids();

        Particle particleA = new Particle();
        particleA.setPosition(0f, -0.5f);
        particleA.setVelocity(0f, -1f);

        Particle particleB = new Particle();
        particleB.setPosition(1000f, 100f);
        particleB.setVelocity(0f, -1f);

        step();

        assertThat(particleA.getContactSolid()).isSameAs(floor);
        assertThat(particleB.getContactSolid()).isNull();
    }

    @Test
    void stepStopsAtAWallItWouldOtherwiseCrossWithinASingleFrame() {
        Solid wall = createWallWithFaceAtX(1f);
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(0f, 0f);
        particle.setVelocity(30f, 0f);

        step();

        assertThat(particle.getX()).isLessThanOrEqualTo(1f);
        assertParticleCollidedWithSolid(particle, wall);
    }

    @Test
    void stepStopsAtAWallThatMovesOntoAStationaryParticle() {
        Solid wall = createWallWithFaceAtX(1f);
        wall.getVelocity().set(-1.5f, 0f);

        Particle particle = new Particle();
        particle.setPosition(0f, 0f);
        particle.setVelocity(0f, 0f);

        moveSolids();
        syncSolids();
        step();

        assertThat(particle.getX()).isLessThanOrEqualTo(-0.5f);
        assertParticleCollidedWithSolid(particle, wall);
    }

    private void assertParticleCollidedWithSolid(Particle particle, Solid solid) {
        assertThat(particle.getContactSolid()).isSameAs(solid);
        assertThat(particle.getContactEdge()).isNotNull();
    }

}
