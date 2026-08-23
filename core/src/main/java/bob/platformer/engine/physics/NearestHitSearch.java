package bob.platformer.engine.physics;

import bob.platformer.engine.ecs.EdgeBlockRef;
import com.badlogic.gdx.math.Vector2;

final class NearestHitSearch {

    private final Vector2 candidatePoint = new Vector2();
    private final EdgeHit nearest = new EdgeHit();

    EdgeHit findNearest(PhysicsWorld physicsWorld, Sweep sweep, int excludedEdge) {
        EdgeTable edges = physicsWorld.edges();

        float endOfFrameX = sweep.endOfFrameX();
        float endOfFrameY = sweep.endOfFrameY();
        float vx = sweep.vx();
        float vy = sweep.vy();
        float remaining = sweep.remaining();
        float delta = sweep.delta();

        int nearestEdge = -1;
        float nearestFraction = Float.POSITIVE_INFINITY;

        int edgeCount = edges.rowCount();
        for (int edge = 0; edge < edgeCount; edge++) {
            if (edge == excludedEdge) {
                continue;
            }

            float ex1 = edges.x1(edge);
            float ey1 = edges.y1(edge);
            float ex2 = edges.x2(edge);
            float ey2 = edges.y2(edge);

            float relativeVx = vx - (edges.dx(edge) / delta);
            float relativeVy = vy - (edges.dy(edge) / delta);
            float travelX = relativeVx * remaining;
            float travelY = relativeVy * remaining;
            float intervalStartX = endOfFrameX - travelX;
            float intervalStartY = endOfFrameY - travelY;

            if (!approachesFromOutside(ex1, ey1, ex2, ey2,
                intervalStartX, intervalStartY, endOfFrameX, endOfFrameY)) {
                continue;
            }

            boolean hit = EdgeMath.intersect(ex1, ey1, ex2, ey2,
                intervalStartX, intervalStartY, endOfFrameX, endOfFrameY, candidatePoint);
            if (!hit) {
                continue;
            }

            float fraction = travelFractionTo(candidatePoint.x, candidatePoint.y,
                intervalStartX, intervalStartY, travelX, travelY);

            if (fraction < nearestFraction) {
                EdgeBlockRef block = liveOwnerBlockOf(physicsWorld, edges, edge);
                if (block == null) {
                    continue;
                }
                nearestEdge = edge;
                nearestFraction = fraction;
                nearest.set(edge, block, fraction,
                    candidatePoint.x, candidatePoint.y, relativeVx, relativeVy);
            }
        }

        return nearestEdge < 0 ? null : nearest;
    }

    // see docs/physics-and-collision.md - solids are wound clockwise, so a trajectory crossing the
    // edge from the outside is exactly one with a positive determinant
    private static boolean approachesFromOutside(float ex1, float ey1, float ex2, float ey2,
                                                 float startX, float startY,
                                                 float endX, float endY) {
        return EdgeMath.determinant(ex1, ey1, ex2, ey2, startX, startY, endX, endY) > 0;
    }

    private static float travelFractionTo(float pointX, float pointY,
                                          float startX, float startY,
                                          float travelX, float travelY) {
        float length2 = (travelX * travelX) + (travelY * travelY);
        return length2 == 0f ? 0f
            : ((((pointX - startX) * travelX) + ((pointY - startY) * travelY)) / length2);
    }

    private static EdgeBlockRef liveOwnerBlockOf(PhysicsWorld physicsWorld, EdgeTable edges, int edge) {
        return physicsWorld.world().get(edges.ownerEntity(edge), EdgeBlockRef.class);
    }

}
