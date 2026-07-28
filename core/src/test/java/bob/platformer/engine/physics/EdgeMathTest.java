package bob.platformer.engine.physics;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import util.geometry.Line2;

import java.util.Optional;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Parity suite: for the same inputs, the scalar {@link EdgeMath} functions must agree with the
 * object-oriented {@link Line2} they were transliterated from - same hit/miss verdict, same
 * intersection point. This is the main safety net for the data-model refactor: {@code Line2} keeps
 * doing the work everywhere else (editor, CSV I/O, debug draw, jump normals), so it stays available
 * as the oracle for the new scalar path used by the hot collision loop.
 */
class EdgeMathTest {

    @Test
    void determinantMatchesLine2ForANonParallelPair() {
        Line2 a = new Line2(new Vector2(0, 0), new Vector2(1, 0));
        Line2 b = new Line2(new Vector2(0, -1), new Vector2(0, 1));

        float expected = a.intersectionDeterminant(b);
        float actual = EdgeMath.determinant(0, 0, 1, 0, 0, -1, 0, 1);

        assertThat(actual).isCloseTo(expected, within(1e-6f));
    }

    @Test
    void intersectAgreesWithLine2OnASimpleCrossingHit() {
        Line2 edge = new Line2(new Vector2(-5, 0), new Vector2(5, 0));
        Line2 trajectory = new Line2(new Vector2(0, -1), new Vector2(0, 1));

        assertParity(edge, trajectory);
    }

    @Test
    void intersectAgreesWithLine2OnAClearMiss() {
        Line2 edge = new Line2(new Vector2(-5, 0), new Vector2(5, 0));
        Line2 trajectory = new Line2(new Vector2(100, -1), new Vector2(100, 1));

        assertParity(edge, trajectory);
    }

    @Test
    void intersectAgreesWithLine2OnAParallelPair() {
        Line2 edge = new Line2(new Vector2(-5, 0), new Vector2(5, 0));
        Line2 trajectory = new Line2(new Vector2(-5, 1), new Vector2(5, 1));

        assertParity(edge, trajectory);
    }

    @Test
    void intersectAgreesWithLine2OnAWrongOrientationHit() {
        // trajectory crosses the edge, but from the "wrong" side per the exact-zero determinant
        // check - still must agree on the raw hit/miss/point, orientation filtering happens above
        // this layer in the physics step, exactly as it does above Line2 in Particle today.
        Line2 edge = new Line2(new Vector2(5, 0), new Vector2(-5, 0));
        Line2 trajectory = new Line2(new Vector2(0, -1), new Vector2(0, 1));

        assertParity(edge, trajectory);
    }

    @Test
    void intersectAgreesWithLine2OnATouchingEndpoint() {
        Line2 edge = new Line2(new Vector2(-5, 0), new Vector2(5, 0));
        Line2 trajectory = new Line2(new Vector2(-5, 0), new Vector2(-5, -1));

        assertParity(edge, trajectory);
    }

    @Test
    void parallelizeAgreesWithLine2() {
        Line2 displacement = new Line2(new Vector2(0, 0), new Vector2(3, 4));
        Line2 edge = new Line2(new Vector2(0, 0), new Vector2(1, 1));

        Vector2 expected = displacement.parralelize(edge);

        Vector2 actual = new Vector2();
        EdgeMath.parallelize(
            displacement.vector1.x, displacement.vector1.y, displacement.vector2.x, displacement.vector2.y,
            edge.vector1.x, edge.vector1.y, edge.vector2.x, edge.vector2.y,
            actual);

        assertThat(actual.x).isCloseTo(expected.x, within(1e-4f));
        assertThat(actual.y).isCloseTo(expected.y, within(1e-4f));
    }

    @Test
    void seededRandomSweepAgreesWithLine2OnHitMissAndPoint() {
        Random random = new Random(42);

        for (int i = 0; i < 2000; i++) {
            Line2 edge = randomLine(random);
            Line2 trajectory = randomLine(random);

            assertParity(edge, trajectory);
        }
    }

    private void assertParity(Line2 edge, Line2 trajectory) {
        Optional<Vector2> expected = edge.intersection(trajectory);

        Vector2 actualPoint = new Vector2();
        boolean actualHit = EdgeMath.intersect(
            edge.vector1.x, edge.vector1.y, edge.vector2.x, edge.vector2.y,
            trajectory.vector1.x, trajectory.vector1.y, trajectory.vector2.x, trajectory.vector2.y,
            actualPoint);

        assertThat(actualHit).isEqualTo(expected.isPresent());
        expected.ifPresent(expectedPoint -> {
            assertThat(actualPoint.x).isCloseTo(expectedPoint.x, within(1e-4f));
            assertThat(actualPoint.y).isCloseTo(expectedPoint.y, within(1e-4f));
        });
    }

    private Line2 randomLine(Random random) {
        return new Line2(
            new Vector2(randomCoord(random), randomCoord(random)),
            new Vector2(randomCoord(random), randomCoord(random)));
    }

    private float randomCoord(Random random) {
        return (random.nextFloat() * 20f) - 10f;
    }

}
