package util.geometry;

import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class CubicSolverTest {

    private final float[] roots = new float[CubicSolver.MAX_ROOTS];

    @Test
    void findsThreeDistinctRealRoots() {
        // (t - 1)(t - 2)(t - 3), the negative-discriminant / trigonometric branch.
        int count = CubicSolver.realRoots(1, -6, 11, -6, roots);

        assertThat(count).isEqualTo(3);
        assertThat(roots[0]).isCloseTo(1f, within(1e-5f));
        assertThat(roots[1]).isCloseTo(2f, within(1e-5f));
        assertThat(roots[2]).isCloseTo(3f, within(1e-5f));
    }

    @Test
    void findsTheSingleRealRootWhenTheOtherTwoAreComplex() {
        // (t - 1)(t² + 1), the positive-discriminant / Cardano branch.
        int count = CubicSolver.realRoots(1, -1, 1, -1, roots);

        assertThat(count).isEqualTo(1);
        assertThat(roots[0]).isCloseTo(1f, within(1e-5f));
    }

    @Test
    void collapsesADoubleRootToASingleValue() {
        // (t - 1)²(t + 2): the double root at 1 is reported once, alongside the simple root at -2.
        int count = CubicSolver.realRoots(1, 0, -3, 2, roots);

        assertThat(count).isEqualTo(2);
        assertThat(roots[0]).isCloseTo(-2f, within(1e-5f));
        assertThat(roots[1]).isCloseTo(1f, within(1e-5f));
    }

    @Test
    void collapsesATripleRootToASingleValue() {
        // (t - 2)³.
        int count = CubicSolver.realRoots(1, -6, 12, -8, roots);

        assertThat(count).isEqualTo(1);
        assertThat(roots[0]).isCloseTo(2f, within(1e-5f));
    }

    @Test
    void solvesTheQuadraticWhenTheCubicCoefficientIsZero() {
        // t² - 3t + 2.
        int count = CubicSolver.realRoots(0, 1, -3, 2, roots);

        assertThat(count).isEqualTo(2);
        assertThat(roots[0]).isCloseTo(1f, within(1e-5f));
        assertThat(roots[1]).isCloseTo(2f, within(1e-5f));
    }

    @Test
    void collapsesTheQuadraticsDoubleRoot() {
        // (t - 1)².
        int count = CubicSolver.realRoots(0, 1, -2, 1, roots);

        assertThat(count).isEqualTo(1);
        assertThat(roots[0]).isCloseTo(1f, within(1e-5f));
    }

    @Test
    void findsNoRootsForAQuadraticWithANegativeDiscriminant() {
        // t² + 1.
        assertThat(CubicSolver.realRoots(0, 1, 0, 1, roots)).isZero();
    }

    @Test
    void solvesTheLinearEquationWhenBothLeadingCoefficientsAreZero() {
        // 2t - 4.
        int count = CubicSolver.realRoots(0, 0, 2, -4, roots);

        assertThat(count).isEqualTo(1);
        assertThat(roots[0]).isCloseTo(2f, within(1e-5f));
    }

    @Test
    void findsNoRootsForANonZeroConstant() {
        assertThat(CubicSolver.realRoots(0, 0, 0, 5, roots)).isZero();
    }

    @Test
    void findsNoRootsForTheAllZeroPolynomial() {
        // Every real t satisfies 0 = 0; reporting an infinite root set is not useful to a sweep, so
        // the documented answer is "no roots".
        assertThat(CubicSolver.realRoots(0, 0, 0, 0, roots)).isZero();
    }

    @Test
    void theDegeneracyThresholdIsRelativeToTheCoefficientScale() {
        // Same polynomial as solvesTheQuadraticWhenTheCubicCoefficientIsZero, scaled up by 1e6 and
        // carrying a cubic term a billionth the size of the rest. An absolute epsilon of 1e-6 would
        // call this a genuine cubic and return a third, spurious root out at t ≈ -1e9; a relative
        // one recognizes it as the quadratic it is.
        int count = CubicSolver.realRoots(1e-3f, 1e6f, -3e6f, 2e6f, roots);

        assertThat(count).isEqualTo(2);
        assertThat(roots[0]).isCloseTo(1f, within(1e-3f));
        assertThat(roots[1]).isCloseTo(2f, within(1e-3f));
    }

    @Test
    void switchesFromTheCubicToTheQuadraticLadderAtOneMillionthOfTheCoefficientScale() {
        // b, c, d fix the coefficient scale at 3, so the threshold sits at a = 3e-6. Below it the
        // cubic term is discarded and t² - 3t + 2 is solved exactly; above it the cubic term is
        // kept, and the third root it drags in is five orders of magnitude outside the unit interval
        // - which is what makes discarding it below the threshold cost nothing.
        int belowThreshold = CubicSolver.realRoots(2.9e-6f, 1f, -3f, 2f, roots);

        assertThat(belowThreshold).isEqualTo(2);
        assertThat(roots[0]).isCloseTo(1f, within(1e-4f));
        assertThat(roots[1]).isCloseTo(2f, within(1e-4f));

        int comfortablyCubic = CubicSolver.realRoots(1e-5f, 1f, -3f, 2f, roots);

        assertThat(comfortablyCubic).isEqualTo(3);
        assertThat(roots[0]).isCloseTo(-1e5f, within(1e2f));
        assertThat(roots[1]).isCloseTo(1f, within(1e-3f));
        assertThat(roots[2]).isCloseTo(2f, within(1e-3f));
    }

    @Test
    void aLeadingCoefficientJustAboveTheLadderThresholdKeepsTheRootsThatMatterSeparate() {
        // The regression guard for COEFFICIENT_EPSILON. This is the octave immediately above the
        // threshold, where the depression divides by a leading coefficient that is nearly zero and
        // is therefore the worst-conditioned input the cubic path can be handed: p and q blow up and
        // their difference is pure cancellation, so the discriminant risks landing inside
        // NEGATIVE_DISCRIMINANT_EPSILON *relative to a scale set by the enormous third root*, which
        // reads two well-separated unit-scale roots as coincident and collapses them to their
        // midpoint.
        //
        // At the previous threshold of 1e-7 that is exactly what happened: the case below returned
        // two roots, with 1 and 2 merged into 1.5. Widening the threshold hands that whole octave to
        // the quadratic path instead, and the octave above the new one is conditioned well enough to
        // resolve all three.
        int count = CubicSolver.realRoots(3.1e-6f, 1f, -3f, 2f, roots);

        assertThat(count).isEqualTo(3);
        assertThat(roots[0]).isLessThan(-3e5f);
        assertThat(roots[1]).isCloseTo(1f, within(1e-4f));
        assertThat(roots[2]).isCloseTo(2f, within(1e-4f));

        // And the value that used to merge is now solved exactly, as a quadratic.
        int previouslyMerged = CubicSolver.realRoots(3.1e-7f, 1f, -3f, 2f, roots);

        assertThat(previouslyMerged).isEqualTo(2);
        assertThat(roots[0]).isEqualTo(1f);
        assertThat(roots[1]).isEqualTo(2f);
    }

    @Test
    void treatsACubicAsHavingADoubleRootUpToOneThousandthOfTheDiscriminantScale() {
        // Both of these are t³ - 3t + 2 - the double root at t = 1 from
        // collapsesADoubleRootToASingleValue - nudged just off degeneracy, so the pair that sat on
        // the t axis has lifted just clear of it and is, strictly, complex.
        int insideTheBand = CubicSolver.realRoots(1, 0, -3, constantTermForDiscriminantRatio(0.9e-3), roots);

        // Inside: the pair is assumed to be a rounding artefact and comes back as a double root.
        assertThat(insideTheBand).isEqualTo(2);
        assertThat(roots[0]).isCloseTo(-2f, within(1e-3f));
        assertThat(roots[1]).isCloseTo(1f, within(1e-3f));

        int outsideTheBand = CubicSolver.realRoots(1, 0, -3, constantTermForDiscriminantRatio(1.1e-3), roots);

        // Outside: taken at face value, so only the genuinely real root survives.
        assertThat(outsideTheBand).isEqualTo(1);
        assertThat(roots[0]).isCloseTo(-2f, within(1e-3f));
    }

    @Test
    void theDiscriminantBandIsAsymmetricAboutZero() {
        // The same discriminant magnitude, 5e-4 of scale, on either side of zero - and deliberately
        // not the same answer. Above zero the near-coincident pair has already been destroyed, so
        // it is reconstructed as a double root; below zero it is intact and both halves are
        // reported, which is strictly more information and more accurate than collapsing them.
        // Widening the negative side to match the positive one would throw that away.
        int above = CubicSolver.realRoots(1, 0, -3, constantTermForDiscriminantRatio(5e-4), roots);

        assertThat(above).isEqualTo(2);
        assertThat(roots[1]).isCloseTo(1f, within(1e-3f));

        int below = CubicSolver.realRoots(1, 0, -3, constantTermForDiscriminantRatio(-5e-4), roots);

        assertThat(below).isEqualTo(3);
        assertThat(roots[0]).isCloseTo(-2f, within(1e-3f));
        // The surviving pair straddles the double root it nearly is, a couple of hundredths apart.
        assertThat(roots[1]).isCloseTo(1f, within(0.02f));
        assertThat(roots[2]).isCloseTo(1f, within(0.02f));
        assertThat(roots[2] - roots[1]).isBetween(1e-4f, 0.05f);
    }

    @Test
    void treatsAQuadraticAsHavingADoubleRootUpToOneMillionthOfTheDiscriminantScale() {
        // (t + 1)², lifted off and pushed through the t axis by a hair. The quadratic band is three
        // orders of magnitude tighter than the cubic one because c² - 4bd is computed straight from
        // the inputs - there is no depression in front of it to amplify their error.
        int justAbove = CubicSolver.realRoots(0, 1, 2, quadraticConstantTermForDiscriminantRatio(5e-7), roots);
        int justBelow = CubicSolver.realRoots(0, 1, 2, quadraticConstantTermForDiscriminantRatio(-5e-7), roots);

        // Inside the band from either direction: one grazing contact, not two roots and not none.
        assertThat(justAbove).isEqualTo(1);
        assertThat(roots[0]).isCloseTo(-1f, within(1e-3f));
        assertThat(justBelow).isEqualTo(1);
        assertThat(roots[0]).isCloseTo(-1f, within(1e-3f));

        int clearlyAbove = CubicSolver.realRoots(0, 1, 2, quadraticConstantTermForDiscriminantRatio(5e-6), roots);

        assertThat(clearlyAbove).isEqualTo(2);
        assertThat(roots[0]).isCloseTo(-1.00224f, within(1e-4f));
        assertThat(roots[1]).isCloseTo(-0.99776f, within(1e-4f));

        int clearlyBelow = CubicSolver.realRoots(0, 1, 2, quadraticConstantTermForDiscriminantRatio(-5e-6), roots);

        assertThat(clearlyBelow).isZero();
    }

    /**
     * The constant term that puts {@code t³ - 3t + d}'s discriminant at {@code ratio} of its own
     * scale. With {@code a = 1, b = 0} the depression is a no-op, so {@code p = c} and {@code q = d}
     * outright: {@code c = -3} makes {@code (p/3)³ = -1}, leaving {@code Δ = (d/2)² - 1}. Above zero
     * the scale is {@code 1 + ratio} rather than 1, so the ratio actually landed on is a tenth of a
     * percent under the one asked for — immaterial against the 10% margins the callers use.
     */
    private static float constantTermForDiscriminantRatio(double ratio) {
        return (float) (2 * Math.sqrt(1 + ratio));
    }

    /**
     * The same for {@code t² + 2t + d}, whose discriminant {@code 4 - 4d} has scale 4: {@code d} of
     * {@code 1 - ratio} puts {@code c² - 4bd} at exactly {@code ratio} of it.
     */
    private static float quadraticConstantTermForDiscriminantRatio(double ratio) {
        return (float) (1 - ratio);
    }

    @Test
    void solvesAtTheEngineSWorldScale() {
        // The viewport is ExtendViewport(12, 8), so roots and coefficients both live around unity.
        // (t - 0.25)(t - 0.5)(t - 0.75) = t³ - 1.5t² + 0.6875t - 0.09375.
        int count = CubicSolver.realRoots(1f, -1.5f, 0.6875f, -0.09375f, roots);

        assertThat(count).isEqualTo(3);
        assertThat(roots[0]).isCloseTo(0.25f, within(1e-5f));
        assertThat(roots[1]).isCloseTo(0.5f, within(1e-5f));
        assertThat(roots[2]).isCloseTo(0.75f, within(1e-5f));
    }

    @Test
    void rootsComeBackInAscendingOrder() {
        Random random = new Random(20260730L);

        for (int i = 0; i < 5000; i++) {
            int count = CubicSolver.realRoots(coefficient(random), coefficient(random),
                coefficient(random), coefficient(random), roots);

            for (int root = 1; root < count; root++) {
                assertThat(roots[root]).isGreaterThanOrEqualTo(roots[root - 1]);
            }
        }
    }

    @Test
    void neverReturnsANaNOrInfiniteRootForFiniteCoefficients() {
        Random random = new Random(4242L);

        for (int i = 0; i < 5000; i++) {
            // Zeroing coefficients at random walks every rung of the degenerate ladder, and the
            // occasional 1e-9 scale factor pushes the solve towards the ill-conditioned end.
            float scale = i % 7 == 0 ? 1e-9f : 1f;
            float a = i % 3 == 0 ? 0f : coefficient(random) * scale;
            float b = i % 5 == 0 ? 0f : coefficient(random) * scale;
            float c = i % 11 == 0 ? 0f : coefficient(random) * scale;
            float d = coefficient(random) * scale;

            int count = CubicSolver.realRoots(a, b, c, d, roots);

            for (int root = 0; root < count; root++) {
                assertThat(Float.isFinite(roots[root])).isTrue();
            }
        }
    }

    @Test
    void rejectsAnOutputArrayTooShortToHoldEveryRoot() {
        assertThatThrownBy(() -> CubicSolver.realRoots(1, -6, 11, -6, new float[2]))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("3");
    }

    @Test
    void leavesTheOutputArrayUntouchedPastTheReturnedCount() {
        roots[0] = -1f;
        roots[1] = -1f;
        roots[2] = -1f;

        int count = CubicSolver.realRoots(1, -6, 12, -8, roots);

        assertThat(count).isEqualTo(1);
        assertThat(roots[1]).isEqualTo(-1f);
        assertThat(roots[2]).isEqualTo(-1f);
    }

    @Test
    void aLineThroughAPointOnTheCurveRecoversThatPointsParameter() {
        // The way the sweep will actually use this: write the segment in monomial form, take a
        // trajectory's implicit line N·(X - S) = 0, and the substitution gives a scalar cubic in t.
        // A line built to pass through B(t₀) must therefore have t₀ among its roots.
        Random random = new Random(20260730L);
        int tested = 0;

        for (int i = 0; i < 5000; i++) {
            CubicSegment segment = randomSegment(random);
            float parameter = random.nextFloat();
            Vector2 point = segment.at(parameter);

            float angle = random.nextFloat() * MathUtils.PI2;
            Vector2 direction = new Vector2(MathUtils.cos(angle), MathUtils.sin(angle));

            // Near-tangency is excluded, not because the solver mishandles it, but because a
            // near-double root is only recoverable to about √ε - far looser than the 1e-4 asserted
            // here. That case is pinned separately by aNearTangentLineStillRecoversTheParameter.
            Vector2 tangent = segment.derivativeAt(parameter);
            if (tangent.isZero() || Math.abs(direction.crs(tangent) / tangent.len()) < 0.05f) {
                continue;
            }

            int count = solveAgainstLine(segment, point, direction);

            assertThat(count).isGreaterThan(0);
            assertThat(closestRootTo(parameter, count)).isCloseTo(parameter, within(1e-4f));
            tested++;
        }

        assertThat(tested).isGreaterThan(4000);
    }

    @Test
    void aNearTangentLineStillRecoversTheParameter() {
        // The ill-conditioned case, and the one that matters most in a platformer: a particle
        // sliding along a surface is near-tangent every frame. The root is a near-double root, and
        // rounding the coefficients to float is enough to push the discriminant just above zero and
        // annihilate the pair entirely - which is what CubicSolver's asymmetric discriminant
        // tolerance exists to prevent. Losing this root means falling through the ground.
        //
        // The recoverable precision is roughly √ε rather than ε. Over this population the worst
        // case is 5.1e-4, so 1e-3 is a real bound rather than a shrug: tightening the solver's
        // positive tolerance by a factor of ten drops one of these roots completely and the miss is
        // 0.22, not 1e-3.
        Random random = new Random(1234L);

        for (int i = 0; i < 500; i++) {
            CubicSegment segment = randomSegment(random);
            float parameter = 0.1f + random.nextFloat() * 0.8f;
            Vector2 point = segment.at(parameter);

            Vector2 tangent = segment.derivativeAt(parameter);
            if (tangent.isZero()) {
                continue;
            }
            // A hair off the tangent, in either direction.
            Vector2 direction = tangent.cpy().nor()
                .rotateRad((random.nextFloat() - 0.5f) * 0.02f);

            int count = solveAgainstLine(segment, point, direction);

            assertThat(count).isGreaterThan(0);
            assertThat(closestRootTo(parameter, count)).isCloseTo(parameter, within(1e-3f));
        }
    }

    /**
     * Substitutes the segment's monomial form into the implicit line {@code N·(X - point) = 0},
     * where {@code N = perp(direction)}, and solves the resulting scalar cubic.
     */
    private int solveAgainstLine(CubicSegment segment, Vector2 point, Vector2 direction) {
        Vector2 a = segment.monomialA();
        Vector2 b = segment.monomialB();
        Vector2 c = segment.monomialC();
        Vector2 d = segment.monomialD();
        Vector2 normal = new Vector2(-direction.y, direction.x);

        return CubicSolver.realRoots(
            normal.dot(a),
            normal.dot(b),
            normal.dot(c),
            normal.x * (d.x - point.x) + normal.y * (d.y - point.y),
            roots);
    }

    private float closestRootTo(float parameter, int count) {
        float closest = roots[0];
        for (int root = 1; root < count; root++) {
            if (Math.abs(roots[root] - parameter) < Math.abs(closest - parameter)) {
                closest = roots[root];
            }
        }
        return closest;
    }

    private static CubicSegment randomSegment(Random random) {
        return new CubicSegment(randomPoint(random), randomPoint(random), randomPoint(random),
            randomPoint(random));
    }

    private static Vector2 randomPoint(Random random) {
        return new Vector2(random.nextFloat() * 20 - 10, random.nextFloat() * 20 - 10);
    }

    private static float coefficient(Random random) {
        return random.nextFloat() * 20 - 10;
    }

}
