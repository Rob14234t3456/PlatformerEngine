package bob.platformer.engine.physics;

import bob.platformer.engine.ecs.EdgeBlockRef;
import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.objects.solids.OscillatingSquare;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import util.geometry.Line2;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Pins the flattening step ({@code PhysicsWorld.syncSolids}): the edge rows it produces must match
 * what {@code Solid.getShape().getEdges()} would produce directly, for both a static solid and one
 * that moves between syncs (an {@link OscillatingSquare}). This is what proves the data model didn't
 * change collision behaviour before the sweep itself (PhysicsSystem) is switched over to read it.
 */
class PhysicsWorldTest {

    @BeforeEach
    @AfterEach
    void resetPhysicsWorldAndSolids() {
        PhysicsWorld.getInstance().clear();
        Solids.clearSolids();
        // a Player singleton left over from another test class would hold a now out-of-bounds row
        // (see testsupport.AcceptanceTest) - this class isn't an AcceptanceTest, so reset it here too
        Player.setInstanceForTesting(null);
    }

    @Test
    void syncSolidsFlattensAStaticSolidsEdgesInOrder() {
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        solid.addVertex(new Vector2(1f, 1f));
        solid.getPosition().set(5f, 7f);

        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(Solids.getInstance().getSolids());

        assertEdgeTableMatchesShape(physicsWorld, solid);
    }

    @Test
    void syncSolidsFlattensMultipleSolidsIntoContiguousNonOverlappingBlocks() {
        Solid first = Solids.createSolid();
        first.addVertex(new Vector2(0f, 0f));
        first.addVertex(new Vector2(1f, 0f));

        Solid second = Solids.createSolid();
        second.addVertex(new Vector2(0f, 0f));
        second.addVertex(new Vector2(1f, 0f));
        second.addVertex(new Vector2(1f, 1f));

        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        List<Solid> solids = Solids.getInstance().getSolids();
        physicsWorld.syncSolids(solids);

        assertEdgeTableMatchesShape(physicsWorld, first);
        assertEdgeTableMatchesShape(physicsWorld, second);

        EdgeBlockRef firstBlock = physicsWorld.world().get(first.getEntity(), EdgeBlockRef.class);
        EdgeBlockRef secondBlock = physicsWorld.world().get(second.getEntity(), EdgeBlockRef.class);
        assertThat(firstBlock.start).isEqualTo(0);
        assertThat(firstBlock.count).isEqualTo(2);
        assertThat(secondBlock.start).isEqualTo(2);
        assertThat(secondBlock.count).isEqualTo(3);
        assertThat(physicsWorld.edges().rowCount()).isEqualTo(5);
    }

    @Test
    void syncSolidsRewritesAMovingSolidsBlockInPlaceAcrossMultipleLogicCalls() {
        OscillatingSquare square = Solids.createOscillatingSquare();

        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        List<Solid> solids = Solids.getInstance().getSolids();

        physicsWorld.syncSolids(solids);
        assertEdgeTableMatchesShape(physicsWorld, square);
        int rowCountAfterFirstSync = physicsWorld.edges().rowCount();

        for (int i = 0; i < 5; i++) {
            square.logic();
            physicsWorld.syncSolids(solids);
            assertEdgeTableMatchesShape(physicsWorld, square);
        }

        // moving an already-registered solid rewrites its block in place; it never grows the table
        assertThat(physicsWorld.edges().rowCount()).isEqualTo(rowCountAfterFirstSync);
    }

    @Test
    void syncSolidsDoesNothingWhenNothingChanged() {
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));

        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        List<Solid> solids = Solids.getInstance().getSolids();
        physicsWorld.syncSolids(solids);

        float x1Before = physicsWorld.edges().x1(0);
        physicsWorld.syncSolids(solids);

        assertThat(physicsWorld.edges().x1(0)).isCloseTo(x1Before, within(1e-6f));
        assertThat(physicsWorld.edges().rowCount()).isEqualTo(2);
    }

    private void assertEdgeTableMatchesShape(PhysicsWorld physicsWorld, Solid solid) {
        List<Line2> expectedEdges = solid.getShape().getEdges();
        EdgeBlockRef block = physicsWorld.world().get(solid.getEntity(), EdgeBlockRef.class);

        assertThat(block.count).isEqualTo(expectedEdges.size());
        for (int i = 0; i < expectedEdges.size(); i++) {
            Line2 expected = expectedEdges.get(i);
            int row = block.start + i;
            assertThat(physicsWorld.edges().x1(row)).isCloseTo(expected.vector1.x, within(1e-4f));
            assertThat(physicsWorld.edges().y1(row)).isCloseTo(expected.vector1.y, within(1e-4f));
            assertThat(physicsWorld.edges().x2(row)).isCloseTo(expected.vector2.x, within(1e-4f));
            assertThat(physicsWorld.edges().y2(row)).isCloseTo(expected.vector2.y, within(1e-4f));
            assertThat(physicsWorld.edges().ownerEntity(row)).isEqualTo(solid.getEntity());
        }
    }

}
