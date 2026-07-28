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
    void toolDefaultsToNoneAndOnePressActivatesThePolygonTool() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);

        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(true);
        when(viewport.unproject(any(Vector2.class))).thenReturn(new Vector2(3f, 4f));

        assertThat(editorMenu.getPointedOption().displayText().get()).isEqualTo("Tool: None");
        editorMenu.controls();
        assertThat(Solids.getInstance().getSolids()).isEmpty();

        editorMenu.getPointedOption().runAction();
        assertThat(editorMenu.getPointedOption().displayText().get()).isEqualTo("Tool: Polygon");
        editorMenu.controls();

        assertThat(Solids.getInstance().getSolids()).hasSize(1);
    }

    @Test
    void toolCycleWrapsNoneToPolygonToDeleteToNone() {
        EditorMenu editorMenu = new EditorMenu(mock(Viewport.class));

        assertThat(editorMenu.getPointedOption().displayText().get()).isEqualTo("Tool: None");

        editorMenu.getPointedOption().runAction();
        assertThat(editorMenu.getPointedOption().displayText().get()).isEqualTo("Tool: Polygon");

        editorMenu.getPointedOption().runAction();
        assertThat(editorMenu.getPointedOption().displayText().get()).isEqualTo("Tool: Delete");

        editorMenu.getPointedOption().runAction();
        assertThat(editorMenu.getPointedOption().displayText().get()).isEqualTo("Tool: None");
    }

    @Test
    void leftClickWithNoToolActiveDoesNothing() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);

        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(true);
        when(viewport.unproject(any(Vector2.class))).thenReturn(new Vector2(3f, 4f));

        editorMenu.controls();

        assertThat(Solids.getInstance().getSolids()).isEmpty();
    }

    @Test
    void switchingToolsDiscardsTheInProgressPolygon() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();

        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(true);
        Vector2 placedPosition = new Vector2(1f, 1f);
        when(viewport.unproject(any(Vector2.class))).thenReturn(placedPosition);
        editorMenu.controls();
        editorMenu.controls();

        // POLYGON -> DELETE -> NONE -> POLYGON: the round trip must not resume the old polygon
        editorMenu.getPointedOption().runAction();
        editorMenu.getPointedOption().runAction();
        editorMenu.getPointedOption().runAction();

        Vector2 afterSwitchPosition = new Vector2(9f, 9f);
        when(viewport.unproject(any(Vector2.class))).thenReturn(afterSwitchPosition);
        editorMenu.controls();

        List<Solid> solids = Solids.getInstance().getSolids();
        assertThat(solids).hasSize(2);
        assertThat(solids.get(0).getBaseVertices()).containsExactly(placedPosition, placedPosition);
        assertThat(solids.get(1).getBaseVertices()).containsExactly(afterSwitchPosition);
    }

    @Test
    void leftClickWithThePolygonToolAddsAVertexAtTheUnprojectedWorldPosition() {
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
        assertThat(solids.get(solids.size() - 1).getBaseVertices()).containsExactly(worldPosition);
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
        assertThat(secondSolid.getBaseVertices()).containsExactly(secondPosition);
    }

}
