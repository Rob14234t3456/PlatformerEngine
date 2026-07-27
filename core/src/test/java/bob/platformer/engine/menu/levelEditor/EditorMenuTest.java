package bob.platformer.engine.menu.levelEditor;

import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EditorMenuTest extends AcceptanceTest {

    @Test
    void constructingDoesNotEagerlyRegisterAnEmptySolid() {
        // pins code-review-report.md bug #1's root cause: no Solid should be added to the registry until a vertex is actually placed
        Viewport viewport = mock(Viewport.class);

        new EditorMenu(viewport);

        assertThat(Solids.getInstance().getSolids()).isEmpty();
    }

    @Test
    void placeSolidsToggleOptionDefaultsToOffAndFlipsOnClick() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);

        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(true);
        when(viewport.unproject(any(Vector2.class))).thenReturn(new Vector2(3f, 4f));

        editorMenu.controls();
        assertThat(Solids.getInstance().getSolids()).isEmpty();

        editorMenu.getPointedOption().runAction();
        editorMenu.controls();

        assertThat(Solids.getInstance().getSolids()).hasSize(1);
    }

    @Test
    void leftClickInPlaceModeAddsAVertexAtTheUnprojectedWorldPosition() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();

        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(true);
        when(Gdx.input.getX()).thenReturn(100);
        when(Gdx.input.getY()).thenReturn(200);
        Vector2 worldPosition = new Vector2(3f, 4f);
        when(viewport.unproject(any(Vector2.class))).thenReturn(worldPosition);

        editorMenu.controls();

        List<Solid> solids = Solids.getInstance().getSolids();
        assertThat(solids).hasSize(1);
        assertThat(solids.get(solids.size() - 1).getBaseShape().getVertices()).containsExactly(worldPosition);
    }

    @Test
    void rightClickDiscardsTheCurrentSolidSoTheNextVertexStartsANewOne() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();

        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(true);
        Vector2 firstPosition = new Vector2(1f, 1f);
        when(viewport.unproject(any(Vector2.class))).thenReturn(firstPosition);
        editorMenu.controls();

        Solid firstSolid = Solids.getInstance().getSolids().get(0);

        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(false);
        when(Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)).thenReturn(true);
        editorMenu.controls();

        when(Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)).thenReturn(false);
        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(true);
        Vector2 secondPosition = new Vector2(9f, 9f);
        when(viewport.unproject(any(Vector2.class))).thenReturn(secondPosition);
        editorMenu.controls();

        List<Solid> solids = Solids.getInstance().getSolids();
        assertThat(solids).hasSize(2);
        Solid secondSolid = solids.get(1);
        assertThat(secondSolid).isNotSameAs(firstSolid);
        assertThat(secondSolid.getBaseShape().getVertices()).containsExactly(secondPosition);
    }

}
