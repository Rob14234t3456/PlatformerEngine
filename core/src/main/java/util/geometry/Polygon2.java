package util.geometry;

import com.badlogic.gdx.math.Vector2;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

@Getter
public class Polygon2 {

    private final List<Vector2> vertices;

    public Polygon2() {
        this.vertices = new ArrayList<>();
    }

    public void addVertex(Vector2 vertex) {
        vertices.add(vertex);
    }

    public List<Line2> getEdges() {
        return IntStream.range(0, vertices.size())
            .mapToObj(i -> new Line2(vertices.get(i), vertices.get((i+1)%vertices.size())))
            .toList();
    }

    /**
     * The shoelace signed area of a vertex ring. In the engine's y-<b>up</b> world space a
     * <b>clockwise</b> polygon has a <b>negative</b> signed area and a counter-clockwise one a
     * positive area.
     *
     * <p>Fewer than three vertices gives {@code 0} - no opinion, since a point or a line segment is
     * not wound either way. Degenerate shapes are the level editor's problem, not this method's.
     *
     * <p>Static so a caller holding a bare vertex list - the editor's in-progress buffer - can ask
     * about winding without building a throwaway {@code Polygon2} every frame.
     *
     * <p>Note that docs/ideas/curve-solids/editor-mockup.html makes the opposite comparison because
     * canvas y is down; do not copy its {@code > 0} test without flipping it.
     */
    public static float signedArea(List<Vector2> vertices) {
        float sum = 0f;
        for (int i = 0; i < vertices.size(); i++) {
            Vector2 a = vertices.get(i);
            Vector2 b = vertices.get((i + 1) % vertices.size());
            sum += (a.x * b.y) - (b.x * a.y);
        }
        return sum / 2f;
    }

    public float signedArea() {
        return signedArea(vertices);
    }

    /**
     * Whether this polygon is wound clockwise - the winding the collision sweep requires, see
     * docs/physics-and-collision.md. A polygon with fewer than three vertices is not clockwise: it
     * has no winding at all.
     */
    public boolean isClockwise() {
        return signedArea() < 0f;
    }

    /**
     * Reverses the vertex order in place, flipping the winding. Every edge {@code v[i] -> v[i+1]}
     * becomes its own reverse, so the shape drawn is identical and only its orientation changes.
     */
    public void reverse() {
        Collections.reverse(vertices);
    }

    public Polygon2 cpy() {
        Polygon2 newPolygon = new Polygon2();
        getVertices().forEach(vertex -> newPolygon.addVertex(vertex.cpy()));
        return newPolygon;
    }

    public Polygon2 transform(Vector2 vector) {
        getVertices().forEach(vertex -> vertex.add(vector));
        return this;
    }

}
