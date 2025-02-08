package util.geometry;

import com.badlogic.gdx.math.Vector2;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

public class Polygon2 {

    private final List<Vector2> vertices;

    public Polygon2() {
        this.vertices = new ArrayList<>();
    }

    public List<Vector2> getVertices() {
        return vertices;
    }

    public void addVertex(Vector2 vertex) {
        vertices.add(vertex);
    }

    public List<Line2> getEdges() {
        return IntStream.range(0, vertices.size())
            .mapToObj(i -> new Line2(vertices.get(i), vertices.get((i+1)%vertices.size())))
            .toList();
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
