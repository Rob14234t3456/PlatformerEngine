package bob.platformer.engine.physics;

import bob.platformer.engine.physics.store.FloatBufferAllocator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SweepTest {

    private static final float DELTA = 0.1f;
    private static final float TOLERANCE = 1e-5f;

    private final EdgeTable edges = new EdgeTable(FloatBufferAllocator.HEAP);

    private Sweep fallingSweep() {
        return new Sweep(0f, 1f, 0f, -10f, DELTA);
    }

    private int floorAt(float y) {
        return edges.addEdge(-5f, y, 5f, y, 0f, 1);
    }

    private int movingFloorAt(float y, float dx, float dy) {
        return edges.addEdge(-5f, y, 5f, y, 0f, dx, dy, 1);
    }

    private EdgeHit hitOn(int edge, float fraction) {
        EdgeHit hit = new EdgeHit();
        hit.set(edge, null, fraction, 0f, 0.5f, 4f, -10f);
        return hit;
    }

    @Test
    void theConstructorIntegratesTheWholeFrameUpFront() {
        Sweep sweep = fallingSweep();

        assertThat(sweep.delta()).isCloseTo(DELTA, within(TOLERANCE));
        assertThat(sweep.vx()).isCloseTo(0f, within(TOLERANCE));
        assertThat(sweep.vy()).isCloseTo(-10f, within(TOLERANCE));
        assertThat(sweep.remaining()).isCloseTo(DELTA, within(TOLERANCE));
        assertThat(sweep.endOfFrameX()).isCloseTo(0f, within(TOLERANCE));
        assertThat(sweep.endOfFrameY()).isCloseTo(0f, within(TOLERANCE));
        assertThat(sweep.hasTimeLeft()).isTrue();
    }

    @Test
    void resolvingAHitConsumesOnlyTheTimeUpToImpactAndSlidesOutTheRest() {
        Sweep sweep = fallingSweep();
        int edge = floorAt(0.5f);

        sweep.resolve(hitOn(edge, 0.5f), edges, 0f);

        assertThat(sweep.remaining()).isCloseTo(0.05f, within(TOLERANCE));
        assertThat(sweep.vx()).isCloseTo(4f, within(TOLERANCE));
        assertThat(sweep.vy()).isCloseTo(0f, within(TOLERANCE));
        assertThat(sweep.endOfFrameX()).isCloseTo(0.2f, within(TOLERANCE));
        assertThat(sweep.endOfFrameY()).isCloseTo(0.5f, within(TOLERANCE));
        assertThat(sweep.hasTimeLeft()).isTrue();
    }

    @Test
    void bounceIsAppliedToTheResolvedVelocityAndTheLeftoverTravel() {
        Sweep sweep = fallingSweep();
        int edge = floorAt(0.5f);

        sweep.resolve(hitOn(edge, 0.5f), edges, 1f);

        assertThat(sweep.vx()).isCloseTo(4f, within(TOLERANCE));
        assertThat(sweep.vy()).isCloseTo(10f, within(TOLERANCE));
        assertThat(sweep.endOfFrameX()).isCloseTo(0.2f, within(TOLERANCE));
        assertThat(sweep.endOfFrameY()).isCloseTo(1f, within(TOLERANCE));
    }

    @Test
    void aMovingEdgeAddsItsOwnMotionBackOntoTheResolvedVelocity() {
        Sweep sweep = fallingSweep();
        int edge = movingFloorAt(0.5f, 0.3f, 0f);

        sweep.resolve(hitOn(edge, 0.5f), edges, 0f);

        assertThat(sweep.vx()).isCloseTo(7f, within(TOLERANCE));
        assertThat(sweep.vy()).isCloseTo(0f, within(TOLERANCE));
        assertThat(sweep.endOfFrameX()).isCloseTo(0.2f, within(TOLERANCE));
        assertThat(sweep.endOfFrameY()).isCloseTo(0.5f, within(TOLERANCE));
    }

    @Test
    void theContactPointOfAMovingEdgeIsRewoundToTheInstantOfImpact() {
        Sweep sweep = fallingSweep();
        int edge = movingFloorAt(0.5f, 0.3f, 0f);
        sweep.resolve(hitOn(edge, 0.5f), edges, 0f);

        sweep.parkOnLastContact();

        assertThat(sweep.endOfFrameX()).isCloseTo(-0.15f, within(TOLERANCE));
        assertThat(sweep.endOfFrameY()).isCloseTo(0.5f, within(TOLERANCE));
    }

    @Test
    void theContactPointOfAStationaryEdgeIsTheImpactPointItself() {
        Sweep sweep = fallingSweep();
        int edge = floorAt(0.5f);
        sweep.resolve(hitOn(edge, 0.5f), edges, 0f);

        sweep.parkOnLastContact();

        assertThat(sweep.endOfFrameX()).isCloseTo(0f, within(TOLERANCE));
        assertThat(sweep.endOfFrameY()).isCloseTo(0.5f, within(TOLERANCE));
    }

    @Test
    void parkingBeforeAnyHitFallsBackToTheStartOfTheFrame() {
        Sweep sweep = fallingSweep();

        sweep.parkOnLastContact();

        assertThat(sweep.endOfFrameX()).isCloseTo(0f, within(TOLERANCE));
        assertThat(sweep.endOfFrameY()).isCloseTo(1f, within(TOLERANCE));
    }

    @Test
    void aFractionBeyondTheEndOfTheFrameIsClampedAndLeavesNoTime() {
        Sweep sweep = fallingSweep();
        int edge = floorAt(0.5f);

        sweep.resolve(hitOn(edge, 3f), edges, 0f);

        assertThat(sweep.remaining()).isCloseTo(0f, within(TOLERANCE));
        assertThat(sweep.hasTimeLeft()).isFalse();
        assertThat(sweep.endOfFrameX()).isCloseTo(0f, within(TOLERANCE));
        assertThat(sweep.endOfFrameY()).isCloseTo(0.5f, within(TOLERANCE));
    }

    @Test
    void aNegativeFractionIsClampedAndConsumesNoTime() {
        Sweep sweep = fallingSweep();
        int edge = floorAt(0.5f);

        sweep.resolve(hitOn(edge, -2f), edges, 0f);

        assertThat(sweep.remaining()).isCloseTo(DELTA, within(TOLERANCE));
        assertThat(sweep.hasTimeLeft()).isTrue();
        assertThat(sweep.endOfFrameX()).isCloseTo(0.4f, within(TOLERANCE));
        assertThat(sweep.endOfFrameY()).isCloseTo(0.5f, within(TOLERANCE));
    }

    @Test
    void consecutiveHitsEachConsumeAFractionOfWhatIsLeft() {
        Sweep sweep = fallingSweep();
        int edge = floorAt(0.5f);

        sweep.resolve(hitOn(edge, 0.5f), edges, 0f);
        sweep.resolve(hitOn(edge, 0.5f), edges, 0f);

        assertThat(sweep.remaining()).isCloseTo(0.025f, within(TOLERANCE));
        assertThat(sweep.hasTimeLeft()).isTrue();
    }

    @Test
    void edgeFrictionDampsTheSlideAlongTheSurface() {
        Sweep sweep = fallingSweep();
        int edge = edges.addEdge(-5f, 0.5f, 5f, 0.5f, 0.25f, 1);

        sweep.resolve(hitOn(edge, 0.5f), edges, 0f);

        assertThat(sweep.vx()).isCloseTo(3f, within(TOLERANCE));
        assertThat(sweep.endOfFrameX()).isCloseTo(0.15f, within(TOLERANCE));
    }

    @Test
    void writeToStoresTheEndOfFrameStateOnTheParticleRow() {
        ParticleTable particles = new ParticleTable(FloatBufferAllocator.HEAP);
        int row = particles.addParticle();
        Sweep sweep = fallingSweep();
        int edge = floorAt(0.5f);
        sweep.resolve(hitOn(edge, 0.5f), edges, 0f);

        sweep.writeTo(particles, row);

        assertThat(particles.x(row)).isCloseTo(0.2f, within(TOLERANCE));
        assertThat(particles.y(row)).isCloseTo(0.5f, within(TOLERANCE));
        assertThat(particles.vx(row)).isCloseTo(4f, within(TOLERANCE));
        assertThat(particles.vy(row)).isCloseTo(0f, within(TOLERANCE));
    }

    @Test
    void writeToOfAnUntouchedSweepStoresThePlainIntegratedFrame() {
        ParticleTable particles = new ParticleTable(FloatBufferAllocator.HEAP);
        int row = particles.addParticle();

        fallingSweep().writeTo(particles, row);

        assertThat(particles.x(row)).isCloseTo(0f, within(TOLERANCE));
        assertThat(particles.y(row)).isCloseTo(0f, within(TOLERANCE));
        assertThat(particles.vx(row)).isCloseTo(0f, within(TOLERANCE));
        assertThat(particles.vy(row)).isCloseTo(-10f, within(TOLERANCE));
    }

}
