package bob.platformer.engine.menu;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AbstractMenuTest extends AcceptanceTest {

    private static class TestMenu extends AbstractMenu {
        TestMenu(int controlToggle) {
            super(controlToggle);
        }
    }

    @Test
    void constructingSelfRegistersIntoTheMenusRegistry() {
        when(Gdx.input.isKeyJustPressed(Input.Keys.F5)).thenReturn(true);

        TestMenu menu = new TestMenu(Input.Keys.F5);
        Menus.controls();

        assertThat(Menus.isSelected(menu)).isTrue();
    }

    @Test
    void addOptionAndGetPointedOptionDefaultsToTheFirstAddedOption() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        MenuOption first = new MenuOption(() -> "first", menu::doNothing);
        MenuOption second = new MenuOption(() -> "second", menu::doNothing);

        menu.addOption(first);
        menu.addOption(second);

        assertThat(menu.getPointedOption()).isSameAs(first);
    }

    @Test
    void pointerWrapsForwardWhenDownIsPressedWhileSelected() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        menu.addOption(new MenuOption(() -> "b", menu::doNothing));
        menu.addOption(new MenuOption(() -> "c", menu::doNothing));
        Menus.selectMenu(menu);

        when(Gdx.input.isKeyJustPressed(Input.Keys.DOWN)).thenReturn(true);

        menu.controls();
        assertThat(menu.getPointedOption().displayText().get()).isEqualTo("b");

        menu.controls();
        assertThat(menu.getPointedOption().displayText().get()).isEqualTo("c");

        menu.controls();
        assertThat(menu.getPointedOption().displayText().get()).isEqualTo("a");
    }

    @Test
    void pointerWrapsBackwardWhenUpIsPressedWhileSelected() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        menu.addOption(new MenuOption(() -> "b", menu::doNothing));
        menu.addOption(new MenuOption(() -> "c", menu::doNothing));
        Menus.selectMenu(menu);

        when(Gdx.input.isKeyJustPressed(Input.Keys.UP)).thenReturn(true);

        menu.controls();
        assertThat(menu.getPointedOption().displayText().get()).isEqualTo("c");
    }

    @Test
    void pointerDoesNotMoveOnUpDownWhenMenuIsNotSelected() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        menu.addOption(new MenuOption(() -> "b", menu::doNothing));

        when(Gdx.input.isKeyJustPressed(Input.Keys.DOWN)).thenReturn(true);

        menu.controls();

        assertThat(menu.getPointedOption().displayText().get()).isEqualTo("a");
    }

    @Test
    void drawIsNoOpWhenMenuIsNotSelected() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));

        Batch batch = mock(Batch.class);
        Viewport viewport = mock(Viewport.class);
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        BitmapFont font = mock(BitmapFont.class);

        menu.draw(batch, viewport, shapeRenderer, font);

        verifyNoInteractions(batch, viewport, shapeRenderer, font);
    }

    @Test
    void drawInteractsWithAllRenderTargetsWhenMenuIsSelected() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        Batch batch = mock(Batch.class);
        Viewport viewport = mock(Viewport.class);
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        BitmapFont font = mock(BitmapFont.class);
        when(viewport.getWorldHeight()).thenReturn(10f);

        menu.draw(batch, viewport, shapeRenderer, font);

        verify(viewport, times(2)).getWorldHeight();
        verify(shapeRenderer).setColor(any(Color.class));
        verify(shapeRenderer).rect(anyFloat(), anyFloat(), anyFloat(), anyFloat());
        verify(batch).setColor(any(Color.class));
        verify(font, times(2)).draw(eq(batch), anyString(), anyFloat(), anyFloat());
    }

    @Test
    void doNothingDoesNotThrow() {
        TestMenu menu = new TestMenu(Input.Keys.F5);

        assertThatCode(menu::doNothing).doesNotThrowAnyException();
    }

}
