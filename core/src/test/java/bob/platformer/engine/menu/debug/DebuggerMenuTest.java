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
            return screenCoords.set(12.5f, 34.5f);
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
            .isCloseTo(34.5f + PlayerCamera.VERTICAL_BIAS, offset(0.0001f));
    }

    @Test
    void bringPlayerToCursorMovesPlayerToUnprojectedWorldPosition() {
        Viewport viewport = mock(Viewport.class);
        when(Gdx.input.getX()).thenReturn(100);
        when(Gdx.input.getY()).thenReturn(200);
        when(viewport.unproject(any(Vector2.class))).thenAnswer(invocation -> {
            Vector2 screenCoords = invocation.getArgument(0);
            return screenCoords.set(12.5f, 34.5f);
        });

        DebuggerMenu debuggerMenu = new DebuggerMenu(viewport, playerCamera());
        Menus.selectMenu(debuggerMenu);

        when(Gdx.input.isKeyJustPressed(Input.Keys.DOWN)).thenReturn(true);
        debuggerMenu.controls();
        debuggerMenu.controls();

        assertThat(debuggerMenu.getPointedOption().displayText().get()).isEqualTo("Bring player to cursor");

        debuggerMenu.getPointedOption().runAction();

        assertThat(player.getX()).isCloseTo(12.5f, offset(0.0001f));
        assertThat(player.getY()).isCloseTo(34.5f, offset(0.0001f));
    }

    @Test
    void constructingMenuWiresFakeBackedPlayerInstance() {
        Viewport viewport = mock(Viewport.class);

        DebuggerMenu debuggerMenu = new DebuggerMenu(viewport, playerCamera());

        assertThat(debuggerMenu.getPointedOption().displayText().get()).startsWith("Player x:");
    }

}
