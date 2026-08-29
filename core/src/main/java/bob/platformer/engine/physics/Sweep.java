package bob.platformer.engine.physics;

import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;

final class Sweep {

    private final SurfaceResponse surfaceResponse = new SurfaceResponse();

    private final float delta;

    // see docs/physics-and-collision.md - end-of-frame is the one instant at which every moving
    // edge's own frame coincides with the world frame, so a single position here stays directly
    // comparable across edges travelling at different speeds
    private float endOfFrameX;
    private float endOfFrameY;
    private float vx;
    private float vy;
    private float remaining;
    private float lastContactX;
    private float lastContactY;

    Sweep(float x, float y, float vx, float vy, float delta) {
        this.delta = delta;
        this.vx = vx;
        this.vy = vy;
        this.remaining = delta;
        this.endOfFrameX = x + (vx * delta);
        this.endOfFrameY = y + (vy * delta);
        this.lastContactX = x;
        this.lastContactY = y;
    }

    float delta() {
        return delta;
    }

    float vx() {
        return vx;
    }

    float vy() {
        return vy;
    }

    float remaining() {
        return remaining;
    }

    float endOfFrameX() {
        return endOfFrameX;
    }

    float endOfFrameY() {
        return endOfFrameY;
    }

    boolean hasTimeLeft() {
        return remaining > 0f;
    }

    void resolve(EdgeHit hit, EdgeTable edges, float bounce) {
        int edge = hit.edge;

        remaining *= 1f - MathUtils.clamp(hit.fraction, 0f, 1f);

        Vector2 slide = surfaceResponse.deflect(hit.relativeVx, hit.relativeVy,
            edges.x1(edge), edges.y1(edge), edges.x2(edge), edges.y2(edge),
            edges.friction(edge), bounce);

        float edgeTravelLeft = remaining / delta;
        lastContactX = hit.pointX - (edges.dx(edge) * edgeTravelLeft);
        lastContactY = hit.pointY - (edges.dy(edge) * edgeTravelLeft);
        endOfFrameX = hit.pointX + (slide.x * remaining);
        endOfFrameY = hit.pointY + (slide.y * remaining);
        vx = slide.x + (edges.dx(edge) / delta);
        vy = slide.y + (edges.dy(edge) / delta);
    }

    float impactSpeed(EdgeHit hit, EdgeTable edges) {
        int edge = hit.edge;
        return surfaceResponse.normalSpeed(hit.relativeVx, hit.relativeVy,
            edges.x1(edge), edges.y1(edge), edges.x2(edge), edges.y2(edge));
    }

    void parkOnLastContact() {
        endOfFrameX = lastContactX;
        endOfFrameY = lastContactY;
    }

    void writeTo(ParticleTable particles, int row) {
        particles.setPosition(row, endOfFrameX, endOfFrameY);
        particles.setVelocity(row, vx, vy);
    }

}
