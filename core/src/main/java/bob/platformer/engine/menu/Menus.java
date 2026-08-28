package bob.platformer.engine.menu;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.viewport.Viewport;

import java.util.ArrayList;
import java.util.List;

public class Menus {

    public static final int CONTROL_CLOSE_MENU = Input.Keys.ESCAPE;
    private static final List<AbstractMenu> menus = new ArrayList<>();
    private static AbstractMenu selectedMenu;

    public static void selectMenu(AbstractMenu menu) {
        selectedMenu = menu;
    }

    public static boolean isSelected(AbstractMenu menu) {
        return selectedMenu == menu;
    }

    public static AbstractMenu selected() {
        return selectedMenu;
    }

    public static boolean isAnySelected() {
        return selectedMenu != null;
    }

    public static void controls() {
        if (Gdx.input.isKeyJustPressed(CONTROL_CLOSE_MENU)) {
            selectedMenu = null;
        }

        menus.forEach(AbstractMenu::controls);
    }

    public static void drawShapes(Viewport viewport, ShapeRenderer shapeRenderer, BitmapFont font) {
        menus.forEach(menu -> menu.drawShapes(viewport, shapeRenderer, font));
    }

    public static void drawText(Batch batch, Viewport viewport, BitmapFont font) {
        menus.forEach(menu -> menu.drawText(batch, viewport, font));
    }

    public static void drawWorldShapes(Viewport viewport, ShapeRenderer shapeRenderer, BitmapFont font) {
        menus.forEach(menu -> menu.drawWorldShapes(viewport, shapeRenderer, font));
    }

    public static void drawWorldText(Batch batch, Viewport viewport, BitmapFont font) {
        menus.forEach(menu -> menu.drawWorldText(batch, viewport, font));
    }

    public static <T extends AbstractMenu> void addMenu(T menu) {
        menus.add(menu);
    }

    public static void clearMenus() {
        menus.clear();
        selectedMenu = null;
    }

}
