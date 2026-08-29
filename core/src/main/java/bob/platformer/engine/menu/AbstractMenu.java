package bob.platformer.engine.menu;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.viewport.Viewport;

import java.util.ArrayList;
import java.util.List;

public abstract class AbstractMenu {

    private final int CONTROL_TOGGLE;

    private final int CONTROL_UP = Input.Keys.UP;
    private final int CONTROL_DOWN = Input.Keys.DOWN;
    private final int CONTROL_SELECT = Input.Keys.ENTER;

    private final float ROW_SPACING = .2f;
    private final float ROW_HEIGHT = .2f;

    private float x = .5f;
    private float y = .5f;

    private final List<MenuOption> menuOptions;
    private int optionPointer = 0;

    private String status = "";

    // Mutable and reused on purpose - measuring every row every frame would otherwise allocate a
    // layout per row. Menu rendering is single-threaded UI code, so sharing one is safe, but it is
    // deliberately per-instance rather than static.
    private final GlyphLayout layout = new GlyphLayout();

    public AbstractMenu(int controlToggle) {

        CONTROL_TOGGLE = controlToggle;
        menuOptions = new ArrayList<>();
        Menus.addMenu(this);
    }

    public void controls() {

        if (Gdx.input.isKeyJustPressed(CONTROL_TOGGLE)) {
            Menus.selectMenu(this);
            setStatus("");
        }

        if (Menus.isSelected(this)) {
            if (Gdx.input.isKeyJustPressed(CONTROL_UP)) {
                decrementOptionPointer();
            }

            if (Gdx.input.isKeyJustPressed(CONTROL_DOWN)) {
                incrementOptionPointer();
            }

            if (Gdx.input.isKeyJustPressed(CONTROL_SELECT)) {
                // The catch belongs here rather than in MenuOption.runAction(): this is the only
                // caller with somewhere to show the message, and a failing action must not take the
                // render loop - and with it the application - down.
                try {
                    getPointedOption().runAction();
                } catch (RuntimeException e) {
                    setStatus(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                    e.printStackTrace();
                }
            }
        }
    }

    // Split in two because a ShapeRenderer and a Batch cannot be interleaved: each one's begin()
    // binds its own shader and never restores the other's, so anything the Batch has queued flushes
    // with the shape shader still bound and comes out as untextured white boxes. Main brackets one
    // shape pass and one batch pass, and every menu contributes to each in turn.
    public void drawShapes(Viewport viewport, ShapeRenderer shapeRenderer, BitmapFont font) {

        if (Menus.isSelected(this)) {
            drawBackground(shapeRenderer, viewport, font);
        }
    }

    public void drawText(Batch batch, Viewport viewport, BitmapFont font) {

        if (Menus.isSelected(this)) {
            drawOptions(batch, viewport, font);
        }
    }

    public void drawWorldShapes(Viewport viewport, ShapeRenderer shapeRenderer, BitmapFont font) {}

    public void drawWorldText(Batch batch, Viewport viewport, BitmapFont font) {}

    private void drawBackground(ShapeRenderer shapeRenderer, Viewport viewport, BitmapFont font) {

        float viewHeight = viewport.getWorldHeight();
        float height = getDisplayHeight();
        float width = getDisplayWidth(font);

        shapeRenderer.setColor(new Color(1f, 1f, 1f, .5f));
        shapeRenderer.rect(x, viewHeight - y - height, width, height);
    }

    private void drawOptions(Batch batch, Viewport viewport, BitmapFont font) {

        float viewHeight = viewport.getWorldHeight();

        batch.setColor(new Color(0f, 0f, 0f, 1f));

        for (int i = 0; i < menuOptions.size(); i++) {
            float yPos = viewHeight - y - ((i + 1) * (ROW_SPACING + ROW_HEIGHT));
            font.draw(batch, menuOptions.get(i).displayText().get(), x + .5f, yPos);
            if (optionPointer == i) {
                font.draw(batch, "->", x + .1f, yPos);
            }
        }

        if (!status.isBlank()) {
            // Indented less than the options so it reads as a message rather than as an option the
            // pointer can never reach.
            float yPos = viewHeight - y - ((menuOptions.size() + 1) * (ROW_SPACING + ROW_HEIGHT));
            font.draw(batch, status, x + .1f, yPos);
        }
    }

    protected void setStatus(String status) {

        this.status = status == null ? "" : status;
    }

    public void addOption(MenuOption menuOption) {

        menuOptions.add(menuOption);
    }

    public MenuOption getPointedOption() {

        return menuOptions.get(optionPointer);
    }

    private void incrementOptionPointer() {

        optionPointer = Math.floorMod(optionPointer + 1, menuOptions.size());
    }

    private void decrementOptionPointer() {

        optionPointer = Math.floorMod(optionPointer - 1, menuOptions.size());
    }

    private float getDisplayHeight() {

        int rowCount = menuOptions.size() + (status.isBlank() ? 0 : 1);
        int spacingCount = rowCount + 2;
        return (rowCount * ROW_HEIGHT) + (spacingCount * ROW_SPACING);
    }

    /**
     * The font scale (.0066f) and the viewport ({@code ExtendViewport(12, 8)}) are such that
     * {@code layout.width} already comes back in world units, so no conversion is needed.
     */
    private float getDisplayWidth(BitmapFont font) {

        float widest = 0f;

        for (MenuOption option : menuOptions) {
            layout.setText(font, option.displayText().get());
            widest = Math.max(widest, layout.width);
        }

        if (!status.isBlank()) {
            layout.setText(font, status);
            widest = Math.max(widest, layout.width);
        }

        // .5f indent + .5f trailing pad, and a floor so short menus keep today's appearance.
        return Math.max(4f, widest + 1f);
    }

    public void doNothing() {}

}
