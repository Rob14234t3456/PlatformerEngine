package bob.platformer.engine.files;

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

    private FileHandle levelDirectory(String levelName) {
        File directory = new File(levelsRoot, levelName);
        directory.mkdirs();
        return new FileHandle(directory);
    }

    private void writeProperties(FileHandle levelDirectory, String contents) {
        levelDirectory.child(Paths.PROPERTIES_FILENAME.getPath()).writeString(contents, false);
    }

}
