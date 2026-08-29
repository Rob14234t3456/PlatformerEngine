package bob.platformer.engine.menu.debug;

import bob.platformer.engine.camera.PlayerCamera;
import bob.platformer.engine.menu.Menus;
import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DebuggerMenuTest extends AcceptanceTest {

    private Player player;

    @BeforeEach
    void setUpPlayer() {
        player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
    }

    private ExtendViewport cameraViewport;

    private PlayerCamera playerCamera() {
        cameraViewport = new ExtendViewport(12, 8);
        cameraViewport.update(1280, 720, true);
        return new PlayerCamera(cameraViewport);
    }

    @Test
    void bringPlayerToCursorSnapsTheCameraToTheTeleportedPlayer() {
        Viewport viewport = mock(Viewport.class);
        when(viewport.unproject(any(Vector2.class))).thenAnswer(invocation -> {
            Vector2 screenCoords = invocation.getArgument(0);
            return screenCoords.set(12.5f, 14.5f);
        });

        DebuggerMenu debuggerMenu = new DebuggerMenu(viewport, playerCamera());
        cameraViewport.getCamera().position.set(0f, 0f, 0f);
        cameraViewport.getCamera().update();

        Menus.selectMenu(debuggerMenu);
        when(Gdx.input.isKeyJustPressed(Input.Keys.DOWN)).thenReturn(true);
        debuggerMenu.controls();
        debuggerMenu.controls();
        debuggerMenu.getPointedOption().runAction();

        assertThat(cameraViewport.getCamera().position.x).isCloseTo(12.5f, offset(0.0001f));
        assertThat(cameraViewport.getCamera().position.y)
            .isCloseTo(14.5f + PlayerCamera.VERTICAL_BIAS, offset(0.0001f));
    }

    @Test
    void bringPlayerToCursorMovesPlayerToUnprojectedWorldPosition() {
        Viewport viewport = mock(Viewport.class);
        when(Gdx.input.getX()).thenReturn(100);
        when(Gdx.input.getY()).thenReturn(200);
        when(viewport.unproject(any(Vector2.class))).thenAnswer(invocation -> {
            Vector2 screenCoords = invocation.getArgument(0);
            return screenCoords.set(12.5f, 14.5f);
        });

        DebuggerMenu debuggerMenu = new DebuggerMenu(viewport, playerCamera());
        Menus.selectMenu(debuggerMenu);

        when(Gdx.input.isKeyJustPressed(Input.Keys.DOWN)).thenReturn(true);
        debuggerMenu.controls();
        debuggerMenu.controls();

        assertThat(debuggerMenu.getPointedOption().displayText().get()).isEqualTo("Bring player to cursor");

        debuggerMenu.getPointedOption().runAction();

        assertThat(player.getX()).isCloseTo(12.5f, offset(0.0001f));
        assertThat(player.getY()).isCloseTo(14.5f, offset(0.0001f));
    }

    private String rowStartingWith(DebuggerMenu menu, String prefix) {
        Menus.selectMenu(menu);
        when(Gdx.input.isKeyJustPressed(Input.Keys.DOWN)).thenReturn(true);
        for (int i = 0; i < 20; i++) {
            String text = menu.getPointedOption().displayText().get();
            if (text.startsWith(prefix)) {
                return text;
            }
            menu.controls();
        }
        throw new AssertionError("no row starting with " + prefix);
    }

    @Test
    void cameraRowsRenderCurrentCameraValues() {
        Viewport viewport = mock(Viewport.class);
        PlayerCamera camera = playerCamera();
        cameraViewport.getCamera().position.set(3.5f, 4.25f, 0f);
        cameraViewport.getCamera().update();

        DebuggerMenu menu = new DebuggerMenu(viewport, camera);

        assertThat(rowStartingWith(menu, "Camera:")).isEqualTo("Camera: 3.50, 4.25");
        assertThat(rowStartingWith(menu, "Zoom:")).isEqualTo("Zoom: 1.00");
        assertThat(rowStartingWith(menu, "Focus:")).isEqualTo("Focus: 0.00, 0.00");
        assertThat(rowStartingWith(menu, "Free-look:")).isEqualTo("Free-look: off");
    }

    @Test
    void deadzoneOverlayRowTogglesTheFlag() {
        Viewport viewport = mock(Viewport.class);
        PlayerCamera camera = playerCamera();
        DebuggerMenu menu = new DebuggerMenu(viewport, camera);

        assertThat(camera.isDeadzoneOverlayEnabled()).isFalse();
        assertThat(rowStartingWith(menu, "Deadzone overlay:")).isEqualTo("Deadzone overlay: off");

        Menus.selectMenu(menu);
        when(Gdx.input.isKeyJustPressed(Input.Keys.DOWN)).thenReturn(true);
        for (int i = 0; i < 20 && !menu.getPointedOption().displayText().get().startsWith("Deadzone overlay:"); i++) {
            menu.controls();
        }
        menu.getPointedOption().runAction();

        assertThat(camera.isDeadzoneOverlayEnabled()).isTrue();
        assertThat(menu.getPointedOption().displayText().get()).isEqualTo("Deadzone overlay: on");
    }

    @Test
    void constructingMenuWiresFakeBackedPlayerInstance() {
        Viewport viewport = mock(Viewport.class);

        DebuggerMenu debuggerMenu = new DebuggerMenu(viewport, playerCamera());

        assertThat(debuggerMenu.getPointedOption().displayText().get()).startsWith("Player x:");
    }

}
