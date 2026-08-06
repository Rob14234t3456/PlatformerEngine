package bob.platformer.engine.render;

import com.badlogic.gdx.graphics.g2d.Batch;

/** A {@link Positioned} thing that also knows how to draw itself. */
public interface Renderable extends Positioned {

    void draw(Batch batch);

}
