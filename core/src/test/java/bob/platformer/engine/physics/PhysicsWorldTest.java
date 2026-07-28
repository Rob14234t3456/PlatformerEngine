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
 *
 * <p>Also pins {@code lastSyncedPosition} lifecycle: {@code forgetSolid} and the aliasing hazard a
 * recycled entity id would otherwise create for {@code positionChanged}.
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

    @Test
    void destroySolidRebuildsTheEdgeTableWithoutTheDestroyedSolidsRows() {
        Solid a = Solids.createSolid();
        a.addVertex(new Vector2(0f, 0f));
        a.addVertex(new Vector2(1f, 0f));

        Solid b = Solids.createSolid();
        b.addVertex(new Vector2(4f, 0f));
        b.addVertex(new Vector2(5f, 0f));
        b.addVertex(new Vector2(5f, 1f));

        Solid c = Solids.createSolid();
        c.addVertex(new Vector2(8f, 0f));
        c.addVertex(new Vector2(9f, 0f));

        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(Solids.getInstance().getSolids());
        int destroyedEntity = a.getEntity();

        Solids.destroySolid(a);
        physicsWorld.syncSolids(Solids.getInstance().getSolids());

        // b slides down to the front of the table and c follows it: the rebuild re-appends from the
        // now-shorter solid list rather than compacting in place, so every block is recomputed
        EdgeBlockRef bBlock = physicsWorld.world().get(b.getEntity(), EdgeBlockRef.class);
        assertThat(bBlock.start).isEqualTo(0);
        assertEdgeTableMatchesShape(physicsWorld, b);
        assertEdgeTableMatchesShape(physicsWorld, c);
        assertThat(physicsWorld.edges().rowCount()).isEqualTo(5);
        for (int row = 0; row < physicsWorld.edges().rowCount(); row++) {
            assertThat(physicsWorld.edges().ownerEntity(row)).isNotEqualTo(destroyedEntity);
        }
        assertThat(physicsWorld.world().get(destroyedEntity, EdgeBlockRef.class)).isNull();
    }

    @Test
    void forgetSolidRemovesTheEntitysRememberedPosition() {
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(Solids.getInstance().getSolids());
        int entity = solid.getEntity();

        physicsWorld.forgetSolid(entity);

        assertThat(physicsWorld.hasRememberedPosition(entity)).isFalse();
    }

    @Test
    void positionChangedIsNotFooledByAStaleEntryFromARecycledEntityId() {
        Solid a = Solids.createSolid();
        a.addVertex(new Vector2(0f, 0f));
        a.addVertex(new Vector2(1f, 0f));
        a.getPosition().set(3f, 3f);
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(Solids.getInstance().getSolids());

        Solids.clearSolids();
        physicsWorld.world().clear();

        Solid b = Solids.createSolid();
        b.addVertex(new Vector2(0f, 0f));
        b.addVertex(new Vector2(1f, 0f));
        b.getPosition().set(3f, 3f);
        // b has never been through syncSolids, so its shapeDirty flag would force a full rebuild
        // (which unconditionally repairs the map) - call positionChanged/rewriteBlock directly to
        // exercise the per-solid rewrite path a solid can only reach after that first rebuild, with
        // a manually-installed block of wrong placeholder rows standing in for a stale prior life.
        // The table is cleared first so the block's rows are unambiguously the placeholders, not
        // leftovers from a's real sync.
        List<Line2> bEdges = b.getShape().getEdges();
        physicsWorld.edges().clear();
        physicsWorld.world().set(b.getEntity(), new EdgeBlockRef(0, bEdges.size()));
        for (int i = 0; i < bEdges.size(); i++) {
            physicsWorld.edges().addEdge(0f, 0f, 0f, 0f, b.getFriction(), b.getEntity());
        }

        boolean changed = physicsWorld.positionChanged(b);
        assertThat(changed).isTrue();   // only true because forgetSolid pruned entity 0's stale entry
        physicsWorld.rewriteBlock(b);

        assertEdgeTableMatchesShape(physicsWorld, b);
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
