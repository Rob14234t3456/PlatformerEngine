package bob.platformer.engine.menu;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import testsupport.AcceptanceTest;
import testsupport.MenuRendering;
import testsupport.RecordingFont;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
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

        void status(String status) {
            setStatus(status);
        }
    }

    private static List<String> drawnRows(AbstractMenu menu, RecordingFont font) {
        drawSelected(menu, font, mock(ShapeRenderer.class));
        return font.drawnRows;
    }

    private static float backgroundWidth(AbstractMenu menu, RecordingFont font) {
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        drawSelected(menu, font, shapeRenderer);

        ArgumentCaptor<Float> width = ArgumentCaptor.forClass(Float.class);
        verify(shapeRenderer).rect(anyFloat(), anyFloat(), width.capture(), anyFloat());
        return width.getValue();
    }

    private static void drawSelected(AbstractMenu menu, RecordingFont font, ShapeRenderer shapeRenderer) {
        MenuRendering.draw(menu, shapeRenderer, font);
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

        menu.drawShapes(viewport, shapeRenderer, font);
        menu.drawText(batch, viewport, font);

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
        RecordingFont font = new RecordingFont();
        when(viewport.getWorldHeight()).thenReturn(10f);

        menu.drawShapes(viewport, shapeRenderer, font);
        menu.drawText(batch, viewport, font);

        verify(viewport, times(2)).getWorldHeight();
        verify(shapeRenderer).setColor(any(Color.class));
        verify(shapeRenderer).rect(anyFloat(), anyFloat(), anyFloat(), anyFloat());
        verify(batch).setColor(any(Color.class));
        assertThat(font.drawnRows).containsExactly("a", "->");
    }

    @Test
    void doNothingDoesNotThrow() {
        TestMenu menu = new TestMenu(Input.Keys.F5);

        assertThatCode(menu::doNothing).doesNotThrowAnyException();
    }

    @Test
    void anActionThatThrowsDoesNotPropagateOutOfControls() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "load", () -> {
            throw new RuntimeException("could not find file tmp.csv");
        }));
        Menus.selectMenu(menu);

        when(Gdx.input.isKeyJustPressed(Input.Keys.ENTER)).thenReturn(true);

        assertThatCode(menu::controls).doesNotThrowAnyException();
        assertThat(drawnRows(menu, new RecordingFont())).contains("could not find file tmp.csv");
    }

    @Test
    void anActionThrowingWithoutAMessageFallsBackToTheExceptionType() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "boom", () -> {
            throw new IllegalStateException();
        }));
        Menus.selectMenu(menu);

        when(Gdx.input.isKeyJustPressed(Input.Keys.ENTER)).thenReturn(true);
        menu.controls();

        assertThat(drawnRows(menu, new RecordingFont())).contains("IllegalStateException");
    }

    @Test
    void statusIsRenderedAsAnExtraRowBelowTheOptions() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        menu.status("nothing near the cursor - nothing deleted");

        assertThat(drawnRows(menu, new RecordingFont()))
                .containsExactly("a", "->", "nothing near the cursor - nothing deleted");
    }

    @Test
    void aBlankStatusIsNotRendered() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        menu.status(null);

        assertThat(drawnRows(menu, new RecordingFont())).containsExactly("a", "->");
    }

    @Test
    void statusIsClearedWhenTheMenuIsReselected() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);
        menu.status("stale message from ten minutes ago");

        when(Gdx.input.isKeyJustPressed(Input.Keys.F5)).thenReturn(true);
        menu.controls();

        assertThat(drawnRows(menu, new RecordingFont())).containsExactly("a", "->");
    }

    @Test
    void displayWidthGrowsWhenALongOptionIsAdded() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        float shortWidth = backgroundWidth(menu, new RecordingFont());

        menu.addOption(new MenuOption(
                () -> "an option whose display text is far too long to fit inside the old hardcoded four world units",
                menu::doNothing));

        assertThat(backgroundWidth(menu, new RecordingFont())).isGreaterThan(shortWidth);
    }

    @Test
    void displayWidthGrowsWhenTheStatusIsLongerThanEveryOption() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        float withoutStatus = backgroundWidth(menu, new RecordingFont());

        menu.status("a status line long enough that the background box has to grow to fit all of it");

        assertThat(backgroundWidth(menu, new RecordingFont())).isGreaterThan(withoutStatus);
    }

    @Test
    void displayWidthKeepsAFloorSoShortMenusDoNotShrink() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        assertThat(backgroundWidth(menu, new RecordingFont())).isEqualTo(4f);
    }

    @Test
    void theWorldSurfaceHooksDrawNothingByDefault() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        Viewport viewport = mock(Viewport.class);
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        Batch batch = mock(Batch.class);
        RecordingFont font = new RecordingFont();

        menu.drawWorldShapes(viewport, shapeRenderer, font);
        menu.drawWorldText(batch, viewport, font);

        verifyNoInteractions(shapeRenderer, batch, viewport);
        assertThat(font.drawnRows).isEmpty();
    }

}
