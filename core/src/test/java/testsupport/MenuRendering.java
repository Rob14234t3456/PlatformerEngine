package testsupport;

import bob.platformer.engine.menu.AbstractMenu;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.viewport.Viewport;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Drives {@link AbstractMenu#drawShapes} and {@link AbstractMenu#drawText} with the render targets a
 * menu test does not assert on mocked out, so a test can name only the one it cares about.
 *
 * <p>{@code getWorldHeight()} is the only thing either pass reads off the viewport - it
 * derives the font scale and the row spacing from it - so it is the only stub here. {@code 10f} is
 * arbitrary but shared: every menu test that asserts on drawn geometry does so in units derived from
 * it, so changing it changes their expected numbers.
 *
 * <p>Note this does <em>not</em> select the menu. Both passes early-out on
 * {@code Menus.isSelected(this)}, but {@code EditorMenu} deliberately renders its active tool's
 * affordance outside that gate, so "draw an unselected menu" is a case worth being able to express.
 */
public final class MenuRendering {

    private MenuRendering() {
    }

    public static void draw(AbstractMenu menu, ShapeRenderer shapeRenderer, BitmapFont font) {

        Viewport viewport = mock(Viewport.class);
        when(viewport.getWorldHeight()).thenReturn(10f);

        menu.drawShapes(viewport, shapeRenderer, font);
        menu.drawText(mock(Batch.class), viewport, font);
    }
}
