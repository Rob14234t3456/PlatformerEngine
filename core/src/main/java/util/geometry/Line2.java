package util.geometry;

import com.badlogic.gdx.math.Vector2;

import java.util.Optional;

public class Line2 {

    public static final float DEFAULT_INTERSECTION_FORWARDS_TOLERANCE = .05f;

    public Vector2 vector1;
    public Vector2 vector2;

    public Line2(Vector2 vector1, Vector2 vector2) {
        this.vector1 = vector1;
        this.vector2 = vector2;
    }

    public Vector2 getVector() {
        return new Vector2(this.vector2.x - this.vector1.x, this.vector2.y - this.vector1.y);
    }

    public Vector2 getNormal() {
        return this.getVector().rotate90(1).nor();
    }

    public float intersectionDeterminant(Line2 line) {
        Vector2 thisVector = this.getVector();
        Vector2 lineVector = line.getVector();

        return (lineVector.x * thisVector.y) - (thisVector.x * lineVector.y);
    }

    public Optional<Vector2> intersection(Line2 line) {
        return intersection(line, DEFAULT_INTERSECTION_FORWARDS_TOLERANCE);
    }

    public Optional<Vector2> intersection(Line2 line, float tolerance) {
        Vector2 thisVector = this.getVector();
        Vector2 lineVector = line.getVector();

        float determinant = intersectionDeterminant(line);

        if (determinant != 0) {
            // determine the point of intersection along the lines (as a single float representing the fraction
            // of the line at which the intersection occurs)
            float intersection = (1/ determinant) * ( (lineVector.x * (line.vector1.y - this.vector1.y))
                                                         -(lineVector.y * (line.vector1.x - this.vector1.x)) );
            float otherIntersection = (1/ determinant) * ( (thisVector.x * (line.vector1.y - this.vector1.y))
                                                         -(thisVector.y * (line.vector1.x - this.vector1.x)) );

            // if the point of intersection is within the bounds of the line, return that point of intersection
            if (0f - tolerance <= intersection && intersection <= 1f + tolerance &&
                0f - tolerance <= otherIntersection && otherIntersection <= 1f + tolerance) {
                return Optional.of(new Vector2(this.vector1.x + (thisVector.x * intersection),
                                               this.vector1.y + (thisVector.y * intersection)));
            }
        }

        return Optional.empty();
    }

    public Vector2 parralelize(Line2 line) {
        Vector2 thisVector = this.getVector();
        Vector2 lineVector = line.getVector();

        float newModulus = thisVector.dot(lineVector) / lineVector.len();
        return lineVector.cpy().nor().scl(newModulus);
    }

}
