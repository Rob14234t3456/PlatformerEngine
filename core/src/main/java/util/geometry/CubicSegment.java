package util.geometry;

import com.badlogic.gdx.math.Vector2;
import lombok.Getter;

/**
 * A single cubic Bézier segment: the curve analogue of {@link Line2}.
 *
 * <p>Pure geometry, no engine dependencies. This is the authoring/editor-side type, in the same
 * position {@link Line2} occupies relative to {@code bob.platformer.engine.physics.EdgeMath} — the
 * allocation-free scalar port for the hot sweep is a separate class and is not this one. Every
 * method here allocates its result.
 *
 * <p>Evaluation uses the Bernstein basis rather than the monomial form
 * ({@code a t³ + b t² + c t + d}). It is better conditioned, and it makes {@link #at(float)} return
 * {@code p0} and {@code p3} <em>exactly</em> at {@code t = 0} and {@code t = 1} because all but one
 * basis function is exactly zero there. The monomial form only lands near the endpoints, which shows
 * up as a visible seam between segments at a joint.
 *
 * <p>Nothing is cached. The monomial coefficients are recomputed by {@link #monomialA()} and friends
 * on every call, so a control point can be mutated in place without any staleness protocol - the
 * {@code shapeDirty} class of bug {@code Solid} documents cannot happen here.
 *
 * <p><strong>No method returns NaN for finite control points.</strong> The two places a naive
 * implementation would produce one — {@link #normalAt(float)} and {@link #curvatureAt(float)} at a
 * point where {@code B'(t) = 0} — return documented sentinels instead. A zero derivative is a
 * violation of curve invariant C3 (see {@code docs/ideas/curve-solids/proposal.md}) that the
 * validator is supposed to reject at edit time; the geometry layer must not be the thing that
 * poisons the physics tables when it did not. A NaN reaching the sweep is silently discarded
 * ({@code fraction < bestFraction} is false for NaN) and a NaN reaching a particle's position or
 * velocity stops that particle colliding with anything, permanently, with no error.
 */
@Getter
public class CubicSegment {

    private final Vector2 p0;
    private final Vector2 p1;
    private final Vector2 p2;
    private final Vector2 p3;

    /**
     * Stores the control points by reference, matching {@link Line2}'s handling of its endpoints.
     * Since nothing is derived eagerly, mutating one afterwards is safe.
     */
    public CubicSegment(Vector2 p0, Vector2 p1, Vector2 p2, Vector2 p3) {
        this.p0 = p0;
        this.p1 = p1;
        this.p2 = p2;
        this.p3 = p3;
    }

    /**
     * {@code B(t)}. Exactly {@code p0} at {@code t = 0} and exactly {@code p3} at {@code t = 1}.
     */
    public Vector2 at(float t) {
        float s = 1 - t;
        float b0 = s * s * s;
        float b1 = 3 * s * s * t;
        float b2 = 3 * s * t * t;
        float b3 = t * t * t;
        return new Vector2(
            b0 * p0.x + b1 * p1.x + b2 * p2.x + b3 * p3.x,
            b0 * p0.y + b1 * p1.y + b2 * p2.y + b3 * p3.y);
    }

    /**
     * {@code B'(t) = 3(1-t)²(p1-p0) + 6(1-t)t(p2-p1) + 3t²(p3-p2)} — the tangent, not normalized.
     * Exactly {@code 3(p1 - p0)} at {@code t = 0} and {@code 3(p3 - p2)} at {@code t = 1}.
     */
    public Vector2 derivativeAt(float t) {
        float s = 1 - t;
        float w0 = 3 * s * s;
        float w1 = 6 * s * t;
        float w2 = 3 * t * t;
        return new Vector2(
            w0 * (p1.x - p0.x) + w1 * (p2.x - p1.x) + w2 * (p3.x - p2.x),
            w0 * (p1.y - p0.y) + w1 * (p2.y - p1.y) + w2 * (p3.y - p2.y));
    }

    /** {@code B''(t) = 6(1-t)(p2 - 2p1 + p0) + 6t(p3 - 2p2 + p1)}. */
    public Vector2 secondDerivativeAt(float t) {
        float s = 1 - t;
        float w0 = 6 * s;
        float w1 = 6 * t;
        return new Vector2(
            w0 * (p2.x - 2 * p1.x + p0.x) + w1 * (p3.x - 2 * p2.x + p1.x),
            w0 * (p2.y - 2 * p1.y + p0.y) + w1 * (p3.y - 2 * p2.y + p1.y));
    }

    /**
     * The unit outward normal at {@code t}, using the same convention as {@link Line2#getNormal()}:
     * the tangent rotated 90° counter-clockwise ({@code rotate90(1)}), which under the engine's
     * clockwise winding convention points out of the solid. A degenerate cubic
     * ({@code p1 == p0, p2 == p3}) therefore has the same normal as the {@link Line2} from
     * {@code p0} to {@code p3}.
     *
     * <p><strong>Sentinel:</strong> at a cusp ({@code B'(t) == 0}, a C3 violation) there is no
     * defined tangent, so this returns the <strong>zero vector</strong> rather than
     * {@code (NaN, NaN)}. Callers that care can test {@code isZero()}.
     */
    public Vector2 normalAt(float t) {
        Vector2 tangent = derivativeAt(t);
        // hypot in double: a float-length nor() would underflow to a non-unit result for a
        // denormally short tangent instead of normalizing it.
        double length = Math.hypot(tangent.x, tangent.y);
        if (length == 0) {
            return new Vector2();
        }
        // rotate90(1) maps (x, y) to (-y, x).
        return new Vector2((float) (-tangent.y / length), (float) (tangent.x / length));
    }

    /**
     * Unsigned curvature {@code κ(t) = |B'(t) × B''(t)| / |B'(t)|³}, i.e. the reciprocal of the
     * radius of the osculating circle. {@code 0} for a straight (degenerate) cubic.
     *
     * <p><strong>Sentinel:</strong> {@code 0} at a cusp — see {@link #signedCurvatureAt(float)}.
     */
    public float curvatureAt(float t) {
        return Math.abs(signedCurvatureAt(t));
    }

    /**
     * Curvature keeping the sign of the 2D cross product: positive where the curve turns
     * counter-clockwise, negative where it turns clockwise. The sign change across an inflection is
     * what the curve validator uses to find them.
     *
     * <p><strong>Sentinel:</strong> {@code 0} where {@code B'(t) = 0} (a cusp, C3) — the quotient is
     * {@code 0/0} there. {@code 0} is also returned in place of an overflow to infinity, for the
     * same reason the cusp is guarded: nothing downstream is allowed to inherit a non-finite value.
     */
    public float signedCurvatureAt(float t) {
        Vector2 first = derivativeAt(t);
        Vector2 second = secondDerivativeAt(t);

        double speedSquared = (double) first.x * first.x + (double) first.y * first.y;
        if (speedSquared == 0) {
            return 0f;
        }

        double cross = (double) first.x * second.y - (double) first.y * second.x;
        double speed = Math.sqrt(speedSquared);
        float curvature = (float) (cross / (speed * speed * speed));

        return Float.isFinite(curvature) ? curvature : 0f;
    }

    /**
     * The {@code t³} coefficient of the monomial form, {@code -p0 + 3p1 - 3p2 + p3}.
     *
     * <p>The monomial form is what the trajectory-versus-curve intersection needs: substituting
     * {@code B(t)} into a line's implicit form gives a scalar cubic whose coefficients are these
     * four vectors dotted with the line normal, which {@link CubicSolver} then solves in closed
     * form. Recomputed per call — see the class note on caching.
     */
    public Vector2 monomialA() {
        return new Vector2(
            -p0.x + 3 * p1.x - 3 * p2.x + p3.x,
            -p0.y + 3 * p1.y - 3 * p2.y + p3.y);
    }

    /** The {@code t²} coefficient of the monomial form, {@code 3p0 - 6p1 + 3p2}. */
    public Vector2 monomialB() {
        return new Vector2(
            3 * p0.x - 6 * p1.x + 3 * p2.x,
            3 * p0.y - 6 * p1.y + 3 * p2.y);
    }

    /** The {@code t} coefficient of the monomial form, {@code -3p0 + 3p1}. */
    public Vector2 monomialC() {
        return new Vector2(
            -3 * p0.x + 3 * p1.x,
            -3 * p0.y + 3 * p1.y);
    }

    /** The constant coefficient of the monomial form, {@code p0}. */
    public Vector2 monomialD() {
        return p0.cpy();
    }

}
