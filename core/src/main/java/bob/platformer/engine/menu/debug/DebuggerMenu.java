package bob.platformer.engine.menu.debug;

import bob.platformer.engine.menu.AbstractMenu;
import bob.platformer.engine.menu.MenuOption;
import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;

public class DebuggerMenu extends AbstractMenu {

    private Viewport viewport;

    public DebuggerMenu(Viewport viewport) {
        super(Input.Keys.F1);

        this.viewport = viewport;

        Player player = Player.getInstance();

        addOption(new MenuOption(() -> "Player x:" + (player.getX()), this::doNothing));
        addOption(new MenuOption(() -> "Player y:" + (player.getY()), this::doNothing));
        addOption(new MenuOption(() -> "Bring player to cursor", this::bringPlayerToCursor));
    }

    private void bringPlayerToCursor() {
        Vector2 worldMousePosition = viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()));
        Player.getInstance().setPosition(worldMousePosition.x, worldMousePosition.y);
    }

}
