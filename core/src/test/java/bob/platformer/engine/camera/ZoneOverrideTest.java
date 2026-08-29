package bob.platformer.engine.camera;

import bob.platformer.engine.files.LevelLoader;
import bob.platformer.engine.files.Paths;
import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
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

class ZoneOverrideTest extends AcceptanceTest {

    private static final float STEP = 1f / 120f;

    private static final float INSIDE_X = 20f;
    private static final float OUTSIDE_X = 30f;
    private static final float PLAYER_Y = 12f;

    @TempDir
    File levelsRoot;

    private Viewport viewport;
    private PlayerCamera playerCamera;
    private Player player;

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
    void aZoneBiasWinsOverTheLevelPropertyBias() {
        loadLevel("zone-bias", "{ \"verticalBias\": 3 }");
        biasZone(1.5f);
        playerAt(INSIDE_X);

        playerCamera.snapToTarget();

        assertThat(camera().position.y).isEqualTo(PLAYER_Y + 1.5f);
    }

    @Test
    void theLevelPropertyBiasWinsWhenNoZoneCoversThePlayer() {
        loadLevel("level-bias", "{ \"verticalBias\": 3 }");
        biasZone(1.5f);
        playerAt(OUTSIDE_X);

        playerCamera.snapToTarget();

        assertThat(camera().position.y).isEqualTo(PLAYER_Y + 3f);
    }

    @Test
    void theConstantIsUsedWhenNeitherAZoneNorTheLevelSuppliesABias() {
        loadLevel("constant-bias", null);
        playerAt(INSIDE_X);

        playerCamera.snapToTarget();

        assertThat(camera().position.y).isEqualTo(PLAYER_Y + VERTICAL_BIAS);
    }

    @Test
    void aZoneWithOnlyAZoomOverrideLeavesTheBiasAlone() {
        loadLevel("zoom-only", "{ \"verticalBias\": 3 }");
        zoomZone(2f, ZoomControl.UPHOLD);
        playerAt(INSIDE_X);

        playerCamera.snapToTarget();

        assertThat(camera().position.y).isEqualTo(PLAYER_Y + 3f);
    }

    @Test
    void aZoneWithOnlyABiasOverrideLeavesTheZoomAlone() {
        loadLevel("bias-only", null);
        biasZone(1.5f);
        playerAt(OUTSIDE_X);
        settleZoomAt(1.5f);

        playerAt(INSIDE_X);
        run(2f);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(1.5f);
        assertThat(playerCamera.getZoom()).isCloseTo(1.5f, within(1e-3f));
    }

    @Test
    void overrideIgnoresPlayerZoomInputInsideTheZone() {
        loadLevel("override-ignores-input", null);
        zoomZone(2f, ZoomControl.OVERRIDE);
        playerAt(INSIDE_X);
        run(2f);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(2f);

        playerCamera.stepZoom(1);
        run(2f);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(2f);
        assertThat(playerCamera.getZoom()).isCloseTo(2f, within(1e-3f));
    }

    @Test
    void leavingAnOverrideZoneRestoresTheZoomThePlayerHadBeforeEntering() {
        loadLevel("override-restores", null);
        zoomZone(2f, ZoomControl.OVERRIDE);
        playerAt(OUTSIDE_X);
        settleZoomAt(1.5f);

        playerAt(INSIDE_X);
        run(2f);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(2f);

        playerAt(OUTSIDE_X);
        run(2f);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(1.5f);
        assertThat(playerCamera.getZoom()).isCloseTo(1.5f, within(1e-3f));
    }

    @Test
    void upholdLetsThePlayerZoomAwayFromTheZonesValue() {
        loadLevel("uphold-yields", null);
        zoomZone(2f, ZoomControl.UPHOLD);
        playerAt(INSIDE_X);
        run(2f);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(2f);

        playerCamera.stepZoom(-1);
        run(2f);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(2f / 1.25f);
        assertThat(playerCamera.getZoom()).isCloseTo(2f / 1.25f, within(1e-3f));
    }

    @Test
    void reEnteringAnUpholdZoneReAppliesItsZoom() {
        loadLevel("uphold-re-entry", null);
        zoomZone(2f, ZoomControl.UPHOLD);
        playerAt(INSIDE_X);
        run(2f);

        playerCamera.stepZoom(1);
        run(2f);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(2.5f);

        playerAt(OUTSIDE_X);
        run(2f);
        playerAt(INSIDE_X);
        run(2f);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(2f);
        assertThat(playerCamera.getZoom()).isCloseTo(2f, within(1e-3f));
    }

    @Test
    void walkingAnOverrideBoundaryBackAndForthAccumulatesNoDrift() {
        loadLevel("override-boundary", null);
        zoomZone(2f, ZoomControl.OVERRIDE);
        playerAt(OUTSIDE_X);
        settleZoomAt(1.5f);

        for (int i = 0; i < 20; i++) {
            playerAt(INSIDE_X);
            run(.1f);
            assertThat(playerCamera.getZoomTarget()).isEqualTo(2f);
            playerAt(OUTSIDE_X);
            run(.1f);
            assertThat(playerCamera.getZoomTarget()).isEqualTo(1.5f);
        }
    }

    @Test
    void walkingAnUpholdBoundaryBackAndForthAccumulatesNoDrift() {
        loadLevel("uphold-boundary", null);
        zoomZone(2f, ZoomControl.UPHOLD);
        playerAt(OUTSIDE_X);
        settleZoomAt(1.5f);

        for (int i = 0; i < 20; i++) {
            playerAt(INSIDE_X);
            run(.1f);
            assertThat(playerCamera.getZoomTarget()).isEqualTo(2f);
            playerAt(OUTSIDE_X);
            run(.1f);
            assertThat(playerCamera.getZoomTarget()).isEqualTo(1.5f);
        }
    }

    @Test
    void withoutAnyZoneTheZoomBehavesExactlyAsBefore() {
        loadLevel("no-zones", null);
        playerAt(INSIDE_X);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(1f);

        playerCamera.stepZoom(1);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(1.25f);

        run(2f);
        assertThat(playerCamera.getZoom()).isCloseTo(1.25f, within(1e-3f));

        playerCamera.stepZoom(-1);
        run(2f);
        assertThat(playerCamera.getZoomTarget()).isEqualTo(1f);
        assertThat(playerCamera.getZoom()).isCloseTo(1f, within(1e-3f));
    }

    @Test
    void enteringAZoneMovesTheZoomSmoothlyRatherThanInstantly() {
        loadLevel("smooth-entry", null);
        zoomZone(2f, ZoomControl.OVERRIDE);
        playerAt(INSIDE_X);

        playerCamera.update(STEP);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(2f);
        assertThat(playerCamera.getZoom()).isGreaterThan(1f);
        assertThat(playerCamera.getZoom()).isLessThan(1.1f);
    }

    @Test
    void leavingAZoneMovesTheZoomSmoothlyRatherThanInstantly() {
        loadLevel("smooth-exit", null);
        zoomZone(2f, ZoomControl.OVERRIDE);
        playerAt(INSIDE_X);
        run(2f);
        assertThat(playerCamera.getZoom()).isCloseTo(2f, within(1e-3f));

        playerAt(OUTSIDE_X);
        playerCamera.update(STEP);

        assertThat(playerCamera.getZoomTarget()).isEqualTo(1f);
        assertThat(playerCamera.getZoom()).isLessThan(2f);
        assertThat(playerCamera.getZoom()).isGreaterThan(1.9f);
    }

    @Test
    void aZoneBiasAndAZoneZoomApplyTogether() {
        loadLevel("both-overrides", "{ \"verticalBias\": 3 }");
        CameraZone zone = addZone();
        zone.hasVerticalBias = true;
        zone.verticalBias = 1.5f;
        zone.hasZoom = true;
        zone.zoom = 2f;
        zone.zoomControl = ZoomControl.OVERRIDE;
        playerAt(INSIDE_X);

        run(3f);

        assertThat(playerCamera.getZoom()).isCloseTo(2f, within(1e-3f));
        assertThat(playerCamera.getFocus().y).isEqualTo(PLAYER_Y + 1.5f);
    }

    private CameraZone addZone() {
        CameraZone zone = new CameraZone();
        zone.x = 16f;
        zone.y = 8f;
        zone.width = 8f;
        zone.height = 8f;
        int entity = PhysicsWorld.getInstance().world().createEntity();
        PhysicsWorld.getInstance().world().set(entity, zone);
        return zone;
    }

    private CameraZone biasZone(float bias) {
        CameraZone zone = addZone();
        zone.hasVerticalBias = true;
        zone.verticalBias = bias;
        return zone;
    }

    private CameraZone zoomZone(float zoom, ZoomControl control) {
        CameraZone zone = addZone();
        zone.hasZoom = true;
        zone.zoom = zoom;
        zone.zoomControl = control;
        return zone;
    }

    private void playerAt(float x) {
        if (player == null) {
            player = Player.createForTesting(new FakeAnimationSource());
            Player.setInstanceForTesting(player);
            player.setPosition(x, PLAYER_Y);
            player.setVelocity(0f, 0f);
            ground(player);
            return;
        }
        player.setPosition(x, PLAYER_Y);
    }

    private void settleZoomAt(float target) {
        playerCamera.setZoomTarget(target);
        run(3f);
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

    private void loadLevel(String name, String properties) {
        LevelLoader.loadLevel(level(name, properties));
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
