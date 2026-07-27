package bob.platformer.engine.menu.levelEditor;

import bob.platformer.engine.menu.AbstractMenu;
import bob.platformer.engine.menu.MenuOption;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;

public class EditorMenu extends AbstractMenu {

    private boolean placeSolidMode = false;
    private Solid currentSolid;
    private final Viewport viewport;

    public EditorMenu(Viewport viewport) {
        super(Input.Keys.F2);

        this.viewport = viewport;

        addOption(new MenuOption(() -> "Place solids: " + (placeSolidMode ? "True" : "False"),
            () -> placeSolidMode = !placeSolidMode));
    }

    @Override
    public void controls() {
        super.controls();

        if (placeSolidMode) {
            if (Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
                addVertexAtCursor();
            }
            if (Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)) {
                // discard the in-progress (possibly still empty) solid rather than
                // registering another empty placeholder solid
                currentSolid = null;
            }
        }
    }

    private void addVertexAtCursor() {
        // only register a solid with Solids once it is actually going to have a vertex,
        // so an abandoned/never-started polygon never ends up as an empty solid
        if (currentSolid == null) {
            currentSolid = Solids.createSolid();
        }

        Vector2 worldMousePosition = viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()));
        currentSolid.getBaseShape().addVertex(worldMousePosition);
    }

}
