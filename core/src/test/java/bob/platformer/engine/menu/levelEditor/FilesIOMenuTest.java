package bob.platformer.engine.menu.levelEditor;

import bob.platformer.engine.camera.PlayerCamera;
import bob.platformer.engine.files.LevelSaver;
import bob.platformer.engine.files.Paths;
import bob.platformer.engine.menu.MenuOption;
import bob.platformer.engine.menu.Menus;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.when;

class FilesIOMenuTest extends AcceptanceTest {

    @Test
    void firstTwoOptionsAreSaveAndLoadLevel() {
        FilesIOMenu filesIOMenu = new FilesIOMenu(new PlayerCamera(new ExtendViewport(12, 8)));
        Menus.selectMenu(filesIOMenu);

        assertThat(filesIOMenu.getPointedOption().displayText().get()).isEqualTo("Save Level");

        when(Gdx.input.isKeyJustPressed(Input.Keys.DOWN)).thenReturn(true);
        filesIOMenu.controls();

        assertThat(filesIOMenu.getPointedOption().displayText().get()).isEqualTo("Load Level");
    }

    @Test
    void generatesOneLoadLevelOptionPerLevelDirectoryFixture() {
        FilesIOMenu filesIOMenu = new FilesIOMenu(new PlayerCamera(new ExtendViewport(12, 8)));
        Menus.selectMenu(filesIOMenu);

        List<String> optionLabels = new ArrayList<>();
        optionLabels.add(filesIOMenu.getPointedOption().displayText().get());

        when(Gdx.input.isKeyJustPressed(Input.Keys.DOWN)).thenReturn(true);
        for (int i = 0; i < 3; i++) {
            filesIOMenu.controls();
            optionLabels.add(filesIOMenu.getPointedOption().displayText().get());
        }

        filesIOMenu.controls();
        assertThat(filesIOMenu.getPointedOption().displayText().get()).isEqualTo(optionLabels.get(0));

        assertThat(optionLabels).containsExactlyInAnyOrder(
            "Save Level",
            "Load Level",
            "loadLevel: fixture-level",
            "loadLevel: fixture-level-two");
    }

    @Test
    void saveLevelOptionWritesTheCurrentSolidsToFile() {
        FilesIOMenu filesIOMenu = new FilesIOMenu(new PlayerCamera(new ExtendViewport(12, 8)));
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(1f, 1f));
        solid.addVertex(new Vector2(2f, 2f));

        MenuOption saveOption = filesIOMenu.getPointedOption();
        assertThat(saveOption.displayText().get()).isEqualTo("Save Level");
        saveOption.runAction();

        FileHandle savedFile = Gdx.files.local(
            Paths.LEVEL_PATH.getPath() + FilesIOMenu.DEFAULT_SAVE_FILENAME + Paths.SOLIDS_FILENAME.getPath());

        assertThat(savedFile.exists()).isTrue();
        assertThat(savedFile.readString()).contains("1.0 1.0").contains("2.0 2.0");
    }

    @Test
    void loadLevelOptionIsWiredToTheDefaultSaveFilename() {
        LevelSaver.saveSolidsToFile(FilesIOMenu.DEFAULT_SAVE_FILENAME, Solids.getInstance().getSolids());

        FilesIOMenu filesIOMenu = new FilesIOMenu(new PlayerCamera(new ExtendViewport(12, 8)));
        Menus.selectMenu(filesIOMenu);
        when(Gdx.input.isKeyJustPressed(Input.Keys.DOWN)).thenReturn(true);
        filesIOMenu.controls();

        MenuOption loadOption = filesIOMenu.getPointedOption();
        assertThat(loadOption.displayText().get()).isEqualTo("Load Level");

        assertThatCode(loadOption::runAction).doesNotThrowAnyException();
    }

}
