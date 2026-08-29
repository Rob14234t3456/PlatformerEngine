package bob.platformer.engine.menu.levelEditor;

import bob.platformer.engine.camera.CameraInput;
import bob.platformer.engine.camera.CameraZone;
import bob.platformer.engine.camera.CameraZones;
import bob.platformer.engine.camera.PlayerCamera;
import bob.platformer.engine.camera.ZoomControl;
import bob.platformer.engine.files.LevelLoader;
import bob.platformer.engine.files.LevelPropertiesSaver;
import bob.platformer.engine.files.Paths;
import bob.platformer.engine.menu.Menus;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.RecordingFont;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ZoneEditorTest extends AcceptanceTest {

    private static final float TOLERANCE = 1e-5f;
    private static final String LEVEL = "zone-editor-level";

    private static EditorMenu zoneEditor(Viewport viewport) {
        EditorMenu editorMenu = new EditorMenu(viewport);
        editorMenu.getPointedOption().runAction();
        editorMenu.getPointedOption().runAction();
        editorMenu.getPointedOption().runAction();
        assertThat(editorMenu.getTool()).isEqualTo(EditorTool.ZONE);
        return editorMenu;
    }

    private static void pointAt(Viewport viewport, Vector2 worldPosition) {
        when(viewport.unproject(any(Vector2.class))).thenReturn(worldPosition);
    }

    private static void drag(Viewport viewport, EditorMenu editorMenu, Vector2 from, Vector2 to) {
        pointAt(viewport, from);
        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(true);
        when(Gdx.input.isButtonPressed(Input.Buttons.LEFT)).thenReturn(true);
        editorMenu.controls();

        when(Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)).thenReturn(false);
        when(Gdx.input.isButtonPressed(Input.Buttons.LEFT)).thenReturn(false);
        pointAt(viewport, to);
        editorMenu.controls();
    }

    private static void rightClickAt(Viewport viewport, EditorMenu editorMenu, Vector2 at) {
        pointAt(viewport, at);
        when(Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)).thenReturn(true);
        editorMenu.controls();
        when(Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)).thenReturn(false);
    }

    private static CameraZone onlyZone() {
        Array<CameraZone> zones = CameraZones.zones();
        assertThat(zones.size).isEqualTo(1);
        return zones.get(0);
    }

    private static void assertBounds(CameraZone zone, float x, float y, float width, float height) {
        assertThat(zone.x).isCloseTo(x, within(TOLERANCE));
        assertThat(zone.y).isCloseTo(y, within(TOLERANCE));
        assertThat(zone.width).isCloseTo(width, within(TOLERANCE));
        assertThat(zone.height).isCloseTo(height, within(TOLERANCE));
    }

    private static FileHandle propertiesFile(String levelName) {
        return Gdx.files.local(
                Paths.LEVEL_PATH.getPath() + levelName + Paths.PROPERTIES_FILENAME.getPath());
    }

    private static FileHandle levelDirectory(String levelName) {
        return Gdx.files.local(Paths.LEVEL_PATH.getPath() + levelName);
    }

    private static void loadBack(String levelName) {
        FileHandle solids =
                Gdx.files.local(Paths.LEVEL_PATH.getPath() + levelName + Paths.SOLIDS_FILENAME.getPath());
        if (!solids.exists()) {
            solids.writeString("", false);
        }
        LevelLoader.loadLevel(levelDirectory(levelName));
    }

    @Test
    void draggingCreatesAZoneWithTheDraggedBounds() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = zoneEditor(viewport);

        drag(viewport, editorMenu, new Vector2(1f, 2f), new Vector2(5f, 8f));

        assertBounds(onlyZone(), 1f, 2f, 4f, 6f);
    }

    @Test
    void aReversedDragNormalisesToPositiveWidthAndHeight() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = zoneEditor(viewport);

        drag(viewport, editorMenu, new Vector2(5f, 8f), new Vector2(1f, 2f));

        assertBounds(onlyZone(), 1f, 2f, 4f, 6f);
    }

    @Test
    void aZeroAreaDragIsDiscardedRatherThanCreatingADegenerateZone() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = zoneEditor(viewport);

        drag(viewport, editorMenu, new Vector2(3f, 3f), new Vector2(3f, 3f));

        assertThat(CameraZones.zones()).isEmpty();
    }

    @Test
    void aFlatDragIsDiscardedRatherThanCreatingADegenerateZone() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = zoneEditor(viewport);

        drag(viewport, editorMenu, new Vector2(3f, 3f), new Vector2(9f, 3f));

        assertThat(CameraZones.zones()).isEmpty();
    }

    @Test
    void rightClickingOnAZoneRemovesItsEntity() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = zoneEditor(viewport);
        drag(viewport, editorMenu, new Vector2(1f, 2f), new Vector2(5f, 8f));
        assertThat(CameraZones.zones().size).isEqualTo(1);

        rightClickAt(viewport, editorMenu, new Vector2(3f, 4f));

        assertThat(CameraZones.zones()).isEmpty();
    }

    @Test
    void rightClickingAwayFromEveryZoneRemovesNothing() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = zoneEditor(viewport);
        drag(viewport, editorMenu, new Vector2(1f, 2f), new Vector2(5f, 8f));

        rightClickAt(viewport, editorMenu, new Vector2(-40f, -40f));

        assertThat(CameraZones.zones().size).isEqualTo(1);
    }

    @Test
    void savingThenLoadingRoundTripsEveryZoneFieldIncludingZoomControl() {
        CameraZone zone = new CameraZone();
        zone.x = -3.5f;
        zone.y = 1.25f;
        zone.width = 12.5f;
        zone.height = 7.75f;
        zone.verticalBias = .4f;
        zone.hasVerticalBias = true;
        zone.zoom = 1.6f;
        zone.hasZoom = true;
        zone.zoomControl = ZoomControl.OVERRIDE;
        CameraZones.addZone(zone);

        LevelPropertiesSaver.saveZonesToFile(LEVEL, CameraZones.zones());
        CameraZones.clearZones();
        loadBack(LEVEL);

        CameraZone loaded = onlyZone();
        assertBounds(loaded, -3.5f, 1.25f, 12.5f, 7.75f);
        assertThat(loaded.verticalBias).isCloseTo(.4f, within(TOLERANCE));
        assertThat(loaded.hasVerticalBias).isTrue();
        assertThat(loaded.zoom).isCloseTo(1.6f, within(TOLERANCE));
        assertThat(loaded.hasZoom).isTrue();
        assertThat(loaded.zoomControl).isEqualTo(ZoomControl.OVERRIDE);
    }

    @Test
    void aZoneWithNoOverridesRoundTripsWithBothOverridesStillUnset() {
        CameraZone zone = new CameraZone();
        zone.x = 0f;
        zone.y = 0f;
        zone.width = 4f;
        zone.height = 3f;
        CameraZones.addZone(zone);

        LevelPropertiesSaver.saveZonesToFile(LEVEL, CameraZones.zones());
        CameraZones.clearZones();
        loadBack(LEVEL);

        CameraZone loaded = onlyZone();
        assertBounds(loaded, 0f, 0f, 4f, 3f);
        assertThat(loaded.hasVerticalBias).isFalse();
        assertThat(loaded.hasZoom).isFalse();
        assertThat(loaded.zoomControl).isEqualTo(ZoomControl.UPHOLD);
    }

    @Test
    void aLevelWithNoZonesDoesNotGainAPropertiesFileItDidNotHave() {
        LevelPropertiesSaver.saveZonesToFile(LEVEL, CameraZones.zones());

        assertThat(propertiesFile(LEVEL).exists()).isFalse();
    }

    @Test
    void savingZonesPreservesPropertiesTheEditorDoesNotKnowAbout() {
        FileHandle propertiesFile = propertiesFile(LEVEL);
        propertiesFile.parent().mkdirs();
        propertiesFile.writeString("{ \"verticalBias\": 0.25, \"nickname\": \"caves\" }", false);

        CameraZone zone = new CameraZone();
        zone.width = 4f;
        zone.height = 3f;
        CameraZones.addZone(zone);
        LevelPropertiesSaver.saveZonesToFile(LEVEL, CameraZones.zones());

        String written = propertiesFile.readString();
        assertThat(written).contains("nickname").contains("caves");
        loadBack(LEVEL);
        assertThat(LevelLoader.getLevelProperties().verticalBias).isCloseTo(.25f, within(TOLERANCE));
        assertThat(CameraZones.zones().size).isEqualTo(1);
    }

    @Test
    void savingAnEmptyZoneListEmptiesTheZonesOfAPropertiesFileThatAlreadyExists() {
        FileHandle propertiesFile = propertiesFile(LEVEL);
        propertiesFile.parent().mkdirs();
        propertiesFile.writeString(
                "{ \"verticalBias\": 0.25, \"zones\": [ { \"x\": 0, \"y\": 0, \"width\": 4, \"height\": 3 } ] }",
                false);

        LevelPropertiesSaver.saveZonesToFile(LEVEL, new Array<>());

        loadBack(LEVEL);
        assertThat(CameraZones.zones()).isEmpty();
        assertThat(LevelLoader.getLevelProperties().verticalBias).isCloseTo(.25f, within(TOLERANCE));
    }

    @Test
    void zoneOutlinesDrawInTheShapePassWhileTheZoneToolIsActive() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = zoneEditor(viewport);
        drag(viewport, editorMenu, new Vector2(1f, 2f), new Vector2(5f, 8f));

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        editorMenu.drawWorldShapes(viewport, shapeRenderer, new RecordingFont());

        verify(shapeRenderer, atLeastOnce()).rect(1f, 2f, 4f, 6f);
    }

    @Test
    void zoneOutlinesDrawNothingWhileAnotherToolIsActive() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = zoneEditor(viewport);
        drag(viewport, editorMenu, new Vector2(1f, 2f), new Vector2(5f, 8f));

        editorMenu.getPointedOption().runAction();
        assertThat(editorMenu.getTool()).isEqualTo(EditorTool.NONE);

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        editorMenu.drawWorldShapes(viewport, shapeRenderer, new RecordingFont());

        verify(shapeRenderer, never()).rect(anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

    @Test
    void zoneOutlinesDoNotDrawIntoTheTextPass() {
        Viewport viewport = mock(Viewport.class);
        EditorMenu editorMenu = zoneEditor(viewport);
        drag(viewport, editorMenu, new Vector2(1f, 2f), new Vector2(5f, 8f));

        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);
        RecordingFont font = new RecordingFont();
        editorMenu.drawWorldText(mock(com.badlogic.gdx.graphics.g2d.Batch.class), viewport, font);

        assertThat(font.drawnRows).isEmpty();
        verify(shapeRenderer, never()).rect(anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

    @Test
    void freeLookIsSuppressedWhileTheZoneToolIsActive() {
        Viewport viewport = new ExtendViewport(12, 8);
        viewport.update(1280, 720, true);
        PlayerCamera playerCamera = spy(new PlayerCamera(viewport));
        CameraInput cameraInput = new CameraInput(playerCamera, viewport);

        EditorMenu editorMenu = zoneEditor(viewport);
        Menus.selectMenu(editorMenu);

        when(Gdx.input.isButtonPressed(Input.Buttons.RIGHT)).thenReturn(true);
        cameraInput.input();
        when(Gdx.input.getDeltaX()).thenReturn(120);
        when(Gdx.input.getDeltaY()).thenReturn(-80);
        cameraInput.input();
        cameraInput.input();

        verify(playerCamera, never()).addLookOffset(anyFloat(), anyFloat());
    }

}
