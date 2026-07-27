package bob.platformer.engine.files;

import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Vector2;
import util.geometry.Polygon2;

import java.util.Arrays;

import static bob.platformer.engine.files.Paths.LEVEL_PATH;
import static java.lang.Float.parseFloat;

public class LevelLoader {

    public static void loadLevel(String levelName) {
        // loadLevel(FileHandle) / loadSolids expect a level *directory* handle and append
        // "solids.csv" themselves - do not include SOLIDS_FILENAME here.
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

        loadSolids(levelFile);
    }

    private static void loadSolids(FileHandle levelFile) {
        Solids.clearSolids();
        Arrays.stream(levelFile.child("solids.csv").readString().split("\n"))
            .filter(fileLine -> !fileLine.isBlank())
            .forEach(fileLine -> {
                Polygon2 newSolidShape = Solids.createSolid().getBaseShape();
                Arrays.stream(fileLine.split(","))
                    .map(pointString -> pointString.split(" "))
                    .map(split -> new Vector2(parseFloat(split[0]), parseFloat(split[1])))
                    .forEach(newSolidShape::addVertex);
            });
    }

}
