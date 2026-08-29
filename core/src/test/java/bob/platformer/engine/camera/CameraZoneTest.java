package bob.platformer.engine.camera;

import bob.platformer.engine.files.LevelLoader;
import bob.platformer.engine.files.Paths;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.IntArray;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;

import static org.assertj.core.api.Assertions.assertThat;

class CameraZoneTest {

    private static final String ZONE_A = """
        { "x": 0, "y": 0, "width": 10, "height": 10, "verticalBias": 1.5 }""";

    private static final String ZONE_B = """
        { "x": 5, "y": 5, "width": 10, "height": 10, "zoom": 2, "zoomControl": "OVERRIDE" }""";

    @TempDir
    File levelsRoot;

    @BeforeEach
    void resetWorld() {
        PhysicsWorld.getInstance().clear();
    }

    @Test
    void aPointInsideASingleZoneFindsThatZone() {
        loadLevelWithZones("inside", ZONE_A);

        CameraZone zone = CameraZones.getInstance().zoneAt(5f, 5f);

        assertThat(zone).isNotNull();
        assertThat(zone.verticalBias).isEqualTo(1.5f);
        assertThat(zone.hasVerticalBias).isTrue();
        assertThat(zone.hasZoom).isFalse();
        assertThat(zone.zoomControl).isEqualTo(ZoomControl.UPHOLD);
    }

    @Test
    void aPointInNoZoneYieldsNull() {
        loadLevelWithZones("outside", ZONE_A);

        assertThat(CameraZones.getInstance().zoneAt(50f, 50f)).isNull();
    }

    @Test
    void aPointOnAZoneBoundaryIsInsideIt() {
        loadLevelWithZones("boundary", ZONE_A);

        assertThat(CameraZones.getInstance().zoneAt(0f, 0f)).isNotNull();
        assertThat(CameraZones.getInstance().zoneAt(10f, 10f)).isNotNull();
        assertThat(CameraZones.getInstance().zoneAt(0f, 10f)).isNotNull();
        assertThat(CameraZones.getInstance().zoneAt(10f, 0f)).isNotNull();
    }

    @Test
    void overlappingZonesResolveToTheFirstInLevelFileOrder() {
        loadLevelWithZones("overlap-a-first", ZONE_A, ZONE_B);

        CameraZone zone = CameraZones.getInstance().zoneAt(7f, 7f);

        assertThat(zone).isNotNull();
        assertThat(zone.hasVerticalBias).isTrue();
        assertThat(zone.hasZoom).isFalse();
    }

    @Test
    void reversingTheFileOrderReversesWhichOverlappingZoneWins() {
        loadLevelWithZones("overlap-b-first", ZONE_B, ZONE_A);

        CameraZone zone = CameraZones.getInstance().zoneAt(7f, 7f);

        assertThat(zone).isNotNull();
        assertThat(zone.hasZoom).isTrue();
        assertThat(zone.zoom).isEqualTo(2f);
        assertThat(zone.zoomControl).isEqualTo(ZoomControl.OVERRIDE);
        assertThat(zone.hasVerticalBias).isFalse();
    }

    @Test
    void aLevelWithNoZonesCreatesNoZoneEntitiesAndAlwaysReturnsNull() {
        FileHandle levelDirectory = levelDirectory("no-zones");
        writeSolids(levelDirectory);
        LevelLoader.loadLevel(levelDirectory);

        assertThat(zoneEntities().size).isZero();
        assertThat(CameraZones.getInstance().zoneAt(0f, 0f)).isNull();
    }

    @Test
    void aLevelPropertiesFileWithoutAZonesKeyCreatesNoZoneEntities() {
        FileHandle levelDirectory = levelDirectory("empty-properties");
        writeSolids(levelDirectory);
        writeProperties(levelDirectory, "{}");

        LevelLoader.loadLevel(levelDirectory);

        assertThat(zoneEntities().size).isZero();
    }

    @Test
    void reloadingALevelDoesNotDuplicateItsZones() {
        FileHandle levelDirectory = loadLevelWithZones("reload", ZONE_A, ZONE_B);
        assertThat(zoneEntities().size).isEqualTo(2);

        LevelLoader.loadLevel(levelDirectory);

        assertThat(zoneEntities().size).isEqualTo(2);
    }

    @Test
    void loadingADifferentLevelRemovesThePreviousLevelsZones() {
        loadLevelWithZones("first", ZONE_A, ZONE_B);

        FileHandle second = levelDirectory("second");
        writeSolids(second);
        LevelLoader.loadLevel(second);

        assertThat(zoneEntities().size).isZero();
        assertThat(CameraZones.getInstance().zoneAt(5f, 5f)).isNull();
    }

    @Test
    void repeatedLookupsKeepReturningTheSameZone() {
        loadLevelWithZones("hot-path", ZONE_A, ZONE_B);

        for (int i = 0; i < 10_000; i++) {
            assertThat(CameraZones.getInstance().zoneAt(7f, 7f)).isNotNull();
        }
    }

    @Test
    void zonesAddedToTheWorldAfterLoadParticipateInTheLookup() {
        loadLevelWithZones("late-zone", ZONE_A);

        CameraZone late = new CameraZone();
        late.x = 100f;
        late.y = 100f;
        late.width = 5f;
        late.height = 5f;
        int entity = PhysicsWorld.getInstance().world().createEntity();
        PhysicsWorld.getInstance().world().set(entity, late);

        assertThat(CameraZones.getInstance().zoneAt(102f, 102f)).isSameAs(late);
    }

    private IntArray zoneEntities() {
        return PhysicsWorld.getInstance().world().entitiesWith(CameraZone.class);
    }

    private FileHandle loadLevelWithZones(String levelName, String... zones) {
        FileHandle levelDirectory = levelDirectory(levelName);
        writeSolids(levelDirectory);
        writeProperties(levelDirectory, "{ \"zones\": [" + String.join(",", zones) + "] }");
        LevelLoader.loadLevel(levelDirectory);
        return levelDirectory;
    }

    private FileHandle levelDirectory(String levelName) {
        File directory = new File(levelsRoot, levelName);
        directory.mkdirs();
        return new FileHandle(directory);
    }

    private void writeSolids(FileHandle levelDirectory) {
        levelDirectory.child(Paths.SOLIDS_FILENAME.getPath()).writeString("0 0,1 0,1 1,\n", false);
    }

    private void writeProperties(FileHandle levelDirectory, String contents) {
        levelDirectory.child(Paths.PROPERTIES_FILENAME.getPath()).writeString(contents, false);
    }

}
