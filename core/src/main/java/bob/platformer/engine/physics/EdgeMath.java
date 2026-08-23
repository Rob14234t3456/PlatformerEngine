package bob.platformer.engine.physics;

import com.badlogic.gdx.math.Vector2;

/**
 * Allocation-free, scalar ports of the segment-intersection math in {@link util.geometry.Line2}.
 *
 * <p>Every method here is a direct transliteration of the corresponding {@code Line2} method -
 * same formulas, same {@code DEFAULT_INTERSECTION_FORWARDS_TOLERANCE}, same exact
 * {@code determinant != 0} zero-comparison (see docs/code-review-report.md #18, which this refactor
 * deliberately does not fix). Correctness is pinned by {@code EdgeMathTest}, which runs both
 * implementations against the same inputs and asserts they agree. {@code Line2} itself is kept for
 * everything that still deals in whole polygons/edges (level editor, CSV I/O, debug draw, jump
 * normals).
 *
 * <p>Each segment is passed as two endpoints ({@code x1, y1) -> (x2, y2)}. Where {@code Line2}'s
 * method is an instance method on a "this" line taking an "other" line parameter, the "a" segment
 * here plays the role of "this" and the "b" segment plays the role of the parameter - so
 * {@code intersect(edge, trajectory, ...)} mirrors {@code edge.intersection(trajectory)}, and
 * {@code parallelize(displacement, edge, ...)} mirrors {@code displacementLine.parralelize(edge)}.
 */
public final class EdgeMath {

    public static final float DEFAULT_INTERSECTION_FORWARDS_TOLERANCE = .05f;

    private EdgeMath() {
    }

    /** Mirrors {@code Line2.intersectionDeterminant}: cross(bVector, aVector). */
    public static float determinant(float ax1, float ay1, float ax2, float ay2,
                                     float bx1, float by1, float bx2, float by2) {
        float aDx = ax2 - ax1;
        float aDy = ay2 - ay1;
        float bDx = bx2 - bx1;
        float bDy = by2 - by1;
        return (bDx * aDy) - (aDx * bDy);
    }

    /**
     * Mirrors {@code Line2.intersection(Line2, tolerance)}. On a hit, writes the intersection point
     * (expressed along segment A, matching {@code Line2}'s convention) into {@code outPoint} and
     * returns {@code true}; leaves {@code outPoint} untouched and returns {@code false} otherwise.
     */
    public static boolean intersect(float ax1, float ay1, float ax2, float ay2,
                                     float bx1, float by1, float bx2, float by2,
                                     float tolerance, Vector2 outPoint) {
        float aDx = ax2 - ax1;
        float aDy = ay2 - ay1;
        float bDx = bx2 - bx1;
        float bDy = by2 - by1;

        float determinant = (bDx * aDy) - (aDx * bDy);

        if (determinant != 0) {
            float t = (1 / determinant) * ((bDx * (by1 - ay1)) - (bDy * (bx1 - ax1)));
            float u = (1 / determinant) * ((aDx * (by1 - ay1)) - (aDy * (bx1 - ax1)));

            if (0f - tolerance <= t && t <= 1f + tolerance
                && 0f - tolerance <= u && u <= 1f + tolerance) {
                outPoint.set(ax1 + (aDx * t), ay1 + (aDy * t));
                return true;
            }
        }

        return false;
    }

    public static boolean intersect(float ax1, float ay1, float ax2, float ay2,
                                     float bx1, float by1, float bx2, float by2,
                                     Vector2 outPoint) {
        return intersect(ax1, ay1, ax2, ay2, bx1, by1, bx2, by2,
            DEFAULT_INTERSECTION_FORWARDS_TOLERANCE, outPoint);
    }

    /**
     * Mirrors {@code Line2.parralelize}: projects segment A onto segment B's direction, scaled so
     * the dot product with B's direction is preserved. Writes the result into {@code out}.
     */
    public static void parallelize(float ax1, float ay1, float ax2, float ay2,
                                    float bx1, float by1, float bx2, float by2,
                                    Vector2 out) {
        float aDx = ax2 - ax1;
        float aDy = ay2 - ay1;
        float bDx = bx2 - bx1;
        float bDy = by2 - by1;

        float bLen = (float) Math.sqrt((bDx * bDx) + (bDy * bDy));
        float newModulus = ((aDx * bDx) + (aDy * bDy)) / bLen;

        out.set(bDx / bLen, bDy / bLen).scl(newModulus);
    }

}
