package bob.platformer.engine.objects.solids;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SolidTest extends AcceptanceTest {

    @Test
    void getShapeReturnsBaseShapeTransformedByPosition() {
        Solid solid = new Solid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        solid.getPosition().set(5f, 7f);

        List<Vector2> shapeVertices = solid.getShape().getVertices();

        assertThat(shapeVertices.get(0).x).isCloseTo(5f, within(0.0001f));
        assertThat(shapeVertices.get(0).y).isCloseTo(7f, within(0.0001f));
        assertThat(shapeVertices.get(1).x).isCloseTo(6f, within(0.0001f));
        assertThat(shapeVertices.get(1).y).isCloseTo(7f, within(0.0001f));
    }

    @Test
    void mutatingTheReturnedShapeDoesNotAffectTheBaseShape() {
        Solid solid = new Solid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.getPosition().set(5f, 7f);

        solid.getShape().getVertices().getFirst().add(100f, 100f);

        Vector2 baseVertex = solid.getBaseVertices().getFirst();
        assertThat(baseVertex.x).isCloseTo(0f, within(0.0001f));
        assertThat(baseVertex.y).isCloseTo(0f, within(0.0001f));
    }

    @Test
    void reverseWindingReversesTheBaseVertexOrder() {
        Solid solid = new Solid();
        Vector2 a = new Vector2(0f, 0f);
        Vector2 b = new Vector2(1f, 0f);
        Vector2 c = new Vector2(1f, 1f);
        solid.addVertex(a);
        solid.addVertex(b);
        solid.addVertex(c);

        solid.reverseWinding();

        assertThat(solid.getBaseVertices()).containsExactly(c, b, a);
    }

    @Test
    void reverseWindingMarksTheShapeDirtySoTheEdgeRowsAreRebuilt() {
        // without this, syncSolids takes the position-only path - which compares position alone - and
        // an unmoved reversed solid keeps its old, wrongly ordered rows
        Solid solid = new Solid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        solid.addVertex(new Vector2(1f, 1f));
        solid.clearShapeDirty();

        solid.reverseWinding();

        assertThat(solid.isShapeDirty()).isTrue();
    }

    @Test
    void logicAddsVelocityToPositionEachCall() {
        Solid solid = new Solid();
        solid.getVelocity().set(1.5f, -2f);

        solid.logic();
        solid.logic();

        assertThat(solid.getPosition().x).isCloseTo(3f, within(0.0001f));
        assertThat(solid.getPosition().y).isCloseTo(-4f, within(0.0001f));
    }

}
