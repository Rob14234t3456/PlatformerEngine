package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static bob.platformer.engine.camera.PlayerCamera.VERTICAL_BIAS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static testsupport.Grounding.ground;

class FreeLookTest extends AcceptanceTest {

    private Viewport viewport;
    private PlayerCamera playerCamera;

    @BeforeEach
    void createCamera() {
        viewport = new ExtendViewport(12, 8);
        viewport.update(1280, 720, true);
        playerCamera = new PlayerCamera(viewport);
    }

    private void createPlayerAt(float x, float y) {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setPosition(x, y);
        ground(player);
    }

    private Camera camera() {
        return viewport.getCamera();
    }

    private void placeCameraAt(float x, float y) {
        camera().position.set(x, y, 0f);
        camera().update();
    }

    private void run(float seconds, float delta) {
        int steps = Math.round(seconds / delta);
        for (int i = 0; i < steps; i++) {
            playerCamera.update(delta);
        }
    }

    private Vector2 readVector(String name) throws Exception {
        Field field = PlayerCamera.class.getDeclaredField(name);
        field.setAccessible(true);
        return (Vector2) field.get(playerCamera);
    }

    @Test
    void withNoOffsetTheStationaryCameraDoesNotMove() {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);

        run(2f, 1f / 60f);

        assertThat(camera().position.x).isEqualTo(12f);
        assertThat(camera().position.y).isEqualTo(12f);
        assertThat(camera().position.z).isEqualTo(0f);
    }

    @Test
    void withNoOffsetAFarRightMoveConvergesOnExactlyTheFollowOnlyTarget() {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        Player.getInstance().setPosition(32f, 12f);

        run(2f, 1f / 60f);

        assertThat(camera().position.x).isCloseTo(32f - Deadzone.HALF_WIDTH, within(1e-3f));
    }

    @Test
    void addLookOffsetFarPastTheCapClampsMagnitudeButKeepsDirection() throws Exception {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);

        playerCamera.addLookOffset(40f, 30f);

        Vector2 target = readVector("lookOffsetTarget");
        assertThat(target.len()).isCloseTo(4f, within(1e-4f));
        assertThat(target.x / target.y).isCloseTo(40f / 30f, within(1e-4f));
    }

    @Test
    void theCameraConvergesToThePlayerPlusBiasPlusOffset() {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);

        playerCamera.addLookOffset(3f, 2f);
        run(6f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(12f + 3f - Deadzone.HALF_WIDTH, within(1e-2f));
        assertThat(camera().position.y)
                .isCloseTo(12f + VERTICAL_BIAS + 2f - Deadzone.HALF_HEIGHT, within(1e-2f));
    }

    @Test
    void releaseLookFollowedByEnoughTimeReturnsTheOffsetToZeroAndThePlayerIntoTheDeadzone()
            throws Exception {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);

        playerCamera.addLookOffset(3f, 2f);
        run(6f, 1f / 240f);
        float peakX = camera().position.x;

        playerCamera.releaseLook();
        run(6f, 1f / 240f);

        assertThat(readVector("lookOffset").len()).isCloseTo(0f, within(1e-3f));
        assertThat(camera().position.x).isLessThan(peakX - 0.3f);
        assertThat(Math.abs(camera().position.x - 12f)).isLessThanOrEqualTo(Deadzone.HALF_WIDTH + 1e-3f);
        assertThat(Math.abs(camera().position.y - (12f + VERTICAL_BIAS)))
                .isLessThanOrEqualTo(Deadzone.HALF_HEIGHT + 1e-3f);
    }

    @Test
    void oneShortStepAfterReleaseLeavesTheOffsetPartway() throws Exception {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);

        playerCamera.addLookOffset(3f, 2f);
        run(6f, 1f / 240f);
        float peak = readVector("lookOffset").len();

        playerCamera.releaseLook();
        playerCamera.update(1f / 60f);

        float partway = readVector("lookOffset").len();
        assertThat(partway).isGreaterThan(1e-2f);
        assertThat(partway).isLessThan(peak - 1e-2f);
    }

    @Test
    void theReturnIsFrameRateIndependent() throws Exception {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        playerCamera.addLookOffset(3f, 2f);
        run(6f, 1f / 240f);
        playerCamera.releaseLook();
        run(0.25f, 1f / 60f);
        float coarse = readVector("lookOffset").len();
        float coarseCameraX = camera().position.x;

        placeCameraAt(12f, 12f);
        playerCamera.addLookOffset(3f, 2f);
        run(6f, 1f / 240f);
        playerCamera.releaseLook();
        run(0.25f, 1f / 240f);

        assertThat(readVector("lookOffset").len()).isCloseTo(coarse, within(1e-2f));
        assertThat(camera().position.x).isCloseTo(coarseCameraX, within(1e-2f));
    }

    @Test
    void snapToTargetDoesNotClearTheOffset() throws Exception {
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);

        playerCamera.addLookOffset(3f, 2f);
        playerCamera.snapToTarget();

        Vector2 target = readVector("lookOffsetTarget");
        assertThat(target.x).isEqualTo(3f);
        assertThat(target.y).isEqualTo(2f);

        run(6f, 1f / 240f);
        assertThat(camera().position.x).isCloseTo(12f + 3f - Deadzone.HALF_WIDTH, within(1e-2f));
    }

    @Test
    void theOffsetPathReusesVectorFieldsAndDoesNotAllocate() throws Exception {
        for (String name : new String[] {"lookOffset", "lookOffsetTarget"}) {
            Field field = PlayerCamera.class.getDeclaredField(name);
            assertThat(field.getType()).isEqualTo(Vector2.class);
            assertThat(Modifier.isPrivate(field.getModifiers())).isTrue();
            assertThat(Modifier.isFinal(field.getModifiers())).isTrue();
        }

        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        playerCamera.addLookOffset(3f, 2f);

        Object offsetBefore = readVector("lookOffset");
        Object targetBefore = readVector("lookOffsetTarget");
        run(2f, 1f / 240f);
        playerCamera.releaseLook();
        run(2f, 1f / 240f);

        assertThat(readVector("lookOffset")).isSameAs(offsetBefore);
        assertThat(readVector("lookOffsetTarget")).isSameAs(targetBefore);
    }
}
