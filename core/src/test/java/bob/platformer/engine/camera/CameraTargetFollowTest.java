package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.Particle;
import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import static bob.platformer.engine.camera.PlayerCamera.VERTICAL_BIAS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class CameraTargetFollowTest extends AcceptanceTest {

    private Viewport viewport;
    private PlayerCamera playerCamera;

    @BeforeEach
    void createCamera() {
        viewport = new ExtendViewport(12, 8);
        viewport.update(1280, 720, true);
        playerCamera = new PlayerCamera(viewport);
    }

    private Player createPlayerAt(float x, float y) {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setPosition(x, y);
        return player;
    }

    private Particle createTargetAt(float x, float y, float weight) {
        Particle particle = new Particle();
        particle.setPosition(x, y);
        CameraTarget target = new CameraTarget();
        target.weight = weight;
        target.active = true;
        PhysicsWorld.getInstance().world().set(particle.getEntity(), target);
        return particle;
    }

    private CameraTarget targetOf(Particle particle) {
        return PhysicsWorld.getInstance().world().get(particle.getEntity(), CameraTarget.class);
    }

    private void placeCameraAt(float x, float y) {
        camera().position.set(x, y, 0f);
        camera().update();
    }

    private Camera camera() {
        return viewport.getCamera();
    }

    private void run(float seconds, float delta) {
        int steps = Math.round(seconds / delta);
        for (int i = 0; i < steps; i++) {
            playerCamera.update(delta);
        }
    }

    @Test
    void aSingleTargetFollowsThePlayerExactlyAsBefore() {
        Player player = createPlayerAt(3f, 2f);
        placeCameraAt(3f, 2f);

        run(2f, 1f / 60f);

        assertThat(camera().position.x).isEqualTo(3f);
        assertThat(camera().position.y).isEqualTo(2f);

        player.setPosition(23f, 2f);
        run(4f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(23f - Deadzone.HALF_WIDTH, within(1e-3f));
    }

    @Test
    void twoEqualWeightTargetsFocusOnTheirMidpoint() {
        createPlayerAt(0f, 2f);
        createTargetAt(20f, 2f, 1f);
        placeCameraAt(0f, 2f);

        run(6f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(10f - Deadzone.HALF_WIDTH, within(1e-3f));
    }

    @Test
    void unequalWeightsBiasTheFocusProportionally() {
        createPlayerAt(0f, 2f);
        createTargetAt(20f, 2f, 3f);
        placeCameraAt(0f, 2f);

        run(6f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(15f - Deadzone.HALF_WIDTH, within(1e-3f));
    }

    @Test
    void anInactiveTargetContributesNothing() {
        createPlayerAt(0f, 2f);
        Particle other = createTargetAt(20f, 2f, 1f);
        targetOf(other).active = false;
        placeCameraAt(0f, 2f);

        run(6f, 1f / 240f);

        assertThat(camera().position.x).isEqualTo(0f);
    }

    @Test
    void offsetsShiftATargetsContributionBeforeWeighting() {
        Player player = createPlayerAt(0f, 2f);
        CameraTarget playerTarget =
                PhysicsWorld.getInstance().world().get(player.getEntity(), CameraTarget.class);
        playerTarget.offsetX = 20f;
        playerTarget.offsetY = 6f;
        placeCameraAt(0f, 2f);

        run(6f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(20f - Deadzone.HALF_WIDTH, within(1e-3f));
        assertThat(camera().position.y)
                .isCloseTo(8f + VERTICAL_BIAS - Deadzone.HALF_HEIGHT, within(1e-3f));
    }

    @Test
    void allInactiveTargetsHoldTheFocusWhereItWas() {
        Player player = createPlayerAt(0f, 2f);
        placeCameraAt(0f, 2f);
        run(2f, 1f / 240f);

        float settledX = camera().position.x;
        float settledY = camera().position.y;

        PhysicsWorld.getInstance().world().get(player.getEntity(), CameraTarget.class).active = false;
        player.setPosition(40f, 30f);
        run(4f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(settledX, within(1e-4f));
        assertThat(camera().position.y).isCloseTo(settledY, within(1e-4f));
    }

    @Test
    void noTargetsAtAllHoldsTheFocusWhereItWas() {
        createPlayerAt(0f, 2f);
        placeCameraAt(0f, 2f);
        run(2f, 1f / 240f);

        float settledX = camera().position.x;
        float settledY = camera().position.y;

        PhysicsWorld.getInstance().clear();
        run(4f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(settledX, within(1e-4f));
        assertThat(camera().position.y).isCloseTo(settledY, within(1e-4f));
    }

    @Test
    void aTargetAddedLaterIsPickedUpOnTheNextUpdate() {
        createPlayerAt(0f, 2f);
        placeCameraAt(0f, 2f);
        run(2f, 1f / 240f);

        assertThat(camera().position.x).isEqualTo(0f);

        createTargetAt(20f, 2f, 1f);
        playerCamera.update(1f / 240f);

        assertThat(camera().position.x).isGreaterThan(0f);

        run(6f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(10f - Deadzone.HALF_WIDTH, within(1e-3f));
    }
}
