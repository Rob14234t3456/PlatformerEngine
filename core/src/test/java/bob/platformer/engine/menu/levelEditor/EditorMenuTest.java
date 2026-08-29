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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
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

        // one click only buffers a vertex - nothing is registered with Solids until the loop closes
        assertThat(Solids.getInstance().getSolids()).isEmpty();
    }

    @Test
    void toolCycleWrapsNoneToPolygonToDeleteToZoneToNone() {
        EditorMenu editorMenu = new EditorMenu(mock(Viewport.class));

        assertThat(editorMenu.getPointedOption().displayText().get()).isEqualTo("Tool: None");

        editorMenu.getPointedOption().runAction();
        assertThat(editorMenu.getPointedOption().displayText().get()).isEqualTo("Tool: Polygon");

        editorMenu.getPointedOption().runAction();
        assertThat(editorMenu.getPointedOption().displayText().get()).isEqualTo("Tool: Delete");

        editorMenu.getPointedOption().runAction();
        assertThat(editorMenu.getPointedOption().displayText().get()).isEqualTo("Tool: Zone");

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

        // POLYGON -> DELETE -> ZONE -> NONE -> POLYGON: the round trip must not resume the old
        // polygon
        editorMenu.getPointedOption().runAction();
        editorMenu.getPointedOption().runAction();
        editorMenu.getPointedOption().runAction();
        editorMenu.getPointedOption().runAction();

        Vector2 v0 = new Vector2(9f, 9f);
        Vector2 v1 = new Vector2(9f, 1f);
        Vector2 v2 = new Vector2(5f, 5f);
        clickAt(viewport, editorMenu, v0);
        clickAt(viewport, editorMenu, v1);
        clickAt(viewport, editorMenu, v2);
        // close on the first of the *new* polygon - if the abandoned pair survived the switch, this
        // would either close on the wrong vertex or land as a fourth buffered vertex
        clickAt(viewport, editorMenu, v0);

        List<Solid> solids = Solids.getInstance().getSolids();
        assertThat(solids).hasSize(1);
        assertThat(solids.get(0).getBaseVertices()).containsExactly(v0, v1, v2);
    }

    @Test
    void leftClickWithThePolygonToolBuffersAVertexAtTheUnprojectedWorldPosition() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();

        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(true);
        when(Gdx.input.getX()).thenReturn(100);
        when(Gdx.input.getY()).thenReturn(200);
        Vector2 worldPosition = new Vector2(3f, 4f);
        when(viewport.unproject(any(Vector2.class))).thenReturn(worldPosition);

        editorMenu.controls();

        // nothing is registered with Solids from a single click any more...
        assertThat(Solids.getInstance().getSolids()).isEmpty();

        // ...the vertex is only visible as a buffered preview cross at the unprojected position
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        draw(editorMenu, shapeRenderer);
        verify(shapeRenderer).line(3f - CROSS, 4f, 3f + CROSS, 4f);
        verify(shapeRenderer).line(3f, 4f - CROSS, 3f, 4f + CROSS);
    }

    @Test
    void rightClickDiscardsTheBufferSoNothingIsEverRegistered() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();

        clickAt(viewport, editorMenu, new Vector2(1f, 1f));
        // no solid was ever registered - there is nothing to discard but a buffered vertex
        assertThat(Solids.getInstance().getSolids()).isEmpty();

        when(Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)).thenReturn(true);
        editorMenu.controls();
        when(Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)).thenReturn(false);

        assertThat(Solids.getInstance().getSolids()).isEmpty();

        // a fresh polygon after the discard, committed by closing the loop, must not carry anything
        // left over from the discarded one
        Vector2 v0 = new Vector2(9f, 9f);
        Vector2 v1 = new Vector2(9f, 1f);
        Vector2 v2 = new Vector2(5f, 5f);
        clickAt(viewport, editorMenu, v0);
        clickAt(viewport, editorMenu, v1);
        clickAt(viewport, editorMenu, v2);
        clickAt(viewport, editorMenu, v0);

        List<Solid> solids = Solids.getInstance().getSolids();
        assertThat(solids).hasSize(1);
        assertThat(solids.get(0).getBaseVertices()).containsExactly(v0, v1, v2);
    }

    @Test
    void clickingOnceRegistersNothingWithSolids() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        clickAt(viewport, editorMenu, new Vector2(3f, 4f));

        assertThat(Solids.getInstance().getSolids()).isEmpty();
    }

    @Test
    void clickingTheFirstVertexCommitsExactlyOneSolidWithTheVerticesInOrder() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        // clockwise, so P1-07's auto-reverse leaves the order alone and this stays a test about
        // buffering order rather than about winding
        Vector2 v0 = new Vector2(0f, 0f);
        Vector2 v1 = new Vector2(4f, 4f);
        Vector2 v2 = new Vector2(4f, 0f);
        clickAt(viewport, editorMenu, v0);
        clickAt(viewport, editorMenu, v1);
        clickAt(viewport, editorMenu, v2);
        clickAt(viewport, editorMenu, v0);   // within CLOSE_RADIUS of v0 - closes the loop

        List<Solid> solids = Solids.getInstance().getSolids();
        assertThat(solids).hasSize(1);
        assertThat(solids.get(0).getBaseVertices()).containsExactly(v0, v1, v2);
    }

    @Test
    void closingWithTwoVerticesCreatesNothingAndSaysWhy() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        Vector2 v0 = new Vector2(0f, 0f);
        Vector2 v1 = new Vector2(4f, 0f);
        clickAt(viewport, editorMenu, v0);
        clickAt(viewport, editorMenu, v1);
        clickAt(viewport, editorMenu, v0);   // only 2 vertices buffered - a "close" click rejects

        assertThat(Solids.getInstance().getSolids()).isEmpty();
        assertThat(status(editorMenu)).isEqualTo("need at least 3 vertices - discarded");
    }

    @Test
    void twoPolygonsCommittedInSequenceProduceTwoSolidsInCreationOrder() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        // both wound clockwise, so P1-07's auto-reverse leaves the orders alone - this test is about
        // creation order, not winding
        Vector2 firstV0 = new Vector2(0f, 0f);
        Vector2 firstV1 = new Vector2(1f, 1f);
        Vector2 firstV2 = new Vector2(1f, 0f);
        clickAt(viewport, editorMenu, firstV0);
        clickAt(viewport, editorMenu, firstV1);
        clickAt(viewport, editorMenu, firstV2);
        clickAt(viewport, editorMenu, firstV0);

        Vector2 secondV0 = new Vector2(8f, 8f);
        Vector2 secondV1 = new Vector2(9f, 9f);
        Vector2 secondV2 = new Vector2(9f, 8f);
        clickAt(viewport, editorMenu, secondV0);
        clickAt(viewport, editorMenu, secondV1);
        clickAt(viewport, editorMenu, secondV2);
        clickAt(viewport, editorMenu, secondV0);

        List<Solid> solids = Solids.getInstance().getSolids();
        assertThat(solids).hasSize(2);
        assertThat(solids.get(0).getBaseVertices()).containsExactly(firstV0, firstV1, firstV2);
        assertThat(solids.get(1).getBaseVertices()).containsExactly(secondV0, secondV1, secondV2);
    }

    @Test
    void aClickJustInsideTheCloseRadiusClosesAndOneJustOutsidePlacesAVertex() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        Vector2 v0 = new Vector2(0f, 0f);
        Vector2 v1 = new Vector2(4f, 0f);
        Vector2 v2 = new Vector2(4f, 4f);
        clickAt(viewport, editorMenu, v0);
        clickAt(viewport, editorMenu, v1);
        clickAt(viewport, editorMenu, v2);

        // just outside the .2f close radius - buffers a fourth vertex rather than closing
        clickAt(viewport, editorMenu, new Vector2(0.21f, 0f));
        assertThat(Solids.getInstance().getSolids()).isEmpty();

        // just inside - closes the loop, ignoring the near-miss vertex placed above... which means
        // this closes a 4-vertex loop, not the intended 3-vertex one, so assert on vertex count only
        clickAt(viewport, editorMenu, new Vector2(0.19f, 0f));

        List<Solid> solids = Solids.getInstance().getSolids();
        assertThat(solids).hasSize(1);
        assertThat(solids.get(0).getBaseVertices()).hasSize(4);
    }

    @Test
    void theStatusLineReadsClockwiseOnceThreeVerticesAreWoundThatWay() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        clickAt(viewport, editorMenu, new Vector2(0f, 0f));
        clickAt(viewport, editorMenu, new Vector2(0f, 4f));
        clickAt(viewport, editorMenu, new Vector2(4f, 4f));

        assertThat(status(editorMenu)).isEqualTo("CW - ok");
    }

    @Test
    void theStatusLineWarnsThatACounterClockwisePolygonWillBeReversed() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        clickAt(viewport, editorMenu, new Vector2(0f, 0f));
        clickAt(viewport, editorMenu, new Vector2(4f, 0f));
        clickAt(viewport, editorMenu, new Vector2(4f, 4f));

        assertThat(status(editorMenu)).isEqualTo("CCW - will be reversed");
    }

    @Test
    void belowThreeVerticesTheStatusLineSaysNothingAboutWinding() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        clickAt(viewport, editorMenu, new Vector2(0f, 0f));
        clickAt(viewport, editorMenu, new Vector2(4f, 0f));

        // two vertices have no winding - the signed area is 0 either way round
        assertThat(status(editorMenu)).doesNotContain("CW", "CCW");
    }

    @Test
    void committingACounterClockwiseSquareStillProducesASolidAParticleLandsOn() {
        // the test that actually pins the bug. Asserting the vertex order alone would pass on an
        // implementation that reversed the wrong thing - only driving the sweep proves the committed
        // solid is collidable from outside, which a counter-clockwise one silently is not.
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        // counter-clockwise in y-up: bottom-left, bottom-right, top-right, top-left
        Vector2 v0 = new Vector2(-5f, -3f);
        clickAt(viewport, editorMenu, v0);
        clickAt(viewport, editorMenu, new Vector2(5f, -3f));
        clickAt(viewport, editorMenu, new Vector2(5f, -0.5f));
        clickAt(viewport, editorMenu, new Vector2(-5f, -0.5f));
        clickAt(viewport, editorMenu, v0);   // closes the loop - commit

        List<Solid> solids = Solids.getInstance().getSolids();
        assertThat(solids).hasSize(1);
        syncSolids();

        // starts exactly on the top edge: the intersection tolerance will not register a particle
        // merely approaching it this frame (see ParticleTest.stepLandsOnAFlatSolid...)
        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.setVelocity(0f, -1f);

        step();

        assertThat(particle.getContactSolid()).isSameAs(solids.get(0));
    }

    @Test
    void aClockwisePolygonIsCommittedUnreversed() {
        // idempotence - reversing a correct polygon is exactly as broken as not reversing an
        // incorrect one
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        Vector2 v0 = new Vector2(-5f, -3f);
        Vector2 v1 = new Vector2(-5f, -0.5f);
        Vector2 v2 = new Vector2(5f, -0.5f);
        Vector2 v3 = new Vector2(5f, -3f);
        clickAt(viewport, editorMenu, v0);
        clickAt(viewport, editorMenu, v1);
        clickAt(viewport, editorMenu, v2);
        clickAt(viewport, editorMenu, v3);
        clickAt(viewport, editorMenu, v0);

        List<Solid> solids = Solids.getInstance().getSolids();
        assertThat(solids).hasSize(1);
        assertThat(solids.get(0).getBaseVertices()).containsExactly(v0, v1, v2, v3);

        // and it still collides, so the "unreversed" assertion above is asserting the right order
        syncSolids();
        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.setVelocity(0f, -1f);

        step();

        assertThat(particle.getContactSolid()).isSameAs(solids.get(0));
    }

    @Test
    void theSecondClickCannotCloseTheLoop() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        Vector2 v0 = new Vector2(0f, 0f);
        clickAt(viewport, editorMenu, v0);
        // clicking the same spot again is the second vertex, not a close - a lone vertex has no
        // distinct "first" to close against
        clickAt(viewport, editorMenu, v0);

        assertThat(Solids.getInstance().getSolids()).isEmpty();

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        draw(editorMenu, shapeRenderer);
        // two buffered vertices at the same point still draw two crosses (four lines) and no ring
        verify(shapeRenderer, times(4)).line(anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

    @Test
    void theCloseRingIsDrawnOnlyWhenAClickWouldClose() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        clickAt(viewport, editorMenu, new Vector2(0f, 0f));
        clickAt(viewport, editorMenu, new Vector2(4f, 0f));

        // cursor far from the first vertex - no close affordance yet
        when(viewport.unproject(any(Vector2.class))).thenReturn(new Vector2(4f, 4f));
        editorMenu.controls();

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        draw(editorMenu, shapeRenderer);
        verify(shapeRenderer, never()).circle(anyFloat(), anyFloat(), anyFloat(), anyInt());

        // cursor back over the first vertex - the ring appears
        when(viewport.unproject(any(Vector2.class))).thenReturn(new Vector2(0f, 0f));
        editorMenu.controls();

        ShapeRenderer secondShapeRenderer = mock(ShapeRenderer.class);
        draw(editorMenu, secondShapeRenderer);
        verify(secondShapeRenderer).circle(eq(0f), eq(0f), anyFloat(), anyInt());
    }

    @Test
    void rightClickWithAnEmptyBufferIsHarmless() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        when(Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)).thenReturn(true);

        assertThatCode(editorMenu::controls).doesNotThrowAnyException();

        // an empty buffer means there was nothing to report discarding either - the status line is
        // untouched, which AbstractMenu draws as no row at all rather than a blank one
        assertThat(Solids.getInstance().getSolids()).isEmpty();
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

        // no vertices - the editor itself cannot produce this since P1-08, but a legacy level file
        // saved before P1-08 landed still can
        Solid empty = Solids.createSolid();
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

        // matched by Vector2's value equality, not identity - the buffered vertices are the same
        // objects clickAt placed, but comparing by value keeps this test agnostic to that
        verify(shapeRenderer).line(new Vector2(0f, 0f), new Vector2(2f, 0f));   // buffered edge, v0 to v1
        verify(shapeRenderer).line(new Vector2(2f, 0f), new Vector2(1f, 3f));   // aiming, from the last vertex
        verify(shapeRenderer).line(new Vector2(1f, 3f), new Vector2(0f, 0f));   // closing, back to the first
        verify(shapeRenderer, times(3)).line(any(Vector2.class), any(Vector2.class));
    }

    @Test
    void bufferedEdgesAreEmptyForFewerThanTwoVertices() {
        assertThat(EditorMenu.bufferedEdges(List.of())).isEmpty();
        assertThat(EditorMenu.bufferedEdges(List.of(new Vector2(0f, 0f)))).isEmpty();
    }

    @Test
    void bufferedEdgesConnectConsecutiveVerticesWithoutClosingTheLoop() {
        Vector2 v0 = new Vector2(0f, 0f);
        Vector2 v1 = new Vector2(2f, 0f);
        Vector2 v2 = new Vector2(2f, 2f);

        List<Line2> edges = EditorMenu.bufferedEdges(List.of(v0, v1, v2));

        assertThat(edges).hasSize(2);
        assertThat(edges.get(0).vector1).isSameAs(v0);
        assertThat(edges.get(0).vector2).isSameAs(v1);
        assertThat(edges.get(1).vector1).isSameAs(v1);
        assertThat(edges.get(1).vector2).isSameAs(v2);
    }

    @Test
    void theBufferedEdgesAreVisibleWhileAPolygonIsStillBeingDrawn() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();   // NONE -> POLYGON

        Vector2 v0 = new Vector2(0f, 0f);
        Vector2 v1 = new Vector2(4f, 0f);
        Vector2 v2 = new Vector2(4f, 4f);
        clickAt(viewport, editorMenu, v0);
        clickAt(viewport, editorMenu, v1);
        clickAt(viewport, editorMenu, v2);

        // nothing is registered with Solids yet - if drawPolygonPreview relied on Solids.draw for
        // these edges, as it did before P1-08's buffer, this level would render nothing but crosses
        assertThat(Solids.getInstance().getSolids()).isEmpty();

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        draw(editorMenu, shapeRenderer);

        verify(shapeRenderer).line(v0, v1);
        verify(shapeRenderer).line(v1, v2);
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

    @Test
    void polygonPreviewIsNotDrawnOnTheHudShapeSurface() {
        Viewport worldViewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(worldViewport);
        editorMenu.getPointedOption().runAction();
        clickAt(worldViewport, editorMenu, new Vector2(0f, 0f));
        clickAt(worldViewport, editorMenu, new Vector2(2f, 0f));

        Viewport hudViewport = mock(Viewport.class);
        when(hudViewport.getWorldHeight()).thenReturn(10f);

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        editorMenu.drawShapes(hudViewport, shapeRenderer, new RecordingFont());

        verify(shapeRenderer, never()).line(any(Vector2.class), any(Vector2.class));
        verify(shapeRenderer, never()).line(anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

    @Test
    void deleteHighlightIsNotDrawnOnTheHudShapeSurface() {
        Viewport worldViewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(worldViewport);
        activateDeleteTool(editorMenu);

        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        when(worldViewport.unproject(any(Vector2.class))).thenReturn(new Vector2(0f, 0f));
        editorMenu.controls();

        Viewport hudViewport = mock(Viewport.class);
        when(hudViewport.getWorldHeight()).thenReturn(10f);

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        editorMenu.drawShapes(hudViewport, shapeRenderer, new RecordingFont());

        verify(shapeRenderer, never()).line(any(Vector2.class), any(Vector2.class));
        verify(shapeRenderer, never()).line(anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

    @Test
    void polygonPreviewIsDrawnOnTheWorldShapeSurface() {
        Viewport worldViewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(worldViewport);
        editorMenu.getPointedOption().runAction();
        clickAt(worldViewport, editorMenu, new Vector2(0f, 0f));
        clickAt(worldViewport, editorMenu, new Vector2(2f, 0f));

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        editorMenu.drawWorldShapes(worldViewport, shapeRenderer, new RecordingFont());

        verify(shapeRenderer).line(new Vector2(0f, 0f), new Vector2(2f, 0f));
    }

    @Test
    void menuChromeStaysOnTheHudShapeSurface() {
        Viewport worldViewport = mock(Viewport.class);
        EditorMenu editorMenu = new EditorMenu(worldViewport);
        Menus.selectMenu(editorMenu);

        Viewport hudViewport = mock(Viewport.class);
        when(hudViewport.getWorldHeight()).thenReturn(10f);

        ShapeRenderer hudShapeRenderer = mock(ShapeRenderer.class);
        editorMenu.drawShapes(hudViewport, hudShapeRenderer, new RecordingFont());

        ShapeRenderer worldShapeRenderer = mock(ShapeRenderer.class);
        editorMenu.drawWorldShapes(worldViewport, worldShapeRenderer, new RecordingFont());

        verify(hudShapeRenderer).rect(anyFloat(), anyFloat(), anyFloat(), anyFloat());
        verify(worldShapeRenderer, never()).rect(anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

}
