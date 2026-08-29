package bob.platformer.engine.physics;

import bob.platformer.engine.objects.particles.Particle;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ImpactSpeedTest extends AcceptanceTest {

    private static final float DELTA = 0.1f;
    private static final float GRAVITY = -12f;
    private static final float AIR_RESISTANCE = 1f;
    private static final float DRAG = 1f - (AIR_RESISTANCE * DELTA);
    private static final float TOLERANCE = 1e-3f;

    private static float velocityXThatIntegratesTo(float target) {
        return target / DRAG;
    }

    private static float velocityYThatIntegratesTo(float target) {
        return (target / DRAG) - (GRAVITY * DELTA);
    }

    private void syncSolids() {
        PhysicsWorld.getInstance().syncSolids(Solids.getInstance().getSolids());
    }

    private void step() {
        PhysicsWorld.getInstance().step(DELTA);
    }

    private Solid createFloor() {
        Solid floor = Solids.createSolid();
        floor.addVertex(new Vector2(-5f, -0.5f));
        floor.addVertex(new Vector2(5f, -0.5f));
        floor.addVertex(new Vector2(5f, -3f));
        floor.addVertex(new Vector2(-5f, -3f));
        syncSolids();
        return floor;
    }

    @Test
    void aStepThatHitsNothingRecordsExactlyZero() {
        Particle particle = new Particle();
        particle.setPosition(0f, 5f);
        particle.setVelocity(0f, velocityYThatIntegratesTo(-8f));

        step();

        assertThat(particle.getContactSolid()).isNull();
        assertThat(particle.getImpactSpeed()).isEqualTo(0f);
    }

    @Test
    void aHeadOnImpactRecordsTheClosingSpeed() {
        Solid floor = createFloor();

        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.setVelocity(0f, velocityYThatIntegratesTo(-8f));

        step();

        assertThat(particle.getContactSolid()).isSameAs(floor);
        assertThat(particle.getImpactSpeed()).isCloseTo(8f, within(TOLERANCE));
    }

    @Test
    void aGlancingImpactRecordsOnlyTheNormalComponent() {
        Solid ramp = Solids.createSolid();
        ramp.addVertex(new Vector2(-5.4f, 0.59f));
        ramp.addVertex(new Vector2(5.4f, -0.59f));
        ramp.addVertex(new Vector2(5.4f, -4f));
        ramp.addVertex(new Vector2(-5.4f, -4f));
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(0f, 0f);
        particle.setVelocity(velocityXThatIntegratesTo(27f), velocityYThatIntegratesTo(-3f));

        step();

        assertThat(particle.getContactSolid())
            .as("the grazing hit must actually register, or the assertions below prove nothing")
            .isSameAs(ramp);
        assertThat(Vector2.len(particle.getVx(), particle.getVy()))
            .as("the particle is still travelling fast along the surface")
            .isGreaterThan(25f);
        assertThat(particle.getImpactSpeed()).isGreaterThan(0f).isLessThan(0.2f);
    }

    @Test
    void aFreeStepAfterAnImpactClearsTheRecordedSpeed() {
        createFloor();

        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.setVelocity(0f, velocityYThatIntegratesTo(-8f));

        step();
        assertThat(particle.getImpactSpeed()).isCloseTo(8f, within(TOLERANCE));

        particle.setPosition(0f, 50f);
        particle.setVelocity(0f, 0f);
        step();

        assertThat(particle.getContactSolid()).isNull();
        assertThat(particle.getImpactSpeed()).isEqualTo(0f);
    }

    @Test
    void aStepWithTwoHitsRecordsTheLargestNotTheLast() {
        Solid ledge = Solids.createSolid();
        ledge.addVertex(new Vector2(-5f, 0f));
        ledge.addVertex(new Vector2(0f, 0f));
        ledge.addVertex(new Vector2(5f, 0.5f));
        ledge.addVertex(new Vector2(5f, -4f));
        ledge.addVertex(new Vector2(-5f, -4f));
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(-0.5f, 0f);
        particle.setVelocity(velocityXThatIntegratesTo(10f), velocityYThatIntegratesTo(-20f));

        step();

        assertThat(particle.getContactEdge().vector2.x)
            .as("the step must end on the shallow ramp, so the second, smaller hit happened")
            .isCloseTo(5f, within(TOLERANCE));
        assertThat(particle.getContactEdge().vector2.y).isCloseTo(0.5f, within(TOLERANCE));
        assertThat(particle.getImpactSpeed()).isCloseTo(20f, within(TOLERANCE));
    }

}
