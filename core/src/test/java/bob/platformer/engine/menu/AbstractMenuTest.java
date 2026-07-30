package bob.platformer.engine.menu;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import testsupport.AcceptanceTest;

import java.util.ArrayList;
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

    /**
     * A real {@link BitmapFont} rather than a mock: {@code GlyphLayout} reads {@code BitmapFontData}
     * off the field directly, so a mock would hand it a null. The metrics come from the font libGDX
     * ships on its own classpath (the one {@code new BitmapFont()} defaults to), since {@code assets/}
     * is not on the test classpath - it is smaller than the {@code arial.fnt} the game loads, so rows
     * here have to be longer than realistic ones to clear {@code getDisplayWidth()}'s floor.
     *
     * <p>{@code load} is overridden away because binding glyphs to texture regions needs a GL
     * context, and {@code draw} records rather than renders for the same reason.
     */
    private static class TestFont extends BitmapFont {

        private static final float FONT_SCALE = .0066f;

        private final List<String> drawnRows = new ArrayList<>();

        TestFont() {
            super(new BitmapFontData(Gdx.files.classpath("com/badlogic/gdx/utils/lsans-15.fnt"), false),
                    Array.with(new TextureRegion()), false);
            getData().setScale(FONT_SCALE);
        }

        @Override
        protected void load(BitmapFontData data) {}

        @Override
        public GlyphLayout draw(Batch batch, CharSequence str, float x, float y) {
            drawnRows.add(str.toString());
            return null;
        }
    }

    private static List<String> drawnRows(AbstractMenu menu, TestFont font) {
        drawSelected(menu, font, mock(ShapeRenderer.class));
        return font.drawnRows;
    }

    private static float backgroundWidth(AbstractMenu menu, TestFont font) {
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        drawSelected(menu, font, shapeRenderer);

        ArgumentCaptor<Float> width = ArgumentCaptor.forClass(Float.class);
        verify(shapeRenderer).rect(anyFloat(), anyFloat(), width.capture(), anyFloat());
        return width.getValue();
    }

    private static void drawSelected(AbstractMenu menu, TestFont font, ShapeRenderer shapeRenderer) {
        Viewport viewport = mock(Viewport.class);
        when(viewport.getWorldHeight()).thenReturn(10f);

        menu.draw(mock(Batch.class), viewport, shapeRenderer, font);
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
        TestFont font = new TestFont();
        when(viewport.getWorldHeight()).thenReturn(10f);

        menu.draw(batch, viewport, shapeRenderer, font);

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
        assertThat(drawnRows(menu, new TestFont())).contains("could not find file tmp.csv");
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

        assertThat(drawnRows(menu, new TestFont())).contains("IllegalStateException");
    }

    @Test
    void statusIsRenderedAsAnExtraRowBelowTheOptions() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        menu.status("nothing near the cursor - nothing deleted");

        assertThat(drawnRows(menu, new TestFont()))
                .containsExactly("a", "->", "nothing near the cursor - nothing deleted");
    }

    @Test
    void aBlankStatusIsNotRendered() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        menu.status(null);

        assertThat(drawnRows(menu, new TestFont())).containsExactly("a", "->");
    }

    @Test
    void statusIsClearedWhenTheMenuIsReselected() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);
        menu.status("stale message from ten minutes ago");

        when(Gdx.input.isKeyJustPressed(Input.Keys.F5)).thenReturn(true);
        menu.controls();

        assertThat(drawnRows(menu, new TestFont())).containsExactly("a", "->");
    }

    @Test
    void displayWidthGrowsWhenALongOptionIsAdded() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        float shortWidth = backgroundWidth(menu, new TestFont());

        menu.addOption(new MenuOption(
                () -> "an option whose display text is far too long to fit inside the old hardcoded four world units",
                menu::doNothing));

        assertThat(backgroundWidth(menu, new TestFont())).isGreaterThan(shortWidth);
    }

    @Test
    void displayWidthGrowsWhenTheStatusIsLongerThanEveryOption() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        float withoutStatus = backgroundWidth(menu, new TestFont());

        menu.status("a status line long enough that the background box has to grow to fit all of it");

        assertThat(backgroundWidth(menu, new TestFont())).isGreaterThan(withoutStatus);
    }

    @Test
    void displayWidthKeepsAFloorSoShortMenusDoNotShrink() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        menu.addOption(new MenuOption(() -> "a", menu::doNothing));
        Menus.selectMenu(menu);

        assertThat(backgroundWidth(menu, new TestFont())).isEqualTo(4f);
    }

}
