package bob.platformer.engine;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.Batch;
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

    private static Matrix4 captureMenuTextMatrix(Viewport hud, RecordingFont font) {
        Batch batch = mock(Batch.class);
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Main.drawHud(hud, shapeRenderer, batch, font);

        ArgumentCaptor<Matrix4> captor = ArgumentCaptor.forClass(Matrix4.class);
        verify(batch).setProjectionMatrix(captor.capture());
        return new Matrix4(captor.getValue());
    }
}
