package bob.platformer.engine.objects.solids;

import bob.platformer.engine.ecs.EdgeBlockRef;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SolidsTest extends AcceptanceTest {

    @Test
    void createSolidRegistersItIntoGetSolids() {
        Solid solid = Solids.createSolid();

        assertThat(Solids.getInstance().getSolids()).containsExactly(solid);
    }

    @Test
    void createOscillatingSquareRegistersAnOscillatingSquare() {
        OscillatingSquare square = Solids.createOscillatingSquare();

        assertThat(Solids.getInstance().getSolids()).containsExactly(square);
    }

    @Test
    void clearSolidsEmptiesTheList() {
        Solids.createSolid();
        Solids.createOscillatingSquare();

        Solids.clearSolids();

        assertThat(Solids.getInstance().getSolids()).isEmpty();
    }

    @Test
    void clearSolidsForgetsDestroyedSolidsRememberedPositions() {
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        solid.getPosition().set(3f, 3f);
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(Solids.getInstance().getSolids());
        int entity = solid.getEntity();

        Solids.clearSolids();

        assertThat(physicsWorld.hasRememberedPosition(entity)).isFalse();
    }

    @Test
    void destroySolidRemovesOnlyThatSolidAndKeepsTheOthersInCreationOrder() {
        Solid a = Solids.createSolid();
        Solid b = Solids.createSolid();
        Solid c = Solids.createSolid();

        Solids.destroySolid(b);

        // order matters, not just membership: World tracks entities in creation order and level
        // save/load plus the editor's solids.get(i) indexing both depend on it
        assertThat(Solids.getInstance().getSolids()).containsExactly(a, c);
    }

    @Test
    void destroySolidForgetsTheDestroyedSolidsRememberedPosition() {
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        solid.getPosition().set(3f, 3f);
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(Solids.getInstance().getSolids());
        int entity = solid.getEntity();

        Solids.destroySolid(solid);

        assertThat(physicsWorld.hasRememberedPosition(entity)).isFalse();
    }

    @Test
    void destroyingTheSameSolidTwiceIsANoOp() {
        Solid a = Solids.createSolid();
        Solid b = Solids.createSolid();
        Solids.destroySolid(a);

        assertThatCode(() -> Solids.destroySolid(a)).doesNotThrowAnyException();

        assertThat(Solids.getInstance().getSolids()).containsExactly(b);
    }

    @Test
    void destroyingAnUnboundOrNullSolidIsANoOp() {
        Solid registered = Solids.createSolid();
        Solid unbound = new Solid();   // never went through registerSolid, so entity is UNBOUND_ENTITY

        assertThatCode(() -> Solids.destroySolid(unbound)).doesNotThrowAnyException();
        assertThatCode(() -> Solids.destroySolid(null)).doesNotThrowAnyException();

        assertThat(Solids.getInstance().getSolids()).containsExactly(registered);
    }

    @Test
    void syncSolidsSkipsAnUnregisteredSolidRatherThanKeyingRowsOnTheUnboundSentinel() {
        // a PhysicsWorld assertion, but it lives here because Solid's constructor is package-private
        // - this package is the only place an unbound Solid can be built at all, which is also why
        // the guard it pins is unreachable through Solids.getSolids()
        Solid registered = Solids.createSolid();
        registered.addVertex(new Vector2(0f, 0f));
        registered.addVertex(new Vector2(1f, 0f));

        Solid unbound = new Solid();
        unbound.addVertex(new Vector2(0f, 0f));
        unbound.addVertex(new Vector2(1f, 0f));

        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(List.of(registered, unbound));

        assertThat(physicsWorld.edges().rowCount()).isEqualTo(2);
        assertThat(physicsWorld.edges().ownerEntity(0)).isEqualTo(registered.getEntity());
        assertThat(physicsWorld.world().get(unbound.getEntity(), EdgeBlockRef.class)).isNull();
    }

    @Test
    void logicCallsLogicOnEveryRegisteredSolid() {
        Solid solidA = Solids.createSolid();
        solidA.getVelocity().set(2f, 3f);
        Solid solidB = Solids.createSolid();
        solidB.getVelocity().set(-1f, 4f);

        Solids.logic();

        assertThat(solidA.getPosition().x).isCloseTo(2f, within(0.0001f));
        assertThat(solidA.getPosition().y).isCloseTo(3f, within(0.0001f));
        assertThat(solidB.getPosition().x).isCloseTo(-1f, within(0.0001f));
        assertThat(solidB.getPosition().y).isCloseTo(4f, within(0.0001f));
    }

    @Test
    void drawDrawsOneLineForEveryEdgeWorld() {
        PhysicsWorld.getInstance().edges().addEdge(1f, 2f, 3f, 4f, 0f, 0);
        PhysicsWorld.getInstance().edges().addEdge(2f, 3f, 5f, 8f, 0f, 1);
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Solids.draw(shapeRenderer);

        verify(shapeRenderer).line(1f, 2f, 3f, 4f);
        verify(shapeRenderer).line(2f, 3f, 5f, 8f);
    }

    @Test
    void drawRendersRegisteredSolidsEdges() {
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        solid.addVertex(new Vector2(1f, 1f));
        PhysicsWorld.getInstance().syncSolids(Solids.getInstance().getSolids());
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Solids.draw(shapeRenderer);

        verify(shapeRenderer).line(0f, 0f, 1f, 0f);
        verify(shapeRenderer).line(1f, 0f, 1f, 1f);
        verify(shapeRenderer).line(1f, 1f, 0f, 0f);
    }
}
