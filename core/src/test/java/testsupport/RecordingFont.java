package testsupport;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;

import java.util.ArrayList;
import java.util.List;

/**
 * A real {@link BitmapFont} rather than a mock: {@code GlyphLayout} reads {@code BitmapFontData} off
 * the field directly, so a mock would hand it a null. The metrics come from the font libGDX ships on
 * its own classpath (the one {@code new BitmapFont()} defaults to), since {@code assets/} is not on
 * the test classpath - it is smaller than the {@code arial.fnt} the game loads, so rows asserted
 * against it have to be longer than realistic ones to clear {@code getDisplayWidth()}'s floor.
 *
 * <p>{@code load} is overridden away because binding glyphs to texture regions needs a GL context,
 * and {@code draw} records rather than renders for the same reason.
 */
public class RecordingFont extends BitmapFont {

    private static final float FONT_SCALE = .0066f;

    public final List<String> drawnRows = new ArrayList<>();

    public RecordingFont() {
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
