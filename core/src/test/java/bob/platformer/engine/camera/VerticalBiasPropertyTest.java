package bob.platformer.engine.camera;

import bob.platformer.engine.files.LevelLoader;
import bob.platformer.engine.files.Paths;
import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import java.io.File;

import static bob.platformer.engine.camera.PlayerCamera.VERTICAL_BIAS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static testsupport.Grounding.ground;

class VerticalBiasPropertyTest extends AcceptanceTest {

    private static final float STEP = 1f / 240f;

    @TempDir
    File levelsRoot;

    private Viewport viewport;
    private PlayerCamera playerCamera;

    @BeforeEach
    void createCamera() {
        Gdx.gl = mock(GL20.class);
        Gdx.graphics = mock(Graphics.class);
        when(Gdx.graphics.getDeltaTime()).thenReturn(STEP);

        viewport = new ExtendViewport(12, 8);
        viewport.update(1280, 720, true);
        playerCamera = new PlayerCamera(viewport);
    }

    @AfterEach
    void restoreDefaultProperties() {
        LevelLoader.loadLevel(level("reset-to-defaults", null));
    }

    @Test
    void aLevelWithoutAPropertiesFileUsesTheClassConstantDefault() {
        LevelLoader.loadLevel(level("no-properties", null));
        Player player = groundedPlayerAt(12f, 12f);
        playerCamera.snapToTarget();

        assertThat(camera().position.y).isEqualTo(12f + VERTICAL_BIAS);
    }

    @Test
    void aPresentVerticalBiasIsParsedAndUsed() {
        LevelLoader.loadLevel(level("positive-bias", "{ \"verticalBias\": 3.5 }"));
        groundedPlayerAt(12f, 12f);
        playerCamera.snapToTarget();

        assertThat(camera().position.y).isEqualTo(12f + 3.5f);
    }

    @Test
    void aNegativeVerticalBiasPointsTheCameraBelowThePlayer() {
        LevelLoader.loadLevel(level("negative-bias", "{ \"verticalBias\": -3 }"));
        groundedPlayerAt(12f, 12f);
        playerCamera.snapToTarget();

        assertThat(camera().position.y).isEqualTo(12f - 3f);
        assertThat(camera().position.y).isLessThan(12f);
    }

    @Test
    void switchingLevelsAtRuntimePicksUpTheNewBiasThroughDamping() {
        LevelLoader.loadLevel(level("ascending", "{ \"verticalBias\": 3 }"));
        groundedPlayerAt(12f, 12f);
        playerCamera.snapToTarget();
        assertThat(camera().position.y).isEqualTo(12f + 3f);

        LevelLoader.loadLevel(level("descending", "{ \"verticalBias\": -1 }"));
        assertThat(camera().position.y).isEqualTo(12f + 3f);

        playerCamera.update(STEP);
        assertThat(camera().position.y).isCloseTo(12f + 3f, within(.2f));
        assertThat(camera().position.y).isLessThan(12f + 3f);

        run(6f);
        assertThat(camera().position.y)
            .isCloseTo(12f - 1f + Deadzone.HALF_HEIGHT, within(1e-3f));
    }

    @Test
    void theFocusComputationReadsTheBiasThroughTheSeamNotTheConstant() {
        LevelLoader.loadLevel(level("seam", "{ \"verticalBias\": 3 }"));
        groundedPlayerAt(12f, 12f);

        float sentinel = VERTICAL_BIAS + 5f;
        PlayerCamera seamCamera = new PlayerCamera(viewport) {
            @Override
            protected float verticalBias() {
                return sentinel;
            }
        };
        seamCamera.snapToTarget();

        assertThat(seamCamera.getFocus().y).isEqualTo(12f + sentinel);
        assertThat(camera().position.y).isEqualTo(12f + sentinel);
    }

    private Player groundedPlayerAt(float x, float y) {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setPosition(x, y);
        ground(player);
        return player;
    }

    private void run(float seconds) {
        int steps = Math.round(seconds / STEP);
        for (int i = 0; i < steps; i++) {
            playerCamera.update(STEP);
        }
    }

    private Camera camera() {
        return viewport.getCamera();
    }

    private FileHandle level(String name, String properties) {
        File directory = new File(levelsRoot, name);
        directory.mkdirs();
        FileHandle handle = new FileHandle(directory);
        handle.child(Paths.SOLIDS_FILENAME.getPath()).writeString("0 0,1 0,1 1,\n", false);
        if (properties != null) {
            handle.child(Paths.PROPERTIES_FILENAME.getPath()).writeString(properties, false);
        }
        return handle;
    }
}
