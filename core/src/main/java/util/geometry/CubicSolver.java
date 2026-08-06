package util.geometry;

import java.util.Arrays;

/**
 * Closed-form real roots of {@code a·t³ + b·t² + c·t + d = 0} (Cardano), with the full
 * degenerate-leading-coefficient ladder: cubic → quadratic → linear → constant.
 *
 * <p>This is the piece that makes line-versus-cubic-Bézier a fixed instruction count per primitive
 * instead of a subdivision or Newton loop. Substituting a {@link CubicSegment}'s monomial form into
 * a trajectory's implicit line equation produces exactly this scalar cubic.
 *
 * <p><strong>Results are written into a caller-supplied {@code float[]} and the count is returned</strong>
 * — no {@code List<Float>}, no boxing. This code is on the path to being ported into an
 * allocation-free scalar sibling of {@code EdgeMath} for the hot sweep, and boxing a root here sets
 * the wrong precedent.
 *
 * <h2>Numerics</h2>
 *
 * <p>The solve runs in {@code double} internally and returns {@code float}. Inputs and consumers are
 * {@code float}, but the discriminant involves cubing, and the ill-conditioned case — two roots
 * nearly coinciding, i.e. a trajectory nearly tangent to the curve — is not a rare edge case in a
 * platformer: it is the dominant case whenever a particle slides along a surface.
 *
 * <p>Every zero test is <strong>relative</strong>: coefficients against
 * {@code ε = 1e-6 · max(|a|,|b|,|c|,|d|)}, discriminants against the magnitude of the terms they are
 * the difference of. An absolute epsilon silently misclassifies at world scales other than the one
 * it was tuned at, and this engine's world units are small (the viewport is
 * {@code ExtendViewport(12, 8)}). The discriminant thresholds are also
 * <strong>asymmetric</strong>, for reasons worth reading before touching them — see
 * {@link #POSITIVE_DISCRIMINANT_EPSILON}.
 *
 * <p><strong>No root is ever NaN or infinite for finite coefficients</strong>: non-finite candidates
 * are dropped rather than emitted, because a NaN reaching the sweep is silently discarded
 * ({@code fraction < bestFraction} is false for NaN) and a NaN reaching a particle's state disables
 * its collisions permanently, with no error.
 */
public final class CubicSolver {

    /** Upper bound on the number of real roots, and the minimum length of the output array. */
    public static final int MAX_ROOTS = 3;

    /**
     * Zero threshold for the coefficients themselves, relative to the largest of them.
     *
     * <p>A decade looser than {@code float}'s own relative precision, and that margin is the point.
     * At the tight value the ladder handed a leading coefficient barely above the threshold to the
     * cubic path, where the depression divides by it: {@code p} and {@code q} blow up, their
     * difference is pure cancellation, and the discriminant lands inside
     * {@link #NEGATIVE_DISCRIMINANT_EPSILON} <em>relative to a scale set by the enormous third
     * root</em> — so two perfectly well-separated unit-scale roots read as coincident and collapse
     * to their midpoint. Widening the threshold hands that whole ill-conditioned octave to the
     * quadratic path instead, which solves it exactly.
     *
     * <p>Nothing is lost by discarding a cubic term this small. The root it contributes is the one
     * that runs off towards {@code -b/a}, which at this threshold is past {@code 1e5} — five orders
     * outside the {@code [0,1]} a segment parameter is clamped to, and further still from the
     * trajectory fraction. The two roots a sweep can actually see are the ones the quadratic keeps.
     */
    private static final double COEFFICIENT_EPSILON = 1e-6;

    /**
     * Zero threshold for the quadratic's {@code c² - 4bd}, relative to the larger of those two
     * terms. Sized by the {@code float} inputs: each term carries a relative error of a few times
     * {@code 1e-7}, so a discriminant smaller than that is indistinguishable from zero however
     * carefully the subtraction is done.
     */
    private static final double QUADRATIC_DISCRIMINANT_EPSILON = 1e-6;

    /**
     * How far <em>above</em> zero the depressed cubic's {@code (q/2)² + (p/3)³} may sit and still be
     * treated as a double root, relative to the larger of its two terms.
     *
     * <p>Far looser than {@link #QUADRATIC_DISCRIMINANT_EPSILON}, and deliberately so. {@code p} and
     * {@code q} are not inputs: they come out of a depression that is itself a cancelling
     * subtraction ({@code p = c/a - (b/a)²/3}), and near a double root that cancellation routinely
     * amplifies the inputs' {@code 1e-7} relative error by two or three orders of magnitude before
     * it ever reaches the discriminant.
     *
     * <p>What makes the difference worth having is that the error is <strong>destructive</strong> on
     * this side of zero: a positive discriminant means one real root and a complex pair, so a pair
     * of real roots that rounding nudged above zero does not merely lose precision, it
     * <strong>disappears</strong>. A cubic assembled from {@code float} coefficients cannot
     * distinguish a trajectory that grazes a curve tangentially from one that misses it by a hair;
     * both land inside this band. Resolving that ambiguity as a tangency is the safe direction — the
     * sweep reports a grazing contact, positioned to about {@code 1e-3} of the segment, instead of
     * reporting nothing and letting the particle through. <strong>Near-tangency is the normal case
     * for a particle sliding along a curve, not an exotic one</strong>, so the alternative is a
     * particle falling through the ground on whichever frame the rounding lands the wrong way.
     */
    private static final double POSITIVE_DISCRIMINANT_EPSILON = 1e-3;

    /**
     * The same threshold <em>below</em> zero, and tight, because none of the above applies on that
     * side: a negative discriminant means three real roots, all of which the trigonometric form
     * recovers accurately even when two of them very nearly coincide. Nothing is lost there, so
     * there is nothing to trade precision for — widening this band would only replace two accurate
     * near-coincident roots with one approximate double root.
     */
    private static final double NEGATIVE_DISCRIMINANT_EPSILON = 1e-12;

    private CubicSolver() {
    }

    /**
     * Solves {@code a·t³ + b·t² + c·t + d = 0} over the reals, writing the roots into
     * {@code outRoots} in <strong>ascending order</strong> and returning how many there are.
     * Elements past the returned count are left untouched.
     *
     * <p>Multiplicity is not reported: a repeated root contributes a single value, so
     * {@code (t-1)²(t+2)} returns two roots and {@code (t-2)³} returns one. Roots that are merely
     * <em>close</em> are still separate values — the count is not a reliable way to detect a
     * tangency.
     *
     * <p>Degenerate cases, all reachable in practice as a trajectory turns axis-aligned or a segment
     * flattens: {@code a ≈ 0} solves the quadratic, {@code a ≈ b ≈ 0} the linear equation, and a
     * non-zero constant has no roots. The <strong>all-zero</strong> polynomial is satisfied by every
     * real {@code t}; rather than report an infinite root set this returns {@code 0}, which the
     * caller sees as "no intersection". A degenerate segment reaching the sweep is already a C3/C5
     * violation the validator should have rejected.
     *
     * @param outRoots destination, length at least {@link #MAX_ROOTS}
     * @return the number of distinct real roots written, {@code 0} to {@link #MAX_ROOTS}
     * @throws IllegalArgumentException if {@code outRoots} is too short
     */
    public static int realRoots(float a, float b, float c, float d, float[] outRoots) {
        if (outRoots.length < MAX_ROOTS) {
            throw new IllegalArgumentException(
                "outRoots must hold at least " + MAX_ROOTS + " roots, was " + outRoots.length);
        }

        double scale = Math.max(Math.max(Math.abs(a), Math.abs(b)),
                                Math.max(Math.abs(c), Math.abs(d)));
        if (scale == 0) {
            return 0;
        }
        double epsilon = COEFFICIENT_EPSILON * scale;

        if (Math.abs(a) <= epsilon) {
            return quadraticRoots(b, c, d, epsilon, outRoots);
        }
        return cubicRoots(a, b, c, d, outRoots);
    }

    /** {@code b·t² + c·t + d = 0}, dropping to {@link #linearRoots} when {@code b} vanishes too. */
    private static int quadraticRoots(double b, double c, double d, double epsilon, float[] outRoots) {
        if (Math.abs(b) <= epsilon) {
            return linearRoots(c, d, epsilon, outRoots);
        }

        double discriminant = c * c - 4 * b * d;
        double discriminantScale = Math.max(c * c, Math.abs(4 * b * d));
        double discriminantEpsilon = QUADRATIC_DISCRIMINANT_EPSILON * discriminantScale;

        if (discriminant < -discriminantEpsilon) {
            return 0;
        }
        if (discriminant <= discriminantEpsilon) {
            return emit(outRoots, -c / (2 * b));
        }

        // Citardauq/Cardano hybrid: adding the two same-signed terms avoids the cancellation the
        // textbook (-c ± √Δ) / 2b form suffers from when 4bd is small next to c².
        double root = Math.sqrt(discriminant);
        double q = -0.5 * (c + (c >= 0 ? root : -root));
        return emit(outRoots, q / b, d / q);
    }

    /** {@code c·t + d = 0}; a constant (non-zero, since the scale test already passed) has no roots. */
    private static int linearRoots(double c, double d, double epsilon, float[] outRoots) {
        if (Math.abs(c) <= epsilon) {
            return 0;
        }
        return emit(outRoots, -d / c);
    }

    /** Cardano proper: normalize, depress, branch on the discriminant, then undepress. */
    private static int cubicRoots(double a, double b, double c, double d, float[] outRoots) {
        double normalizedB = b / a;
        double normalizedC = c / a;
        double normalizedD = d / a;

        // t = u - shift gives the depressed cubic u³ + p·u + q = 0.
        double shift = normalizedB / 3;
        double p = normalizedC - normalizedB * shift;
        double q = 2 * shift * shift * shift - shift * normalizedC + normalizedD;

        double halfQ = q / 2;
        double thirdP = p / 3;
        double cubedThirdP = thirdP * thirdP * thirdP;
        double discriminant = halfQ * halfQ + cubedThirdP;
        double discriminantScale = Math.max(halfQ * halfQ, Math.abs(cubedThirdP));

        if (discriminant > POSITIVE_DISCRIMINANT_EPSILON * discriminantScale) {
            // One real root and a complex pair.
            double root = Math.sqrt(discriminant);
            double u = Math.cbrt(-halfQ + root) + Math.cbrt(-halfQ - root);
            return emit(outRoots, u - shift);
        }

        if (discriminant >= -NEGATIVE_DISCRIMINANT_EPSILON * discriminantScale) {
            if (p == 0) {
                // p = q = 0: a triple root sitting at the depression shift.
                return emit(outRoots, -shift);
            }
            // A simple root and a double root. (p is non-zero here: p = 0 with q != 0 makes the
            // discriminant strictly positive, so that case took the branch above.)
            return emit(outRoots, 3 * q / p - shift, -3 * q / (2 * p) - shift);
        }

        // Three distinct real roots. Cardano's radicals are complex here even though the roots are
        // not (casus irreducibilis), so this branch uses the trigonometric form instead:
        //   u_k = 2√(-p/3) · cos( acos( 3q / (p · 2√(-p/3)) ) / 3 - 2πk/3 )
        // A discriminant below zero forces p < 0, so the square root is real.
        double amplitude = 2 * Math.sqrt(-thirdP);
        double cosineArgument = clampToCosineRange(3 * q / (p * amplitude));
        double angle = Math.acos(cosineArgument) / 3;
        double third = 2 * Math.PI / 3;

        return emit(outRoots,
            amplitude * Math.cos(angle) - shift,
            amplitude * Math.cos(angle - third) - shift,
            amplitude * Math.cos(angle - 2 * third) - shift);
    }

    /** Rounding can push the argument a few ulps outside [-1, 1], where {@code acos} is NaN. */
    private static double clampToCosineRange(double value) {
        if (value <= -1) {
            return -1;
        }
        if (value >= 1) {
            return 1;
        }
        return value;
    }

    /**
     * Narrows the roots to {@code float}, sorts them, and returns the count — dropping any that did
     * not survive the narrowing finite. Nothing above should be able to produce a NaN or an infinity
     * from finite coefficients, and this is the guarantee that it does not matter if something does.
     */
    private static int emit(float[] outRoots, double root) {
        float narrowed = (float) root;
        if (!Float.isFinite(narrowed)) {
            return 0;
        }
        outRoots[0] = narrowed;
        return 1;
    }

    private static int emit(float[] outRoots, double first, double second) {
        int count = emit(outRoots, first);
        float narrowed = (float) second;
        if (Float.isFinite(narrowed)) {
            outRoots[count++] = narrowed;
        }
        Arrays.sort(outRoots, 0, count);
        return count;
    }

    private static int emit(float[] outRoots, double first, double second, double third) {
        int count = emit(outRoots, first, second);
        float narrowed = (float) third;
        if (Float.isFinite(narrowed)) {
            outRoots[count++] = narrowed;
        }
        Arrays.sort(outRoots, 0, count);
        return count;
    }

}
