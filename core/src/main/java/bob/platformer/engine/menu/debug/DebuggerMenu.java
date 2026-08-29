package bob.platformer.engine.menu.debug;

import bob.platformer.engine.camera.PlayerCamera;
import bob.platformer.engine.menu.AbstractMenu;
import bob.platformer.engine.menu.MenuOption;
import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;

import java.util.zip.Deflater;

public class DebuggerMenu extends AbstractMenu {

    private final Viewport viewport;

    private final Player player;

    private final PlayerCamera playerCamera;

    public DebuggerMenu(Viewport viewport, PlayerCamera playerCamera) {

        super(Input.Keys.F1);

        player = Player.getInstance();

        this.viewport = viewport;
        this.playerCamera = playerCamera;

        addOption(new MenuOption(() -> "Player x:" + (player.getX()), this::doNothing));
        addOption(new MenuOption(() -> "Player y:" + (player.getY()), this::doNothing));
        addOption(new MenuOption(() -> "Bring player to cursor", this::bringPlayerToCursor));
        addOption(new MenuOption(() -> "Screenshot", this::screenshot));
        addOption(new MenuOption(
                () -> "Wireframe: " + (Solids.isWireframeEnabled() ? "on" : "off"),
                this::toggleWireframe));
        addOption(new MenuOption(
                () -> String.format("Camera: %.2f, %.2f", playerCamera.getX(), playerCamera.getY()),
                this::doNothing));
        addOption(new MenuOption(
                () -> String.format("Zoom: %.2f", playerCamera.getZoom()),
                this::doNothing));
        addOption(new MenuOption(
                () -> String.format("Focus: %.2f, %.2f", playerCamera.getFocus().x, playerCamera.getFocus().y),
                this::doNothing));
        addOption(new MenuOption(
                () -> "Free-look: " + (playerCamera.isFreeLookActive() ? "on" : "off"),
                this::doNothing));
        addOption(new MenuOption(
                () -> "Deadzone overlay: " + (playerCamera.isDeadzoneOverlayEnabled() ? "on" : "off"),
                this::toggleDeadzoneOverlay));
    }

    private void toggleDeadzoneOverlay() {
        playerCamera.toggleDeadzoneOverlay();
    }

    private void toggleWireframe() {
        Solids.setWireframeEnabled(!Solids.isWireframeEnabled());
    }

    private void bringPlayerToCursor() {

        Vector2 worldMousePosition = viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()));
        player.setPosition(worldMousePosition.x, worldMousePosition.y);
        playerCamera.snapToTarget();
    }

    private void screenshot() {
        Pixmap pixmap = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        PixmapIO.writePNG(Gdx.files.external("screenshots/screenshot1.png"), pixmap, Deflater.DEFAULT_COMPRESSION, true);
        pixmap.dispose();
    }
}
