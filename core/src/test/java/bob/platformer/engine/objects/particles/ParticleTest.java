package bob.platformer.engine.objects.particles;

import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ParticleTest extends AcceptanceTest {

    private static final float DELTA = 0.1f;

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

        assertThat(particle.getContactSolid()).isSameAs(floor);
        assertThat(particle.getContactEdge()).isNotNull();
        assertThat(particle.getContactEdge().vector1.x).isCloseTo(-5f, within(0.001f));
        assertThat(particle.getContactEdge().vector1.y).isCloseTo(-0.5f, within(0.001f));
        assertThat(particle.getContactEdge().vector2.x).isCloseTo(5f, within(0.001f));
        assertThat(particle.getContactEdge().vector2.y).isCloseTo(-0.5f, within(0.001f));
        assertThat(particle.getX()).isCloseTo(0f, within(0.001f));
        assertThat(particle.getY()).isCloseTo(-0.5f, within(0.001f));
        assertThat(particle.getVx()).isCloseTo(0f, within(0.001f));
        assertThat(particle.getVy()).isCloseTo(0f, within(0.001f));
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

}
