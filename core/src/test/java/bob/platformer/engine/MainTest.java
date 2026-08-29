package bob.platformer.engine;

import bob.platformer.engine.camera.PlayerCamera;
import bob.platformer.engine.menu.AbstractMenu;
import bob.platformer.engine.menu.Menus;
import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import testsupport.AcceptanceTest;
import testsupport.RecordingFont;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MainTest extends AcceptanceTest {

    @Test
    void menuTextProjectionIsUnaffectedByWorldCameraPositionAndZoom() {
        Gdx.gl = mock(GL20.class);

        Viewport world = new ExtendViewport(12, 8);
        Viewport hud = new ExtendViewport(12, 8);
        world.update(1280, 720, true);
        hud.update(1280, 720, true);

        RecordingFont font = new RecordingFont();

        Matrix4 identityCase = captureMenuTextMatrix(hud, font);

        world.getCamera().position.set(137f, -42f, 0f);
        ((OrthographicCamera) world.getCamera()).zoom = 2.75f;
        world.getCamera().update();

        Matrix4 movedCase = captureMenuTextMatrix(hud, font);

        assertThat(movedCase.getValues()).containsExactly(identityCase.getValues());
    }

    @Test
    void worldHooksAreHandedTheWorldViewportAndHudHooksTheHudViewport() {
        Gdx.gl = mock(GL20.class);

        Viewport world = new ExtendViewport(12, 8);
        Viewport hud = new ExtendViewport(12, 8);
        world.update(1280, 720, true);
        hud.update(1280, 720, true);

        RecordingMenu menu = new RecordingMenu();
        Menus.selectMenu(menu);

        Main.drawWorld(world, mock(ShapeRenderer.class), mock(ShapeRenderer.class), mock(Batch.class),
                new RecordingFont(), mock(PlayerCamera.class), mock(Player.class));
        Main.drawHud(hud, mock(ShapeRenderer.class), mock(Batch.class), new RecordingFont());

        assertThat(menu.worldShapesViewport).isSameAs(world);
        assertThat(menu.worldTextViewport).isSameAs(world);
        assertThat(menu.shapesViewport).isSameAs(hud);
        assertThat(menu.textViewport).isSameAs(hud);
    }

    @Test
    void theWorldPassesAreNotSplitByTheMenuHooks() {
        Gdx.gl = mock(GL20.class);

        Viewport world = new ExtendViewport(12, 8);
        world.update(1280, 720, true);

        new RecordingMenu();

        ShapeRenderer fillShapeRenderer = mock(ShapeRenderer.class);
        ShapeRenderer lineShapeRenderer = mock(ShapeRenderer.class);
        Batch batch = mock(Batch.class);

        Main.drawWorld(world, fillShapeRenderer, lineShapeRenderer, batch, new RecordingFont(),
                mock(PlayerCamera.class), mock(Player.class));

        verify(fillShapeRenderer).begin(ShapeRenderer.ShapeType.Filled);
        verify(fillShapeRenderer).end();
        verify(lineShapeRenderer).begin(ShapeRenderer.ShapeType.Line);
        verify(lineShapeRenderer).end();
        verify(batch).begin();
        verify(batch).end();
    }

    @Test
    void worldMenuShapesAreDrawnUnderTheWorldCameraProjection() {
        Gdx.gl = mock(GL20.class);

        Viewport world = new ExtendViewport(12, 8);
        world.update(1280, 720, true);

        Matrix4 identityCase = captureWorldShapeMatrix(world);

        world.getCamera().position.set(137f, -42f, 0f);
        ((OrthographicCamera) world.getCamera()).zoom = 2.75f;
        world.getCamera().update();

        Matrix4 movedCase = captureWorldShapeMatrix(world);

        assertThat(movedCase.getValues()).isNotEqualTo(identityCase.getValues());
        assertThat(movedCase.getValues()).containsExactly(world.getCamera().combined.getValues());
    }

    private static Matrix4 captureWorldShapeMatrix(Viewport world) {
        ShapeRenderer lineShapeRenderer = mock(ShapeRenderer.class);

        Main.drawWorld(world, mock(ShapeRenderer.class), lineShapeRenderer, mock(Batch.class),
                new RecordingFont(), mock(PlayerCamera.class), mock(Player.class));

        ArgumentCaptor<Matrix4> captor = ArgumentCaptor.forClass(Matrix4.class);
        verify(lineShapeRenderer).setProjectionMatrix(captor.capture());
        return new Matrix4(captor.getValue());
    }

    private static final class RecordingMenu extends AbstractMenu {

        private Viewport shapesViewport;
        private Viewport textViewport;
        private Viewport worldShapesViewport;
        private Viewport worldTextViewport;

        private RecordingMenu() {
            super(Input.Keys.F12);
        }

        @Override
        public void drawShapes(Viewport viewport, ShapeRenderer shapeRenderer, BitmapFont font) {
            shapesViewport = viewport;
        }

        @Override
        public void drawText(Batch batch, Viewport viewport, BitmapFont font) {
            textViewport = viewport;
        }

        @Override
        public void drawWorldShapes(Viewport viewport, ShapeRenderer shapeRenderer, BitmapFont font) {
            worldShapesViewport = viewport;
        }

        @Override
        public void drawWorldText(Batch batch, Viewport viewport, BitmapFont font) {
            worldTextViewport = viewport;
        }
    }

    private static Matrix4 captureMenuTextMatrix(Viewport hud, RecordingFont font) {
        Batch batch = mock(Batch.class);
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Main.drawHud(hud, shapeRenderer, batch, font);

        ArgumentCaptor<Matrix4> captor = ArgumentCaptor.forClass(Matrix4.class);
        verify(batch).setProjectionMatrix(captor.capture());
        return new Matrix4(captor.getValue());
    }
}
