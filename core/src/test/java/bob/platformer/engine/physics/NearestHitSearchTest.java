package bob.platformer.engine.physics;

import bob.platformer.engine.ecs.EdgeBlockRef;
import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.objects.solids.Solids;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class NearestHitSearchTest {

    private static final float DELTA = 0.1f;
    private static final float TOLERANCE = 1e-4f;

    private final PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
    private final NearestHitSearch search = new NearestHitSearch();

    @BeforeEach
    @AfterEach
    void resetPhysicsWorldAndSolids() {
        PhysicsWorld.getInstance().clear();
        Solids.clearSolids();
        Player.setInstanceForTesting(null);
    }

    private Sweep fallingSweep() {
        return new Sweep(0f, 1f, 0f, -20f, DELTA);
    }

    private int addEdge(float x1, float y1, float x2, float y2, float dx, float dy, boolean live) {
        int entity = physicsWorld.world().createEntity();
        int row = physicsWorld.edges().addEdge(x1, y1, x2, y2, 0f, dx, dy, entity);
        if (live) {
            physicsWorld.world().set(entity, new EdgeBlockRef(row, 1));
        }
        return row;
    }

    private int addFloorAt(float y) {
        return addEdge(-5f, y, 5f, y, 0f, 0f, true);
    }

    private EdgeHit findNearest(Sweep sweep) {
        return search.findNearest(physicsWorld, sweep, -1);
    }

    @Test
    void anEmptyEdgeTableProducesNoHit() {
        assertThat(findNearest(fallingSweep())).isNull();
    }

    @Test
    void aFloorInThePathOfTheSweepIsHit() {
        int floor = addFloorAt(0f);

        EdgeHit hit = findNearest(fallingSweep());

        assertThat(hit).isNotNull();
        assertThat(hit.edge).isEqualTo(floor);
        assertThat(hit.fraction).isCloseTo(0.5f, within(TOLERANCE));
        assertThat(hit.pointX).isCloseTo(0f, within(TOLERANCE));
        assertThat(hit.pointY).isCloseTo(0f, within(TOLERANCE));
        assertThat(hit.relativeVx).isCloseTo(0f, within(TOLERANCE));
        assertThat(hit.relativeVy).isCloseTo(-20f, within(TOLERANCE));
        assertThat(hit.block.start).isEqualTo(floor);
    }

    @Test
    void anEdgeApproachedFromItsInsideIsIgnored() {
        addEdge(5f, 0f, -5f, 0f, 0f, 0f, true);

        assertThat(findNearest(fallingSweep())).isNull();
    }

    @Test
    void anEdgeThatTheSweepFallsShortOfIsIgnored() {
        addFloorAt(-3f);

        assertThat(findNearest(fallingSweep())).isNull();
    }

    @Test
    void anEdgeOffToTheSideOfTheTrajectoryIsIgnored() {
        addEdge(20f, 0f, 30f, 0f, 0f, 0f, true);

        assertThat(findNearest(fallingSweep())).isNull();
    }

    @Test
    void theNearestEdgeWinsRegardlessOfRowOrder() {
        addFloorAt(0f);
        int nearer = addFloorAt(0.5f);

        EdgeHit hit = findNearest(fallingSweep());

        assertThat(hit.edge).isEqualTo(nearer);
        assertThat(hit.fraction).isCloseTo(0.25f, within(TOLERANCE));
    }

    @Test
    void theExcludedEdgeIsSkippedSoTheNextOneWins() {
        int further = addFloorAt(0f);
        int nearer = addFloorAt(0.5f);

        EdgeHit hit = search.findNearest(physicsWorld, fallingSweep(), nearer);

        assertThat(hit.edge).isEqualTo(further);
        assertThat(hit.fraction).isCloseTo(0.5f, within(TOLERANCE));
    }

    @Test
    void anEdgeWhoseOwnerHasNoLiveBlockIsNotReported() {
        addEdge(-5f, 0f, 5f, 0f, 0f, 0f, false);

        assertThat(findNearest(fallingSweep())).isNull();
    }

    @Test
    void aNearerEdgeWithNoLiveBlockDoesNotShadowALiveOneBehindIt() {
        addEdge(-5f, 0.5f, 5f, 0.5f, 0f, 0f, false);
        int live = addFloorAt(0f);

        EdgeHit hit = findNearest(fallingSweep());

        assertThat(hit).isNotNull();
        assertThat(hit.edge).isEqualTo(live);
        assertThat(hit.fraction).isCloseTo(0.5f, within(TOLERANCE));
    }

    @Test
    void aMovingEdgeIsSweptAgainstTheRelativeVelocity() {
        int floor = addEdge(-5f, 0f, 5f, 0f, 1f, 0f, true);

        EdgeHit hit = findNearest(fallingSweep());

        assertThat(hit.edge).isEqualTo(floor);
        assertThat(hit.relativeVx).isCloseTo(-10f, within(TOLERANCE));
        assertThat(hit.relativeVy).isCloseTo(-20f, within(TOLERANCE));
        assertThat(hit.fraction).isCloseTo(0.5f, within(TOLERANCE));
        assertThat(hit.pointX).isCloseTo(0.5f, within(TOLERANCE));
        assertThat(hit.pointY).isCloseTo(0f, within(TOLERANCE));
    }

    @Test
    void anEdgeOutrunningTheParticleIsNotHit() {
        addEdge(-5f, 0f, 5f, 0f, 0f, -4f, true);

        assertThat(findNearest(fallingSweep())).isNull();
    }

    @Test
    void aSweepWithNoTimeLeftHasNoTrajectoryToTest() {
        int floor = addFloorAt(0f);
        Sweep sweep = fallingSweep();
        EdgeHit consumed = new EdgeHit();
        consumed.set(floor, null, 1f, 0f, 0f, 0f, -20f);
        sweep.resolve(consumed, physicsWorld.edges(), 0f);

        assertThat(sweep.hasTimeLeft()).isFalse();
        assertThat(findNearest(sweep)).isNull();
    }

    @Test
    void theReturnedHitIsTheSameInstanceReusedAcrossCalls() {
        addFloorAt(0f);

        EdgeHit first = findNearest(fallingSweep());
        EdgeHit second = findNearest(fallingSweep());

        assertThat(second).isSameAs(first);
    }

}
