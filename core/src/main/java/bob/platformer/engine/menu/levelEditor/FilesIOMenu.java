package bob.platformer.engine.menu.levelEditor;

import bob.platformer.engine.camera.CameraZones;
import bob.platformer.engine.camera.PlayerCamera;
import bob.platformer.engine.files.LevelDirectory;
import bob.platformer.engine.files.LevelLoader;
import bob.platformer.engine.files.LevelPropertiesSaver;
import bob.platformer.engine.files.LevelSaver;
import bob.platformer.engine.menu.AbstractMenu;
import bob.platformer.engine.menu.MenuOption;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.viewport.Viewport;

import java.io.File;
import java.util.Arrays;

public class FilesIOMenu extends AbstractMenu {

    public static final String DEFAULT_SAVE_FILENAME = "tmp.csv";

    private final PlayerCamera playerCamera;

    public FilesIOMenu(PlayerCamera playerCamera) {
        super(Input.Keys.F3);

        this.playerCamera = playerCamera;

        addOption(
            new MenuOption(
                () -> "Save Level",
                FilesIOMenu::saveLevel));

        addOption(
            new MenuOption(
                () -> "Load Level",
                () -> loadLevel(DEFAULT_SAVE_FILENAME)));

        FileHandle levelsFile = LevelDirectory.levelsDirectory();
        Arrays.stream(levelsFile.list()).forEach(file ->
            addOption(
                new MenuOption(
                    () -> "loadLevel: " + file.name(),
                    () -> loadLevel(file))));
    }

    private static void saveLevel() {
        LevelSaver.saveSolidsToFile(DEFAULT_SAVE_FILENAME, Solids.getInstance().getSolids());
        LevelPropertiesSaver.saveZonesToFile(DEFAULT_SAVE_FILENAME, CameraZones.zones());
    }

    private void loadLevel(String levelName) {
        LevelLoader.loadLevel(levelName);
        playerCamera.snapToTarget();
    }

    private void loadLevel(FileHandle levelFile) {
        LevelLoader.loadLevel(levelFile);
        playerCamera.snapToTarget();
    }


}
