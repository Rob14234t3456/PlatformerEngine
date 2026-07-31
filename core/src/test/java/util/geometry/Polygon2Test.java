package util.geometry;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class Polygon2Test {

    @Test
    void getEdgesReturnsOneEdgePerVertexAndWrapsLastToFirst() {
        Polygon2 polygon = new Polygon2();
        Vector2 a = new Vector2(0, 0);
        Vector2 b = new Vector2(1, 0);
        Vector2 c = new Vector2(1, 1);
        polygon.addVertex(a);
        polygon.addVertex(b);
        polygon.addVertex(c);

        List<Line2> edges = polygon.getEdges();

        assertThat(edges).hasSize(3);
        assertThat(edges.get(0).vector1).isSameAs(a);
        assertThat(edges.get(0).vector2).isSameAs(b);
        assertThat(edges.get(1).vector1).isSameAs(b);
        assertThat(edges.get(1).vector2).isSameAs(c);
        assertThat(edges.get(2).vector1).isSameAs(c);
        assertThat(edges.get(2).vector2).isSameAs(a);
    }

    /** A unit square wound the way the collision sweep requires, in the engine's y-up world space. */
    private static Polygon2 clockwiseUnitSquare() {
        Polygon2 polygon = new Polygon2();
        polygon.addVertex(new Vector2(0, 0));
        polygon.addVertex(new Vector2(0, 1));
        polygon.addVertex(new Vector2(1, 1));
        polygon.addVertex(new Vector2(1, 0));
        return polygon;
    }

    @Test
    void signedAreaIsNegativeForAClockwisePolygonInYUpSpace() {
        assertThat(clockwiseUnitSquare().signedArea()).isCloseTo(-1f, within(0.0001f));
    }

    @Test
    void signedAreaIsPositiveForACounterClockwisePolygon() {
        Polygon2 polygon = new Polygon2();
        polygon.addVertex(new Vector2(0, 0));
        polygon.addVertex(new Vector2(1, 0));
        polygon.addVertex(new Vector2(1, 1));
        polygon.addVertex(new Vector2(0, 1));

        assertThat(polygon.signedArea()).isCloseTo(1f, within(0.0001f));
    }

    @Test
    void signedAreaIsZeroBelowThreeVerticesSinceThereIsNoWindingToHaveAnOpinionAbout() {
        Polygon2 empty = new Polygon2();
        Polygon2 point = new Polygon2();
        point.addVertex(new Vector2(3, 4));
        Polygon2 segment = new Polygon2();
        segment.addVertex(new Vector2(3, 4));
        segment.addVertex(new Vector2(-2, 7));

        assertThat(empty.signedArea()).isCloseTo(0f, within(0.0001f));
        assertThat(point.signedArea()).isCloseTo(0f, within(0.0001f));
        assertThat(segment.signedArea()).isCloseTo(0f, within(0.0001f));
    }

    @Test
    void signedAreaIsIndependentOfWhichVertexTheRingStartsAt() {
        Polygon2 rotated = new Polygon2();
        rotated.addVertex(new Vector2(1, 1));
        rotated.addVertex(new Vector2(1, 0));
        rotated.addVertex(new Vector2(0, 0));
        rotated.addVertex(new Vector2(0, 1));

        assertThat(rotated.signedArea()).isCloseTo(clockwiseUnitSquare().signedArea(), within(0.0001f));
    }

    @Test
    void isClockwiseAgreesWithTheSignOfSignedArea() {
        Polygon2 clockwise = clockwiseUnitSquare();
        Polygon2 counterClockwise = clockwiseUnitSquare();
        counterClockwise.reverse();

        assertThat(clockwise.isClockwise()).isTrue();
        assertThat(counterClockwise.isClockwise()).isFalse();
    }

    @Test
    void isClockwiseIsFalseForADegeneratePolygonWhichHasNoWinding() {
        Polygon2 segment = new Polygon2();
        segment.addVertex(new Vector2(0, 0));
        segment.addVertex(new Vector2(1, 1));

        assertThat(segment.isClockwise()).isFalse();
    }

    @Test
    void reverseReversesTheVertexOrderInPlaceAndFlipsTheSignedArea() {
        Polygon2 polygon = clockwiseUnitSquare();
        Vector2 first = polygon.getVertices().get(0);
        Vector2 last = polygon.getVertices().get(3);

        polygon.reverse();

        assertThat(polygon.getVertices().get(0)).isSameAs(last);
        assertThat(polygon.getVertices().get(3)).isSameAs(first);
        assertThat(polygon.signedArea()).isCloseTo(1f, within(0.0001f));
    }

    @Test
    void reversingTwiceRestoresTheOriginalOrder() {
        Polygon2 polygon = clockwiseUnitSquare();
        List<Vector2> original = List.copyOf(polygon.getVertices());

        polygon.reverse();
        polygon.reverse();

        assertThat(polygon.getVertices()).containsExactlyElementsOf(original);
    }

    @Test
    void cpyProducesADeepCopyThatDoesNotAffectTheOriginal() {
        Polygon2 polygon = new Polygon2();
        polygon.addVertex(new Vector2(1, 1));

        Polygon2 copy = polygon.cpy();
        copy.getVertices().get(0).set(999, 999);

        assertThat(polygon.getVertices().get(0).x).isCloseTo(1f, within(0.0001f));
        assertThat(polygon.getVertices().get(0).y).isCloseTo(1f, within(0.0001f));
        assertThat(copy.getVertices().get(0).x).isCloseTo(999f, within(0.0001f));
    }

    @Test
    void transformTranslatesEveryVertexInPlaceAndReturnsThis() {
        Polygon2 polygon = new Polygon2();
        polygon.addVertex(new Vector2(0, 0));
        polygon.addVertex(new Vector2(1, 1));

        Polygon2 result = polygon.transform(new Vector2(2, 3));

        assertThat(result).isSameAs(polygon);
        assertThat(polygon.getVertices().get(0).x).isCloseTo(2f, within(0.0001f));
        assertThat(polygon.getVertices().get(0).y).isCloseTo(3f, within(0.0001f));
        assertThat(polygon.getVertices().get(1).x).isCloseTo(3f, within(0.0001f));
        assertThat(polygon.getVertices().get(1).y).isCloseTo(4f, within(0.0001f));
    }

}
