package util.geometry;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class CubicSegmentTest {

    /**
     * The control-point offset that makes a cubic Bézier approximate a quarter circle:
     * {@code 4/3 · (√2 - 1)}.
     */
    private static final float QUARTER_CIRCLE_K = 0.5522847498307936f;

    /**
     * That approximation is not exact, and its curvature error is the largest of its errors: about
     * 2.1% low at the endpoints and 0.6% low at the midpoint, independent of the radius. 3% is the
     * tolerance that covers the whole span.
     */
    private static final float QUARTER_CIRCLE_CURVATURE_TOLERANCE = 0.03f;

    private static CubicSegment segment() {
        return new CubicSegment(new Vector2(1, 2), new Vector2(3, 7), new Vector2(8, 5),
            new Vector2(11, 1));
    }

    /** A quarter circle of radius {@code r}, centred on the origin, running from (r,0) to (0,r). */
    private static CubicSegment quarterCircle(float r) {
        return new CubicSegment(
            new Vector2(r, 0),
            new Vector2(r, r * QUARTER_CIRCLE_K),
            new Vector2(r * QUARTER_CIRCLE_K, r),
            new Vector2(0, r));
    }

    @Test
    void atZeroIsExactlyP0AndAtOneIsExactlyP3() {
        // Exact, not close-to: the Bernstein basis is chosen over the monomial form precisely so
        // that a joint between two segments has no seam. Awkward values, to catch a monomial
        // implementation that would only land near the endpoints.
        CubicSegment segment = new CubicSegment(
            new Vector2(0.1f, -7.3333f), new Vector2(123.456f, 0.0007f),
            new Vector2(-99.9f, 12.125f), new Vector2(3.7f, -0.30000001f));

        assertThat(segment.at(0).x).isEqualTo(0.1f);
        assertThat(segment.at(0).y).isEqualTo(-7.3333f);
        assertThat(segment.at(1).x).isEqualTo(3.7f);
        assertThat(segment.at(1).y).isEqualTo(-0.30000001f);
    }

    @Test
    void atEndpointsIsExactForArbitraryControlPoints() {
        Random random = new Random(20260730L);

        for (int i = 0; i < 500; i++) {
            CubicSegment segment = randomSegment(random);

            assertThat(segment.at(0).x).isEqualTo(segment.getP0().x);
            assertThat(segment.at(0).y).isEqualTo(segment.getP0().y);
            assertThat(segment.at(1).x).isEqualTo(segment.getP3().x);
            assertThat(segment.at(1).y).isEqualTo(segment.getP3().y);
        }
    }

    @Test
    void atMatchesDeCasteljauSubdivision() {
        CubicSegment segment = segment();

        for (float t = 0f; t <= 1f; t += 0.05f) {
            Vector2 expected = deCasteljau(segment, t);
            Vector2 actual = segment.at(t);

            assertThat(actual.x).isCloseTo(expected.x, within(1e-5f));
            assertThat(actual.y).isCloseTo(expected.y, within(1e-5f));
        }
    }

    @Test
    void derivativeAtTheEndpointsIsThreeTimesTheEndTangentLegs() {
        CubicSegment segment = segment();

        Vector2 start = segment.derivativeAt(0);
        assertThat(start.x).isCloseTo(3 * (3 - 1), within(1e-5f));
        assertThat(start.y).isCloseTo(3 * (7 - 2), within(1e-5f));

        Vector2 end = segment.derivativeAt(1);
        assertThat(end.x).isCloseTo(3 * (11 - 8), within(1e-5f));
        assertThat(end.y).isCloseTo(3 * (1 - 5), within(1e-5f));
    }

    @Test
    void derivativeMatchesACentralFiniteDifferenceOfAt() {
        CubicSegment segment = segment();
        float h = 1e-3f;

        for (float t = 0.1f; t <= 0.9f; t += 0.1f) {
            Vector2 ahead = segment.at(t + h);
            Vector2 behind = segment.at(t - h);
            Vector2 derivative = segment.derivativeAt(t);

            assertThat(derivative.x).isCloseTo((ahead.x - behind.x) / (2 * h), within(1e-2f));
            assertThat(derivative.y).isCloseTo((ahead.y - behind.y) / (2 * h), within(1e-2f));
        }
    }

    @Test
    void secondDerivativeAtTheEndpointsMatchesTheClosedForm() {
        CubicSegment segment = segment();

        Vector2 start = segment.secondDerivativeAt(0);
        assertThat(start.x).isCloseTo(6 * (8 - 2 * 3 + 1), within(1e-5f));
        assertThat(start.y).isCloseTo(6 * (5 - 2 * 7 + 2), within(1e-5f));

        Vector2 end = segment.secondDerivativeAt(1);
        assertThat(end.x).isCloseTo(6 * (11 - 2 * 8 + 3), within(1e-5f));
        assertThat(end.y).isCloseTo(6 * (1 - 2 * 5 + 7), within(1e-5f));
    }

    @Test
    void secondDerivativeMatchesACentralFiniteDifferenceOfTheDerivative() {
        CubicSegment segment = segment();
        float h = 1e-3f;

        for (float t = 0.1f; t <= 0.9f; t += 0.1f) {
            Vector2 ahead = segment.derivativeAt(t + h);
            Vector2 behind = segment.derivativeAt(t - h);
            Vector2 second = segment.secondDerivativeAt(t);

            assertThat(second.x).isCloseTo((ahead.x - behind.x) / (2 * h), within(1e-2f));
            assertThat(second.y).isCloseTo((ahead.y - behind.y) / (2 * h), within(1e-2f));
        }
    }

    @Test
    void normalOfADegenerateCubicMatchesTheEquivalentLine2Normal() {
        // The compatibility assertion the whole item hangs on: collapsing a cubic onto a straight
        // line (p1 = p0, p2 = p3) must reproduce Line2's outward normal exactly, or edges and
        // curves disagree about which side of a solid is the outside.
        Vector2 start = new Vector2(1, 2);
        Vector2 end = new Vector2(4, 6);
        CubicSegment degenerate = new CubicSegment(start.cpy(), start.cpy(), end.cpy(), end.cpy());
        Vector2 expected = new Line2(start, end).getNormal();

        for (float t = 0.05f; t <= 0.95f; t += 0.05f) {
            Vector2 normal = degenerate.normalAt(t);

            assertThat(normal.x).isCloseTo(expected.x, within(1e-6f));
            assertThat(normal.y).isCloseTo(expected.y, within(1e-6f));
            assertThat(normal.len()).isCloseTo(1f, within(1e-6f));
        }
    }

    @Test
    void normalIsUnitLengthAndPerpendicularToTheTangent() {
        CubicSegment segment = segment();

        for (float t = 0f; t <= 1f; t += 0.05f) {
            Vector2 normal = segment.normalAt(t);
            Vector2 tangent = segment.derivativeAt(t);

            assertThat(normal.len()).isCloseTo(1f, within(1e-5f));
            assertThat(normal.dot(tangent) / tangent.len()).isCloseTo(0f, within(1e-5f));
        }
    }

    @Test
    void normalAtACuspIsTheZeroVectorSentinelRatherThanNaN() {
        // p1 == p0 makes B'(0) = 3(p1 - p0) = 0: no tangent, so no normal. The documented answer is
        // the zero vector - a NaN here would reach a particle's velocity and permanently disable
        // its collisions with no error.
        CubicSegment cusped = new CubicSegment(new Vector2(1, 1), new Vector2(1, 1),
            new Vector2(4, 5), new Vector2(7, 2));

        Vector2 normal = cusped.normalAt(0);

        assertThat(normal.isZero()).isTrue();
        assertThat(normal.x).isNotNaN();
        assertThat(normal.y).isNotNaN();
    }

    @Test
    void curvatureIsZeroForAStraightCubic() {
        CubicSegment degenerate = new CubicSegment(new Vector2(1, 2), new Vector2(1, 2),
            new Vector2(4, 6), new Vector2(4, 6));
        // A cubic whose control points are merely collinear, rather than doubled up, is straight too.
        CubicSegment collinear = new CubicSegment(new Vector2(0, 0), new Vector2(1, 1),
            new Vector2(2, 2), new Vector2(3, 3));

        for (float t = 0f; t <= 1f; t += 0.05f) {
            assertThat(degenerate.curvatureAt(t)).isCloseTo(0f, within(1e-5f));
            assertThat(collinear.curvatureAt(t)).isCloseTo(0f, within(1e-5f));
        }
    }

    @Test
    void curvatureOfACircularArcApproximationIsTheReciprocalRadius() {
        for (float radius : new float[]{0.5f, 1f, 3f, 12f}) {
            CubicSegment arc = quarterCircle(radius);
            float expected = 1f / radius;

            for (float t = 0f; t <= 1f; t += 0.1f) {
                assertThat(arc.curvatureAt(t))
                    .isCloseTo(expected, within(QUARTER_CIRCLE_CURVATURE_TOLERANCE * expected));
            }
        }
    }

    @Test
    void curvatureAtACuspIsZeroRatherThanNaN() {
        CubicSegment cusped = new CubicSegment(new Vector2(1, 1), new Vector2(1, 1),
            new Vector2(4, 5), new Vector2(7, 2));

        assertThat(cusped.curvatureAt(0)).isEqualTo(0f);
        assertThat(cusped.signedCurvatureAt(0)).isEqualTo(0f);
    }

    @Test
    void signedCurvatureIsNegativeForAClockwiseTurnAndPositiveForACounterClockwiseOne() {
        // The quarter circle above runs counter-clockwise around the origin, so it turns left.
        CubicSegment counterClockwise = quarterCircle(2f);
        // Mirroring in x reverses the turn without changing its magnitude.
        CubicSegment clockwise = new CubicSegment(
            mirroredInX(counterClockwise.getP0()), mirroredInX(counterClockwise.getP1()),
            mirroredInX(counterClockwise.getP2()), mirroredInX(counterClockwise.getP3()));

        for (float t = 0f; t <= 1f; t += 0.1f) {
            assertThat(counterClockwise.signedCurvatureAt(t)).isPositive();
            assertThat(clockwise.signedCurvatureAt(t)).isNegative();
            assertThat(clockwise.signedCurvatureAt(t))
                .isCloseTo(-counterClockwise.signedCurvatureAt(t), within(1e-5f));
            assertThat(clockwise.curvatureAt(t))
                .isCloseTo(counterClockwise.curvatureAt(t), within(1e-5f));
        }
    }

    @Test
    void monomialCoefficientsReproduceTheCurve() {
        CubicSegment segment = segment();
        Vector2 a = segment.monomialA();
        Vector2 b = segment.monomialB();
        Vector2 c = segment.monomialC();
        Vector2 d = segment.monomialD();

        for (float t = 0f; t <= 1f; t += 0.05f) {
            Vector2 expected = segment.at(t);

            assertThat(a.x * t * t * t + b.x * t * t + c.x * t + d.x)
                .isCloseTo(expected.x, within(1e-4f));
            assertThat(a.y * t * t * t + b.y * t * t + c.y * t + d.y)
                .isCloseTo(expected.y, within(1e-4f));
        }
    }

    @Test
    void monomialCoefficientsFollowTheControlPointsRatherThanACache() {
        // Nothing is derived eagerly, so a control point can be moved in place - the shapeDirty
        // class of staleness bug does not exist here.
        CubicSegment segment = segment();
        segment.getP1().set(-4, -4);

        assertThat(segment.monomialC().x).isCloseTo(-3 * 1 + 3 * -4, within(1e-5f));
        assertThat(segment.monomialC().y).isCloseTo(-3 * 2 + 3 * -4, within(1e-5f));
        assertThat(segment.at(0.5f).x).isCloseTo(deCasteljau(segment, 0.5f).x, within(1e-5f));
    }

    @Test
    void monomialDIsACopyOfP0RatherThanP0Itself() {
        CubicSegment segment = segment();

        segment.monomialD().set(99, 99);

        assertThat(segment.getP0().x).isCloseTo(1f, within(1e-5f));
        assertThat(segment.getP0().y).isCloseTo(2f, within(1e-5f));
    }

    @Test
    void noMethodReturnsNaNForFiniteControlPoints() {
        Random random = new Random(19700101L);
        Vector2 repeated = new Vector2(2.5f, -1.25f);

        for (int i = 0; i < 2000; i++) {
            CubicSegment segment = switch (i % 4) {
                // Random, then the three degenerate shapes a validator is meant to reject but
                // which must still not poison the tables if one slips through.
                case 1 -> new CubicSegment(repeated.cpy(), repeated.cpy(), repeated.cpy(),
                    repeated.cpy());
                case 2 -> new CubicSegment(repeated.cpy(), repeated.cpy(),
                    randomPoint(random), randomPoint(random));
                case 3 -> new CubicSegment(new Vector2(0, 0), new Vector2(1, 1),
                    new Vector2(-1, -1), new Vector2(2, 2));
                default -> randomSegment(random);
            };

            for (float t = 0f; t <= 1.0001f; t += 0.05f) {
                assertAllFinite(segment, t);
            }
        }
    }

    private static void assertAllFinite(CubicSegment segment, float t) {
        assertFinite(segment.at(t));
        assertFinite(segment.derivativeAt(t));
        assertFinite(segment.secondDerivativeAt(t));
        assertFinite(segment.normalAt(t));
        assertFinite(segment.monomialA());
        assertFinite(segment.monomialB());
        assertFinite(segment.monomialC());
        assertFinite(segment.monomialD());
        assertThat(Float.isFinite(segment.curvatureAt(t))).isTrue();
        assertThat(Float.isFinite(segment.signedCurvatureAt(t))).isTrue();
    }

    private static void assertFinite(Vector2 vector) {
        assertThat(Float.isFinite(vector.x)).isTrue();
        assertThat(Float.isFinite(vector.y)).isTrue();
    }

    private static Vector2 mirroredInX(Vector2 point) {
        return new Vector2(-point.x, point.y);
    }

    private static CubicSegment randomSegment(Random random) {
        return new CubicSegment(randomPoint(random), randomPoint(random), randomPoint(random),
            randomPoint(random));
    }

    private static Vector2 randomPoint(Random random) {
        return new Vector2(random.nextFloat() * 20 - 10, random.nextFloat() * 20 - 10);
    }

    /** The recursive-lerp definition of a Bézier, as an independent oracle for {@code at}. */
    private static Vector2 deCasteljau(CubicSegment segment, float t) {
        Vector2 a = segment.getP0().cpy().lerp(segment.getP1(), t);
        Vector2 b = segment.getP1().cpy().lerp(segment.getP2(), t);
        Vector2 c = segment.getP2().cpy().lerp(segment.getP3(), t);

        Vector2 ab = a.cpy().lerp(b, t);
        Vector2 bc = b.cpy().lerp(c, t);

        return ab.lerp(bc, t);
    }

}
