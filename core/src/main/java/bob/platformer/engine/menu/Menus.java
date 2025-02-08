package bob.platformer.engine.menu;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.viewport.Viewport;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Menus {
    // singleton containing all references to menus

    private static Menus INSTANCE;
    private static List<AbstractMenu> menus;
    private AbstractMenu selectedMenu;

    private Menus() {
        menus = new ArrayList<>();
    }



    public static Menus getInstance() {
        if (Objects.isNull(INSTANCE)) {
            INSTANCE = new Menus();
        }
        return INSTANCE;
    }

    public List<AbstractMenu> getSolids() {
        return menus;
    }

    public static void controls() {
        menus.forEach(AbstractMenu::controls);
    }

    public static void draw(Batch batch, Viewport viewport, ShapeRenderer shapeRenderer, BitmapFont font) {
        menus.forEach(menu -> menu.draw(batch, viewport, shapeRenderer, font));
    }

    public <T extends AbstractMenu> void addMenu(T menu) {
        menus.add(menu);
    }

}
