package bob.platformer.engine.objects.solids;

import bob.platformer.engine.ecs.EdgeBlockRef;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import util.geometry.Line2;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
        Solids.setWireframeEnabled(true);
        PhysicsWorld.getInstance().edges().addEdge(1f, 2f, 3f, 4f, 0f, 0);
        PhysicsWorld.getInstance().edges().addEdge(2f, 3f, 5f, 8f, 0f, 1);
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Solids.drawWireframe(shapeRenderer);

        verify(shapeRenderer).line(1f, 2f, 3f, 4f);
        verify(shapeRenderer).line(2f, 3f, 5f, 8f);
    }

    @Test
    void drawDoesNotDrawEdgeLinesWhenWireframeIsDisabled() {
        PhysicsWorld.getInstance().edges().addEdge(1f, 2f, 3f, 4f, 0f, 0);
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Solids.drawWireframe(shapeRenderer);

        verify(shapeRenderer, never()).line(1f, 2f, 3f, 4f);
    }

    @Test
    void drawFillFillsRegisteredSolidsAsDarkGrayTriangles() {
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        solid.addVertex(new Vector2(1f, 1f));
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Solids.drawFill(shapeRenderer);

        verify(shapeRenderer).setColor(Color.DARK_GRAY);
        // the three placed vertices, wound as the ear clipper emitted them rather than as they were
        // added - a fill has no winding requirement, unlike the edges the sweep reads
        verify(shapeRenderer).triangle(1f, 1f, 1f, 0f, 0f, 0f);
    }

    @Test
    void drawFillSkipsASolidWithTooFewVerticesToTriangulate() {
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Solids.drawFill(shapeRenderer);

        verify(shapeRenderer, never()).triangle(anyFloat(), anyFloat(), anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

    @Test
    void drawFillIsIndependentOfTheWireframeToggle() {
        // the fill is the solid; the wireframe is an overlay on top of it, so turning the overlay
        // off must not leave the level invisible
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        solid.addVertex(new Vector2(1f, 1f));
        Solids.setWireframeEnabled(false);
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Solids.drawFill(shapeRenderer);

        // the three placed vertices, wound as the ear clipper emitted them rather than as they were
        // added - a fill has no winding requirement, unlike the edges the sweep reads
        verify(shapeRenderer).triangle(1f, 1f, 1f, 0f, 0f, 0f);
    }

    @Test
    void arrowheadStrokesStartAtTheMidpointAndTrailBackAlongTheEdge() {
        // a rightward edge from (0,0) to (2,0): midpoint (1,0), both strokes pointing back towards -x
        List<Line2> strokes = Solids.arrowhead(0f, 0f, 2f, 0f);

        assertThat(strokes).hasSize(2);
        strokes.forEach(stroke -> {
            assertThat(stroke.vector1.x).isCloseTo(1f, within(0.0001f));
            assertThat(stroke.vector1.y).isCloseTo(0f, within(0.0001f));
            // trailing, not leading - an arrow that overshot its own midpoint would point the wrong way
            assertThat(stroke.vector2.x).isLessThan(1f);
        });

        // splayed either side of the edge, so the two strokes read as an arrowhead rather than one line
        assertThat(strokes.get(0).vector2.y).isCloseTo(-strokes.get(1).vector2.y, within(0.0001f));
        assertThat(strokes.get(0).vector2.y).isNotCloseTo(0f, within(0.0001f));
    }

    @Test
    void arrowheadPointsTheOppositeWayWhenTheEdgeIsReversed() {
        // the whole point of the affordance: winding is visible, so reversing an edge must visibly
        // flip its arrow rather than drawing the same marks
        List<Line2> forwards = Solids.arrowhead(0f, 0f, 2f, 0f);
        List<Line2> backwards = Solids.arrowhead(2f, 0f, 0f, 0f);

        assertThat(forwards.get(0).vector2.x).isLessThan(1f);
        assertThat(backwards.get(0).vector2.x).isGreaterThan(1f);
    }

    @Test
    void arrowheadIsEmptyForAZeroLengthEdgeWhichHasNoDirection() {
        assertThat(Solids.arrowhead(3f, 4f, 3f, 4f)).isEmpty();
    }

    @Test
    void drawAddsAnArrowheadAtEveryEdgeMidpoint() {
        Solids.setWireframeEnabled(true);
        PhysicsWorld.getInstance().edges().addEdge(0f, 0f, 2f, 0f, 0f, 0);
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Solids.drawWireframe(shapeRenderer);

        List<Line2> expected = Solids.arrowhead(0f, 0f, 2f, 0f);
        verify(shapeRenderer).line(expected.get(0).vector1, expected.get(0).vector2);
        verify(shapeRenderer).line(expected.get(1).vector1, expected.get(1).vector2);
    }

    @Test
    void drawRendersRegisteredSolidsEdges() {
        Solids.setWireframeEnabled(true);
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        solid.addVertex(new Vector2(1f, 1f));
        PhysicsWorld.getInstance().syncSolids(Solids.getInstance().getSolids());
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Solids.drawWireframe(shapeRenderer);

        verify(shapeRenderer).line(0f, 0f, 1f, 0f);
        verify(shapeRenderer).line(1f, 0f, 1f, 1f);
        verify(shapeRenderer).line(1f, 1f, 0f, 0f);
    }
}
