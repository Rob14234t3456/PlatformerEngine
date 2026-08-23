package util.geometry;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class Line2Test {

    @Test
    void getVectorReturnsDisplacementFromVector1ToVector2() {
        Line2 line = new Line2(new Vector2(1, 2), new Vector2(4, 6));

        Vector2 vector = line.getVector();

        assertThat(vector.x).isCloseTo(3f, within(0.0001f));
        assertThat(vector.y).isCloseTo(4f, within(0.0001f));
    }

    @Test
    void getNormalIsPerpendicularUnitLengthRotatedCounterClockwise() {
        Line2 line = new Line2(new Vector2(1, 2), new Vector2(4, 6));

        Vector2 normal = line.getNormal();

        assertThat(normal.x).isCloseTo(-0.8f, within(0.0001f));
        assertThat(normal.y).isCloseTo(0.6f, within(0.0001f));
        assertThat(normal.len()).isCloseTo(1f, within(0.0001f));
    }

    @Test
    void intersectionDeterminantIsZeroForParallelLines() {
        Line2 line = new Line2(new Vector2(0, 0), new Vector2(1, 0));
        Line2 parallel = new Line2(new Vector2(0, 1), new Vector2(2, 1));

        assertThat(line.intersectionDeterminant(parallel)).isCloseTo(0f, within(0.0001f));
    }

    @Test
    void intersectionDeterminantHasSignConventionForNonParallelLines() {
        Line2 line = new Line2(new Vector2(0, 0), new Vector2(1, 0));
        Line2 other = new Line2(new Vector2(0, -1), new Vector2(0, 1));

        assertThat(line.intersectionDeterminant(other)).isCloseTo(-2f, within(0.0001f));
    }

    @Test
    void intersectionReturnsPresentWhenPointFallsWithinBothSegments() {
        Line2 line = new Line2(new Vector2(0, 0), new Vector2(10, 0));
        Line2 other = new Line2(new Vector2(5, 0), new Vector2(5, 5));

        Optional<Vector2> result = line.intersection(other);

        assertThat(result).isPresent();
        assertThat(result.get().x).isCloseTo(5f, within(0.0001f));
        assertThat(result.get().y).isCloseTo(0f, within(0.0001f));
    }

    @Test
    void intersectionIsEmptyWhenThisLinesFractionFallsOutsideItsSegment() {
        Line2 line = new Line2(new Vector2(0, 0), new Vector2(2, 0));
        Line2 other = new Line2(new Vector2(5, 0), new Vector2(5, 5));

        Optional<Vector2> result = line.intersection(other);

        assertThat(result).isEmpty();
    }

    @Test
    void intersectionIsEmptyForParallelLines() {
        Line2 line = new Line2(new Vector2(0, 0), new Vector2(1, 0));
        Line2 parallel = new Line2(new Vector2(0, 1), new Vector2(2, 1));

        assertThat(line.intersection(parallel)).isEmpty();
    }

    @Test
    void intersectionToleranceAppliesToTheLineParameter() {
        // "other" starts 1/32 of its own length past the crossing, so its fraction there is
        // -0.03125: inside the default 0.05 tolerance below zero, outside a tighter 0.01. Every
        // intermediate here is a power of two (the determinant is -8), so the boundary case is
        // decided by the comparison rather than by float rounding.
        Line2 line = new Line2(new Vector2(0, 0), new Vector2(8, 0));
        Line2 other = new Line2(new Vector2(5, 0.03125f), new Vector2(5, 1.03125f));

        Optional<Vector2> withDefaultTolerance = line.intersection(other);
        assertThat(withDefaultTolerance).isPresent();
        assertThat(withDefaultTolerance.get().x).isCloseTo(5f, within(0.0001f));
        assertThat(withDefaultTolerance.get().y).isCloseTo(0f, within(0.0001f));

        assertThat(line.intersection(other, 0.01f)).isEmpty();
        assertThat(line.intersection(other, 0.03125f)).isPresent();
    }

    @Test
    void intersectionToleranceAlsoAppliesToTheThisParameter() {
        // "this" (the edge) spans x=[0, 8]; the crossing sits at x=8.25, a fraction of 1.03125
        // past its far end. Applying the same tolerance symmetrically to both parameters means
        // this qualifies as a near-boundary graze instead of being rejected outright.
        Line2 line = new Line2(new Vector2(0, 0), new Vector2(8, 0));
        Line2 other = new Line2(new Vector2(8.25f, -0.5f), new Vector2(8.25f, 0.5f));

        Optional<Vector2> withDefaultTolerance = line.intersection(other);
        assertThat(withDefaultTolerance).isPresent();
        assertThat(withDefaultTolerance.get().x).isCloseTo(8.25f, within(0.0001f));
        assertThat(withDefaultTolerance.get().y).isCloseTo(0f, within(0.0001f));

        assertThat(line.intersection(other, 0.01f)).isEmpty();
        assertThat(line.intersection(other, 0.03125f)).isPresent();
    }

    @Test
    void parralelizeProjectsThisVectorOntoTheOtherLinesDirection() {
        Line2 line = new Line2(new Vector2(0, 0), new Vector2(3, 4));
        Line2 xAxis = new Line2(new Vector2(0, 0), new Vector2(1, 0));

        Vector2 result = line.parralelize(xAxis);

        assertThat(result.x).isCloseTo(3f, within(0.0001f));
        assertThat(result.y).isCloseTo(0f, within(0.0001f));
    }

    @Test
    void parralelizeProjectsOntoADiagonalDirection() {
        Line2 line = new Line2(new Vector2(0, 0), new Vector2(3, 4));
        Line2 diagonal = new Line2(new Vector2(0, 0), new Vector2(1, 1));

        Vector2 result = line.parralelize(diagonal);

        assertThat(result.x).isCloseTo(3.5f, within(0.0001f));
        assertThat(result.y).isCloseTo(3.5f, within(0.0001f));
    }

}
