package bob.platformer.engine.menu.levelEditor;

import bob.platformer.engine.menu.Menus;
import bob.platformer.engine.objects.particles.Particle;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.RecordingFont;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EditorMenuTest extends AcceptanceTest {

    private static final float DELTA = 0.1f;

    private void syncSolids() {
        PhysicsWorld.getInstance().syncSolids(Solids.getInstance().getSolids());
    }

    private void step() {
        PhysicsWorld.getInstance().step(DELTA);
    }

    /** Cycles Tool: None -> Polygon -> Delete, discarding any in-progress polygon along the way. */
    private static void activateDeleteTool(EditorMenu editorMenu) {
        editorMenu.getPointedOption().runAction();
        editorMenu.getPointedOption().runAction();
    }

    private static void clickAt(Viewport viewport, EditorMenu editorMenu, Vector2 worldPosition) {
        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(true);
        when(viewport.unproject(any(Vector2.class))).thenReturn(worldPosition);
        editorMenu.controls();
        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(false);
    }

    private static String status(EditorMenu editorMenu) {
        Menus.selectMenu(editorMenu);
        Viewport drawViewport = mock(Viewport.class);
        when(drawViewport.getWorldHeight()).thenReturn(10f);
        RecordingFont font = new RecordingFont();
        editorMenu.draw(mock(Batch.class), drawViewport, mock(ShapeRenderer.class), font);
        // the status row is the last one drawn, after every option and its pointer arrow
        return font.drawnRows.get(font.drawnRows.size() - 1);
    }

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

    @Test
    void deleteToolRemovesOnlyTheSolidNearestTheCursorAndKeepsTheOthersInOrder() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        activateDeleteTool(editorMenu);

        Solid left = Solids.createSolid();
        left.addVertex(new Vector2(-3f, 0f));
        Solid middle = Solids.createSolid();
        middle.addVertex(new Vector2(0f, 0f));
        Solid right = Solids.createSolid();
        right.addVertex(new Vector2(3f, 0f));

        clickAt(viewport, editorMenu, new Vector2(0.1f, 0f));

        assertThat(Solids.getInstance().getSolids()).containsExactly(left, right);
    }

    @Test
    void deletePicksByVertexMeanNotBoundingBoxCentreOrFirstVertex() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        activateDeleteTool(editorMenu);

        // vertex mean is (2, 0): four vertices at the origin plus one at (10, 0). The bounding-box
        // centre would be (5, 0) and the first vertex is (0, 0) - both different from the mean, so
        // a "simplified" pick using either would fail this test.
        Solid skewed = Solids.createSolid();
        skewed.addVertex(new Vector2(0f, 0f));
        skewed.addVertex(new Vector2(0f, 0f));
        skewed.addVertex(new Vector2(0f, 0f));
        skewed.addVertex(new Vector2(0f, 0f));
        skewed.addVertex(new Vector2(10f, 0f));

        clickAt(viewport, editorMenu, new Vector2(2f, 0f));

        assertThat(Solids.getInstance().getSolids()).isEmpty();
    }

    @Test
    void aSolidJustInsideMaxPickDistanceIsDeletableAndOneJustOutsideIsNot() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        activateDeleteTool(editorMenu);

        Solid inRange = Solids.createSolid();
        inRange.addVertex(new Vector2(9.9f, 0f));
        Solid outOfRange = Solids.createSolid();
        outOfRange.addVertex(new Vector2(10.1f, 0f));

        clickAt(viewport, editorMenu, new Vector2(0f, 0f));

        // outOfRange is now the nearest remaining solid, but it must still be unreachable
        assertThat(Solids.getInstance().getSolids()).containsExactly(outOfRange);
        clickAt(viewport, editorMenu, new Vector2(0f, 0f));
        assertThat(Solids.getInstance().getSolids()).containsExactly(outOfRange);
    }

    @Test
    void clickingWhenEveryVisibleSolidIsBeyondMaxPickDistanceIsANoOpWithStatus() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        activateDeleteTool(editorMenu);

        Solid farAway = Solids.createSolid();
        farAway.addVertex(new Vector2(50f, 50f));

        clickAt(viewport, editorMenu, new Vector2(0f, 0f));

        assertThat(Solids.getInstance().getSolids()).containsExactly(farAway);
        assertThat(status(editorMenu)).isEqualTo("nothing near the cursor - nothing deleted");
    }

    @Test
    void clickingWithAnEmptyLevelDoesNotThrowAndReportsNothingToDelete() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        activateDeleteTool(editorMenu);

        assertThatCode(() -> clickAt(viewport, editorMenu, new Vector2(0f, 0f)))
                .doesNotThrowAnyException();

        assertThat(Solids.getInstance().getSolids()).isEmpty();
        assertThat(status(editorMenu)).isEqualTo("nothing to delete");
    }

    @Test
    void aSuccessfulDeleteReportsDeletedNoUndo() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        activateDeleteTool(editorMenu);

        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));

        clickAt(viewport, editorMenu, new Vector2(0f, 0f));

        assertThat(status(editorMenu)).isEqualTo("deleted - no undo");
    }

    @Test
    void aZeroVertexSolidIsSkippedRatherThanBecomingTheTargetOrThrowing() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        activateDeleteTool(editorMenu);

        Solid empty = Solids.createSolid();   // no vertices - abandoned in-progress polygon, pre-P1-08
        Solid real = Solids.createSolid();
        real.addVertex(new Vector2(0f, 0f));

        assertThatCode(() -> clickAt(viewport, editorMenu, new Vector2(0f, 0f)))
                .doesNotThrowAnyException();

        assertThat(Solids.getInstance().getSolids()).containsExactly(empty);
    }

    @Test
    void deletingTheSolidUnderAParticleLeavesItAirborneRatherThanThrowing() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        activateDeleteTool(editorMenu);

        Solid floor = Solids.createSolid();
        floor.addVertex(new Vector2(-5f, -0.5f));
        floor.addVertex(new Vector2(5f, -0.5f));
        floor.addVertex(new Vector2(5f, -3f));
        floor.addVertex(new Vector2(-5f, -3f));
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.setVelocity(0f, -1f);
        step();
        assertThat(particle.getContactSolid()).isSameAs(floor);

        clickAt(viewport, editorMenu, new Vector2(0f, -1.75f));
        syncSolids();

        assertThatCode(particle::getContactSolid).doesNotThrowAnyException();
        assertThat(particle.getContactSolid()).isNull();
    }

    @Test
    void switchingAwayFromDeleteClearsTheHighlight() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        activateDeleteTool(editorMenu);

        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        when(viewport.unproject(any(Vector2.class))).thenReturn(new Vector2(0f, 0f));
        editorMenu.controls();   // no click - just establishes a highlighted target

        // DELETE -> NONE: the highlight must not linger past the tool switch
        editorMenu.getPointedOption().runAction();

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        Viewport drawViewport = mock(Viewport.class);
        when(drawViewport.getWorldHeight()).thenReturn(10f);
        editorMenu.draw(mock(Batch.class), drawViewport, shapeRenderer, new RecordingFont());

        verify(shapeRenderer, never()).line(any(Vector2.class), any(Vector2.class));
        verify(shapeRenderer, never()).line(anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

}
