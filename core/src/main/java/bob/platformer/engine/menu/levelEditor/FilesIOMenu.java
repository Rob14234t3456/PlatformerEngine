package bob.platformer.engine.menu.levelEditor;

import bob.platformer.engine.files.LevelDirectory;
import bob.platformer.engine.files.LevelLoader;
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

    public FilesIOMenu() {
        super(Input.Keys.F3);

        addOption(
            new MenuOption(
                () -> "Save Level",
                () -> LevelSaver.saveSolidsToFile(DEFAULT_SAVE_FILENAME, Solids.getInstance().getSolids())));

        addOption(
            new MenuOption(
                () -> "Load Level",
                () -> LevelLoader.loadLevel(DEFAULT_SAVE_FILENAME)));

        FileHandle levelsFile = LevelDirectory.levelsDirectory();
        Arrays.stream(levelsFile.list()).forEach(file ->
            addOption(
                new MenuOption(
                    () -> "loadLevel: " + file.name(),
                    () -> LevelLoader.loadLevel(file))));
    }


}
