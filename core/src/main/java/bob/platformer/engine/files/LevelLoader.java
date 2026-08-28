package bob.platformer.engine.files;

import bob.platformer.engine.camera.CameraZones;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Vector2;

import java.util.Arrays;

import static bob.platformer.engine.files.Paths.LEVEL_PATH;
import static bob.platformer.engine.files.Paths.SOLIDS_FILENAME;
import static java.lang.Float.parseFloat;

public class LevelLoader {

    private static LevelProperties levelProperties = new LevelProperties();

    public static void resetProperties() {
        levelProperties = new LevelProperties();
    }

    public static LevelProperties getLevelProperties() {
        return levelProperties;
    }

    public static void loadLevel(String levelName) {
        // loadLevel(FileHandle) / loadSolids expect a level *directory* handle and append
        // SOLIDS_FILENAME themselves - do not include it here.
        String filePath = LEVEL_PATH.getPath() + levelName;
        FileHandle levelFile = Gdx.files.local(filePath);
        loadLevel(levelFile);
    }

    public static void loadLevel(FileHandle levelFile) {
        if (!levelFile.exists()) {
            throw new RuntimeException("could not find file " + levelFile.name());
        } else {
            System.out.println("Loading from: " + levelFile.file().getAbsoluteFile().getPath());
        }

        levelProperties = LevelProperties.load(levelFile);
        CameraZones.loadZones(levelProperties.zones);
        loadSolids(levelFile);
    }

    private static void loadSolids(FileHandle levelFile) {
        Solids.clearSolids();
        Arrays.stream(levelFile.child(SOLIDS_FILENAME.getPath()).readString().split("\n"))
            .filter(fileLine -> !fileLine.isBlank())
            .forEach(fileLine -> {
                Solid newSolid = Solids.createSolid();
                Arrays.stream(fileLine.split(","))
                    .map(pointString -> pointString.split(" "))
                    .map(split -> new Vector2(parseFloat(split[0]), parseFloat(split[1])))
                    .forEach(newSolid::addVertex);
            });
    }

}
