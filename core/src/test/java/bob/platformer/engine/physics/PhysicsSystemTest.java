package bob.platformer.engine.physics;

import bob.platformer.engine.objects.particles.Particle;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Pins the trajectory fraction {@link PhysicsSystem#step} scores candidate hits with as a genuine
 * time of impact - the fraction of this frame's displacement, measured from the trajectory origin,
 * at which the particle reaches the winning intersection (see
 * docs/backlog/part-2/01-trajectory-fraction.md).
 *
 * <p>The value is unobservable through the particle row: resolution snaps to the hit point, so the
 * fraction only ever picks the winner and an offset shared by every candidate changes nothing. That
 * is exactly why {@code step} returns it and why these tests call {@code step} directly instead of
 * going through {@link PhysicsWorld#step(float)} like the other physics tests.
 */
class PhysicsSystemTest extends AcceptanceTest {

    private static final float DELTA = 0.1f;

    private void syncSolids() {
        PhysicsWorld.getInstance().syncSolids(Solids.getInstance().getSolids());
    }

    private float step(Particle particle) {
        return PhysicsSystem.step(PhysicsWorld.getInstance(), particle.getRow(), DELTA);
    }

    @Test
    void fractionOfTheWinningHitIsTheTimeOfImpactAlongThisFramesDisplacement() {
        // EdgeMath's intersection tolerance (see ParticleTest and EdgeMathTest) only accepts a hit
        // whose own trajectory-parameter is within .05 of the segment - in practice this means the
        // particle must already be almost touching the surface at the start of the frame, so the
        // crossing point is always close to the trajectory origin S. That is exactly the regime P2-01
        // matters in: the origin-less expression (X . D) / |D|^2 is dominated by S, which the
        // constant-offset argument (see PhysicsSystem's comment) says cannot move *which* hit wins,
        // but the *value* it reports is nowhere near the true [0, 1] time of impact once S is away
        // from the world origin - see the arithmetic below.
        //
        // The particle must start away from the origin for this to prove anything: with S = (0, 0)
        // the old and new expressions agree and the test would pass either way.
        Solid floor = Solids.createSolid();
        floor.addVertex(new Vector2(-5f, 4.995f));
        floor.addVertex(new Vector2(25f, 4.995f));
        floor.addVertex(new Vector2(25f, -2f));
        floor.addVertex(new Vector2(-5f, -2f));
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(20f, 5f);
        particle.setVelocity(0f, -1f);

        // integration: vy = (-1 - 12 * 0.1) * 0.9 = -1.98, so this frame's displacement D is
        // (0, -0.198) and the trajectory runs (20, 5) -> (20, 4.802). It crosses the floor's top edge
        // (y = 4.995) after covering a gap of 0.005 out of a total drop of 0.198:
        //     ((20 - 20) * 0 + (4.995 - 5) * -0.198) / 0.198^2 = 0.005 / 0.198 = 0.0252525...
        // Without the origin term the same hit scores (20 * 0 + 4.995 * -0.198) / 0.198^2 = -25.23,
        // which is not a time of impact of anything - it is dominated by the particle's absolute
        // position, which P2-01's context section calls out as exactly the bug being fixed.
        float fraction = step(particle);

        assertThat(particle.getContactSolid())
            .as("the particle must actually reach the floor, or the fraction below is vacuous")
            .isSameAs(floor);
        assertThat(fraction).isCloseTo(0.0252525f, within(1e-4f));
    }

    @Test
    void fractionIsPositiveInfinityWhenNothingIsHit() {
        Particle particle = new Particle();
        particle.setPosition(0f, 1f);
        particle.setVelocity(10f, -8.8f);

        float fraction = step(particle);

        assertThat(particle.getContactSolid()).isNull();
        assertThat(fraction).isEqualTo(Float.POSITIVE_INFINITY);
    }

}
