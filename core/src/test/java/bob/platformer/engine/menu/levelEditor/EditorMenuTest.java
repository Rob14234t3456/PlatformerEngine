package bob.platformer.engine.menu.levelEditor;

import bob.platformer.engine.menu.Menus;
import bob.platformer.engine.objects.particles.Particle;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.MenuRendering;
import testsupport.RecordingFont;
import util.geometry.Line2;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
        RecordingFont font = new RecordingFont();
        MenuRendering.draw(editorMenu, mock(ShapeRenderer.class), font);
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
        inRange.addVertex(new Vector2(1.9f, 0f));
        Solid outOfRange = Solids.createSolid();
        outOfRange.addVertex(new Vector2(2.1f, 0f));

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

    /**
     * Half-width of a vertex marker's cross, mirroring EditorMenu.CROSS. Deliberately duplicated
     * rather than exposed: the marker's size is a visual decision, so changing it should be a
     * deliberate edit here too, not something a test silently follows.
     */
    private static final float CROSS = .08f;

    private static void draw(EditorMenu editorMenu, ShapeRenderer shapeRenderer) {
        MenuRendering.draw(editorMenu, shapeRenderer, new RecordingFont());
    }

    @Test
    void previewSegmentsAreEmptyWhenNothingHasBeenPlaced() {
        List<Line2> segments = EditorMenu.previewSegments(List.of(), new Vector2(1f, 3f));

        assertThat(segments).isEmpty();
    }

    @Test
    void previewSegmentsForOneVertexIsJustTheLineToTheCursor() {
        // with one vertex the closing line would be the aiming line reversed, so there is only one
        Vector2 v0 = new Vector2(0f, 0f);
        Vector2 cursor = new Vector2(1f, 3f);

        List<Line2> segments = EditorMenu.previewSegments(List.of(v0), cursor);

        assertThat(segments).hasSize(1);
        assertThat(segments.get(0).vector1).isSameAs(v0);
        assertThat(segments.get(0).vector2).isSameAs(cursor);
    }

    @Test
    void previewSegmentsForThreeVerticesAreTheAimingLineAndTheClosingLine() {
        Vector2 v0 = new Vector2(0f, 0f);
        Vector2 v1 = new Vector2(2f, 0f);
        Vector2 v2 = new Vector2(2f, 2f);
        Vector2 cursor = new Vector2(1f, 3f);

        List<Line2> segments = EditorMenu.previewSegments(List.of(v0, v1, v2), cursor);

        assertThat(segments).hasSize(2);
        assertThat(segments.get(0).vector1).isSameAs(v2);
        assertThat(segments.get(0).vector2).isSameAs(cursor);
        assertThat(segments.get(1).vector1).isSameAs(cursor);
        assertThat(segments.get(1).vector2).isSameAs(v0);
    }

    @Test
    void noPreviewIsDrawnBeforeTheFirstVertexIsPlaced() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        when(viewport.unproject(any(Vector2.class))).thenReturn(new Vector2(1f, 3f));
        editorMenu.controls();   // cursor moves, but nothing has been placed to rubber-band from

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        draw(editorMenu, shapeRenderer);

        verify(shapeRenderer, never()).line(any(Vector2.class), any(Vector2.class));
        verify(shapeRenderer, never()).line(anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

    @Test
    void noPreviewIsDrawnOnceTheToolIsNoLongerPolygon() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON
        clickAt(viewport, editorMenu, new Vector2(0f, 0f));
        clickAt(viewport, editorMenu, new Vector2(2f, 0f));

        // POLYGON -> DELETE, with the cursor far from the polygon left behind, so nothing is
        // highlighted either: any line drawn here would be a lingering polygon preview
        editorMenu.getPointedOption().runAction();
        when(viewport.unproject(any(Vector2.class))).thenReturn(new Vector2(50f, 50f));
        editorMenu.controls();

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        draw(editorMenu, shapeRenderer);

        verify(shapeRenderer, never()).line(any(Vector2.class), any(Vector2.class));
        verify(shapeRenderer, never()).line(anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

    @Test
    void theAimingAndClosingLinesFollowTheCursorOnceTwoVerticesArePlaced() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON
        clickAt(viewport, editorMenu, new Vector2(0f, 0f));
        clickAt(viewport, editorMenu, new Vector2(2f, 0f));

        // move the cursor without clicking - one unproject per controls() frame
        when(viewport.unproject(any(Vector2.class))).thenReturn(new Vector2(1f, 3f));
        editorMenu.controls();

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        draw(editorMenu, shapeRenderer);

        // the drawn vertices are copies - getShape() deep-copies - so these match by Vector2's
        // value equality, not by identity
        verify(shapeRenderer).line(new Vector2(2f, 0f), new Vector2(1f, 3f));   // aiming, from the last vertex
        verify(shapeRenderer).line(new Vector2(1f, 3f), new Vector2(0f, 0f));   // closing, back to the first
        verify(shapeRenderer, times(2)).line(any(Vector2.class), any(Vector2.class));
    }

    @Test
    void eachCommittedVertexIsMarkedWithACross() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON
        clickAt(viewport, editorMenu, new Vector2(0f, 0f));
        clickAt(viewport, editorMenu, new Vector2(2f, 0f));

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        draw(editorMenu, shapeRenderer);

        verify(shapeRenderer).line(-CROSS, 0f, CROSS, 0f);            // (0, 0), horizontal
        verify(shapeRenderer).line(0f, -CROSS, 0f, CROSS);            // (0, 0), vertical
        verify(shapeRenderer).line(2f - CROSS, 0f, 2f + CROSS, 0f);   // (2, 0), horizontal
        verify(shapeRenderer).line(2f, -CROSS, 2f, CROSS);            // (2, 0), vertical
        // and nothing else: two lines per cross, one cross per vertex, so a vertex placed twice at
        // the same spot would still be two crosses' worth
        verify(shapeRenderer, times(4)).line(anyFloat(), anyFloat(), anyFloat(), anyFloat());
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
        draw(editorMenu, shapeRenderer);

        verify(shapeRenderer, never()).line(any(Vector2.class), any(Vector2.class));
        verify(shapeRenderer, never()).line(anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

}
