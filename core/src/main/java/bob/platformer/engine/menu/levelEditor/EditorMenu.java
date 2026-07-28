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

    private EditorTool tool = EditorTool.NONE;
    private Solid currentSolid;
    private final Viewport viewport;

    public EditorMenu(Viewport viewport) {
        super(Input.Keys.F2);

        this.viewport = viewport;

        addOption(new MenuOption(() -> "Tool: " + tool.getDisplayName(), this::cycleTool));
    }

    @Override
    public void controls() {
        super.controls();

        // no default branch, so adding a tool to EditorTool is a compile error here rather than a
        // silently ignored mode
        switch (tool) {
            case POLYGON -> polygonControls();
            case DELETE -> deleteControls();
            case NONE -> { }
        }
    }

    private void cycleTool() {

        setTool(tool.next());
    }

    private void setTool(EditorTool next) {

        // in-progress state must not survive a tool switch - otherwise placing two vertices,
        // switching away and back, then placing a third silently continues the *old* polygon,
        // which is invisible in the UI
        discardInProgress();
        tool = next;
    }

    private void polygonControls() {

        if (Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            addVertexAtCursor();
        }
        if (Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)) {
            // discard the in-progress (possibly still empty) solid rather than
            // registering another empty placeholder solid
            discardInProgress();
        }
    }

    private void deleteControls() {
        // TODO P1-05: nearest-centroid pick, red highlight, destroy on left click
    }

    private void discardInProgress() {

        currentSolid = null;
    }

    private void addVertexAtCursor() {
        // only register a solid with Solids once it is actually going to have a vertex,
        // so an abandoned/never-started polygon never ends up as an empty solid
        if (currentSolid == null) {
            currentSolid = Solids.createSolid();
        }

        currentSolid.addVertex(cursorWorldPosition());
    }

    private Vector2 cursorWorldPosition() {
        // allocates a Vector2 per call: unproject mutates and returns its argument, so the
        // allocation is not avoidable without a scratch field. Do not add one - the tests mock
        // unproject to return a shared instance, and a scratch field would make that misleading.
        return viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()));
    }

}
