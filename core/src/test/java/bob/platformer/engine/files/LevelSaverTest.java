package bob.platformer.engine.files;

import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LevelSaverTest extends AcceptanceTest {

    @Test
    void writesOneCommaSeparatedLinePerSolidWithTrailingCommas() {
        Solid solidA = Solids.createSolid();
        solidA.getBaseShape().addVertex(new Vector2(1f, 1f));
        solidA.getBaseShape().addVertex(new Vector2(2f, 2f));
        solidA.getBaseShape().addVertex(new Vector2(3f, 1f));

        Solid solidB = Solids.createSolid();
        solidB.getBaseShape().addVertex(new Vector2(5f, 5f));
        solidB.getBaseShape().addVertex(new Vector2(6f, 6f));

        LevelSaver.saveSolidsToFile("save-format-level", Solids.getInstance().getSolids());

        FileHandle savedFile = Gdx.files.local(
            Paths.LEVEL_PATH.getPath() + "save-format-level" + Paths.SOLIDS_FILENAME.getPath());

        assertThat(savedFile.readString()).isEqualTo("1.0 1.0,2.0 2.0,3.0 1.0,\n5.0 5.0,6.0 6.0,");
    }

    @Test
    void createsLevelDirectoryAndFileWhenTheyDoNotAlreadyExist() {
        FileHandle levelDir = Gdx.files.local(Paths.LEVEL_PATH.getPath() + "creates-missing-level");
        if (levelDir.exists()) {
            levelDir.deleteDirectory();
        }
        assertThat(levelDir.exists()).isFalse();

        Solid solid = Solids.createSolid();
        solid.getBaseShape().addVertex(new Vector2(0f, 0f));
        solid.getBaseShape().addVertex(new Vector2(1f, 0f));
        solid.getBaseShape().addVertex(new Vector2(1f, 1f));

        List<Solid> solids = Solids.getInstance().getSolids();
        LevelSaver.saveSolidsToFile("creates-missing-level", solids);

        assertThat(levelDir.exists()).isTrue();
        assertThat(levelDir.child("solids.csv").exists()).isTrue();
    }

}
