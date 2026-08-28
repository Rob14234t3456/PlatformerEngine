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
import static testsupport.Grounding.ground;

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
        ground(player);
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
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);

        run(2f, 1f / 60f);

        assertThat(camera().position.x).isEqualTo(12f);
        assertThat(camera().position.y).isEqualTo(12f);

        player.setPosition(32f, 12f);
        run(4f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(32f - Deadzone.HALF_WIDTH, within(1e-3f));
    }

    @Test
    void twoEqualWeightTargetsFocusOnTheirMidpoint() {
        createPlayerAt(12f, 12f);
        createTargetAt(32f, 12f, 1f);
        placeCameraAt(12f, 12f);

        run(6f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(22f - Deadzone.HALF_WIDTH, within(1e-3f));
    }

    @Test
    void unequalWeightsBiasTheFocusProportionally() {
        createPlayerAt(12f, 12f);
        createTargetAt(32f, 12f, 3f);
        placeCameraAt(12f, 12f);

        run(6f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(27f - Deadzone.HALF_WIDTH, within(1e-3f));
    }

    @Test
    void anInactiveTargetContributesNothing() {
        createPlayerAt(12f, 12f);
        Particle other = createTargetAt(32f, 12f, 1f);
        targetOf(other).active = false;
        placeCameraAt(12f, 12f);

        run(6f, 1f / 240f);

        assertThat(camera().position.x).isEqualTo(12f);
    }

    @Test
    void offsetsShiftATargetsContributionBeforeWeighting() {
        Player player = createPlayerAt(12f, 12f);
        CameraTarget playerTarget =
                PhysicsWorld.getInstance().world().get(player.getEntity(), CameraTarget.class);
        playerTarget.offsetX = 20f;
        playerTarget.offsetY = 6f;
        placeCameraAt(12f, 12f);

        run(6f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(32f - Deadzone.HALF_WIDTH, within(1e-3f));
        assertThat(camera().position.y)
                .isCloseTo(18f + VERTICAL_BIAS - Deadzone.HALF_HEIGHT, within(1e-3f));
    }

    @Test
    void allInactiveTargetsHoldTheFocusWhereItWas() {
        Player player = createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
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
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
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
        createPlayerAt(12f, 12f);
        placeCameraAt(12f, 12f);
        run(2f, 1f / 240f);

        assertThat(camera().position.x).isEqualTo(12f);

        createTargetAt(32f, 12f, 1f);
        playerCamera.update(1f / 240f);

        assertThat(camera().position.x).isGreaterThan(12f);

        run(6f, 1f / 240f);

        assertThat(camera().position.x).isCloseTo(22f - Deadzone.HALF_WIDTH, within(1e-3f));
    }
}
