package bob.platformer.engine.objects.solids;

import com.badlogic.gdx.math.Vector2;

public class OscillatingSquare extends Solid {

    private float frameTime = 0;

    OscillatingSquare() {
        super();
        getPosition().add(new Vector2(3, 3));
        getBaseShape().addVertex(new Vector2(0f, 0f));
        getBaseShape().addVertex(new Vector2(0f, 1f));
        getBaseShape().addVertex(new Vector2(1f, 1f));
        getBaseShape().addVertex(new Vector2(1f, 0f));
    }

    @Override
    public void logic() {
        super.logic();
        frameTime = (frameTime + .01f) % 1;
        velocity = new Vector2(3f, (float) (3 + Math.sin(Math.PI * frameTime))).sub(getPosition());
    }

}
