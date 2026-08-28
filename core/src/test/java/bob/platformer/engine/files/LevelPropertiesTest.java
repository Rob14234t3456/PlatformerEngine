package bob.platformer.engine.files;

import bob.platformer.engine.camera.CameraZone;
import bob.platformer.engine.camera.ZoomControl;
import com.badlogic.gdx.files.FileHandle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LevelPropertiesTest {

    @TempDir
    File levelsRoot;

    @Test
    void aLevelDirectoryWithNoPropertiesFileYieldsDefaults() {
        FileHandle levelDirectory = levelDirectory("no-properties");

        LevelProperties properties = LevelProperties.load(levelDirectory);

        assertThat(properties).usingRecursiveComparison().isEqualTo(new LevelProperties());
    }

    @Test
    void aWellFormedPropertiesFileIsParsed() {
        FileHandle levelDirectory = levelDirectory("well-formed");
        writeProperties(levelDirectory, "{}");

        LevelProperties properties = LevelProperties.load(levelDirectory);

        assertThat(properties).usingRecursiveComparison().isEqualTo(new LevelProperties());
    }

    @Test
    void aMalformedPropertiesFileFailsNamingTheLevelAndTheOffendingDetail() {
        FileHandle levelDirectory = levelDirectory("broken");
        writeProperties(levelDirectory, "{\n  \"verticalBias\": ,\n}");

        assertThatThrownBy(() -> LevelProperties.load(levelDirectory))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("properties.json")
            .hasMessageContaining("broken")
            .hasMessageContaining("line 2");
    }

    @Test
    void anEmptyPropertiesFileFailsRatherThanFallingBackToDefaults() {
        FileHandle levelDirectory = levelDirectory("empty");
        writeProperties(levelDirectory, "");

        assertThatThrownBy(() -> LevelProperties.load(levelDirectory))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("empty");
    }

    @Test
    void unknownKeysAreIgnoredWithAWarningRatherThanFailing() {
        FileHandle levelDirectory = levelDirectory("unknown-keys");
        writeProperties(levelDirectory, "{ \"noSuchProperty\": 3 }");

        PrintStream originalOut = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured));

        LevelProperties properties;
        try {
            properties = LevelProperties.load(levelDirectory);
        } finally {
            System.setOut(originalOut);
        }

        assertThat(properties).usingRecursiveComparison().isEqualTo(new LevelProperties());
        assertThat(captured.toString())
            .contains("noSuchProperty")
            .contains("unknown-keys");
    }

    @Test
    void aZoneOmittingAnOverrideLeavesItsFlagUnsetRatherThanForcingZero() {
        FileHandle levelDirectory = levelDirectory("partial-zone");
        writeProperties(levelDirectory,
            "{ \"zones\": [ { \"x\": 1, \"y\": 2, \"width\": 3, \"height\": 4, \"verticalBias\": -0.5 } ] }");

        LevelProperties properties = LevelProperties.load(levelDirectory);

        assertThat(properties.zones.size).isEqualTo(1);
        CameraZone zone = properties.zones.get(0);
        assertThat(zone.x).isEqualTo(1f);
        assertThat(zone.y).isEqualTo(2f);
        assertThat(zone.width).isEqualTo(3f);
        assertThat(zone.height).isEqualTo(4f);
        assertThat(zone.hasVerticalBias).isTrue();
        assertThat(zone.verticalBias).isEqualTo(-0.5f);
        assertThat(zone.hasZoom).isFalse();
        assertThat(zone.zoom).isEqualTo(0f);
        assertThat(zone.zoomControl).isEqualTo(ZoomControl.UPHOLD);
    }

    @Test
    void zonesAreParsedInFileOrder() {
        FileHandle levelDirectory = levelDirectory("zone-order");
        writeProperties(levelDirectory,
            "{ \"zones\": [ { \"x\": 1 }, { \"x\": 2 }, { \"x\": 3 } ] }");

        LevelProperties properties = LevelProperties.load(levelDirectory);

        assertThat(properties.zones.size).isEqualTo(3);
        assertThat(properties.zones.get(0).x).isEqualTo(1f);
        assertThat(properties.zones.get(1).x).isEqualTo(2f);
        assertThat(properties.zones.get(2).x).isEqualTo(3f);
    }

    @Test
    void anUnknownZoomControlFailsNamingTheOffendingValue() {
        FileHandle levelDirectory = levelDirectory("bad-zoom-control");
        writeProperties(levelDirectory, "{ \"zones\": [ { \"zoomControl\": \"WOBBLE\" } ] }");

        assertThatThrownBy(() -> LevelProperties.load(levelDirectory))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("bad-zoom-control")
            .hasMessageContaining("WOBBLE");
    }

    @Test
    void aZonesKeyThatIsNotAnArrayFails() {
        FileHandle levelDirectory = levelDirectory("zones-not-array");
        writeProperties(levelDirectory, "{ \"zones\": 3 }");

        assertThatThrownBy(() -> LevelProperties.load(levelDirectory))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("zones");
    }

    private FileHandle levelDirectory(String levelName) {
        File directory = new File(levelsRoot, levelName);
        directory.mkdirs();
        return new FileHandle(directory);
    }

    private void writeProperties(FileHandle levelDirectory, String contents) {
        levelDirectory.child(Paths.PROPERTIES_FILENAME.getPath()).writeString(contents, false);
    }

}
