package bob.platformer.engine.menu;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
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

    private boolean menuToggle = false;
    private final List<MenuOption> menuOptions;
    private int optionPointer = 0;

    public AbstractMenu(int controlToggle) {
        CONTROL_TOGGLE = controlToggle;
        menuOptions = new ArrayList<>();
        Menus.getInstance().addMenu(this);
    }

    public void controls() {
        if (Gdx.input.isKeyJustPressed(CONTROL_TOGGLE)) {
            menuToggle = !menuToggle;
        }

        if (menuToggle) {
            if (Gdx.input.isKeyJustPressed(CONTROL_UP)) {
                decrementOptionPointer();
            }

            if (Gdx.input.isKeyJustPressed(CONTROL_DOWN)) {
                incrementOptionPointer();
            }

            if (Gdx.input.isKeyJustPressed(CONTROL_SELECT)) {
                getPointedOption().getClickAction().run();
            }
        }
    }

    public void draw(Batch batch, Viewport viewport, ShapeRenderer shapeRenderer, BitmapFont font) {
        if (menuToggle) {
            drawBackground(shapeRenderer, viewport);
            drawOptions(batch, viewport, font);
        }
    }

    private void drawBackground(ShapeRenderer shapeRenderer, Viewport viewport) {
        float viewHeight = viewport.getWorldHeight();
        float height = getDisplayHeight();
        float width = getDisplayWidth();

        shapeRenderer.setColor(new Color(1f, 1f, 1f, .5f));
        shapeRenderer.rect(x, viewHeight - y - height, width, height);
    }

    private void drawOptions(Batch batch, Viewport viewport, BitmapFont font) {
        float viewHeight = viewport.getWorldHeight();

        batch.setColor(new Color(0f, 0f, 0f, 1f));
        for (int i = 0; i < menuOptions.size(); i++) {
            float yPos = viewHeight - y - ((i + 1) * (ROW_SPACING + ROW_HEIGHT));
            font.draw(batch, menuOptions.get(i).getDisplayText(), x + .5f, yPos);
            if (optionPointer == i) {
                font.draw(batch, "->", x + .1f, yPos);
            }
        }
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
        int rowCount = menuOptions.size();
        int spacingCount = rowCount + 2;
        return (rowCount * ROW_HEIGHT) + (spacingCount * ROW_SPACING);
    }

    private float getDisplayWidth() {
        return 4f;
    }

    public void doNothing() {}

}
