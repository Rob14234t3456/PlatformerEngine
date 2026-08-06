package bob.platformer.engine.files;

import bob.platformer.engine.objects.solids.Solid;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;

import java.io.IOException;
import java.util.List;

import static bob.platformer.engine.files.Paths.LEVEL_PATH;
import static bob.platformer.engine.files.Paths.SOLIDS_FILENAME;

public class LevelSaver {

    public static void saveSolidsToFile(String levelName, List<Solid> solids) {
        FileHandle levelFile = getLevelFile(levelName);

        String output = solids.stream()
            .filter(solid -> !solid.getShape().getEdges().isEmpty())
            .map(
                solid -> solid.getShape()
                    .getEdges().stream()
                    .map(line -> line.vector1)
                    .map(vector -> vector.x + " " + vector.y + ",")
                    .reduce((a, b) -> a + b)
                    .orElse(""))
            .reduce((a, b) -> a + "\n" + b)
            .orElse("");
        levelFile.writeString(output, false);
    }

    private static FileHandle getLevelFile(String levelName) {
        FileHandle levelFile = Gdx.files.local(LEVEL_PATH.getPath() + levelName + SOLIDS_FILENAME.getPath());
        System.out.println("Saving to: " + levelFile.file().getAbsoluteFile().getPath());

        if (!levelFile.exists()) {
            try {
                levelFile.file().getParentFile().mkdirs();
                levelFile.file().createNewFile();
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }

        return levelFile;
    }

}
