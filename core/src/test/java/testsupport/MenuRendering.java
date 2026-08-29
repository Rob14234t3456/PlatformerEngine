package testsupport;

import bob.platformer.engine.menu.AbstractMenu;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.viewport.Viewport;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Drives all four of {@link AbstractMenu}'s draw hooks - {@code drawShapes} and {@code drawText} on
 * the HUD surface, {@code drawWorldShapes} and {@code drawWorldText} on the world surface - with the
 * render targets a menu test does not assert on mocked out, so a test can name only the one it cares
 * about. Both shape hooks are handed the same {@code ShapeRenderer}, so a test asserting on geometry
 * does not have to care which surface a menu chose to draw it on.
 *
 * <p>{@code getWorldHeight()} is the only thing any pass reads off the viewport - it
 * derives the font scale and the row spacing from it - so it is the only stub here. {@code 10f} is
 * arbitrary but shared: every menu test that asserts on drawn geometry does so in units derived from
 * it, so changing it changes their expected numbers.
 *
 * <p>Note this does <em>not</em> select the menu. Both HUD passes early-out on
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
        menu.drawWorldShapes(viewport, shapeRenderer, font);
        menu.drawWorldText(mock(Batch.class), viewport, font);
    }
}
