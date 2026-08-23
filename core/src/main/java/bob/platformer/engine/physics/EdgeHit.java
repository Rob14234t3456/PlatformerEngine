package bob.platformer.engine.physics;

import bob.platformer.engine.ecs.EdgeBlockRef;

final class EdgeHit {

    int edge;
    EdgeBlockRef block;
    float fraction;
    float pointX;
    float pointY;
    float relativeVx;
    float relativeVy;

    void set(int edge, EdgeBlockRef block, float fraction,
             float pointX, float pointY, float relativeVx, float relativeVy) {
        this.edge = edge;
        this.block = block;
        this.fraction = fraction;
        this.pointX = pointX;
        this.pointY = pointY;
        this.relativeVx = relativeVx;
        this.relativeVy = relativeVy;
    }

}
