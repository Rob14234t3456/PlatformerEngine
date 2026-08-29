package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SmoothedVelocityTest extends AcceptanceTest {

    private PlayerCamera playerCamera;

    @BeforeEach
    void createCamera() {
        Viewport viewport = new ExtendViewport(12, 8);
        playerCamera = new PlayerCamera(viewport);
    }

    private Player createPlayer() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setPosition(3f, 2f);
        return player;
    }

    private void run(float seconds, float delta) {
        int steps = Math.round(seconds / delta);
        for (int i = 0; i < steps; i++) {
            playerCamera.update(delta);
        }
    }

    @Test
    void constantVelocityConvergesTheSmoothedValueToIt() {
        Player player = createPlayer();
        player.setVelocity(6f, -3f);

        run(5f, 1f / 60f);

        Vector2 smoothed = playerCamera.getSmoothedVelocity();
        assertThat(smoothed.x).isCloseTo(6f, within(1e-2f));
        assertThat(smoothed.y).isCloseTo(-3f, within(1e-2f));
    }

    @Test
    void aSignFlipMovesTheSmoothedValueThroughZeroGradually() {
        Player player = createPlayer();
        player.setVelocity(8f, 0f);
        run(5f, 1f / 60f);
        assertThat(playerCamera.getSmoothedVelocity().x).isCloseTo(8f, within(1e-2f));

        player.setVelocity(-8f, 0f);
        playerCamera.update(1f / 60f);

        assertThat(playerCamera.getSmoothedVelocity().x).isPositive();
    }

    @Test
    void aOneFrameSpikeToZeroBarelyMovesTheSmoothedValue() {
        Player player = createPlayer();
        player.setVelocity(8f, 0f);
        run(5f, 1f / 60f);
        float before = playerCamera.getSmoothedVelocity().x;

        player.setVelocity(0f, 0f);
        playerCamera.update(1f / 60f);

        assertThat(playerCamera.getSmoothedVelocity().x).isCloseTo(before, within(1f));
        assertThat(playerCamera.getSmoothedVelocity().x).isGreaterThan(before - 1f);
    }

    @Test
    void theSameSimulatedTimeReachesTheSameSmoothedValueAtDifferentFrameRates() {
        Player player = createPlayer();
        player.setVelocity(7f, -4f);

        run(2f, 1f / 50f);
        Vector2 coarse = new Vector2(playerCamera.getSmoothedVelocity());

        createCamera();
        Player.setInstanceForTesting(player);
        run(2f, 1f / 240f);
        Vector2 fine = playerCamera.getSmoothedVelocity();

        assertThat(fine.x).isCloseTo(coarse.x, within(1e-2f));
        assertThat(fine.y).isCloseTo(coarse.y, within(1e-2f));
    }

    @Test
    void withNoPlayerInstanceTheSmoothedVelocityIsLeftAlone() {
        Player player = createPlayer();
        player.setVelocity(6f, 2f);
        run(5f, 1f / 60f);
        Vector2 held = new Vector2(playerCamera.getSmoothedVelocity());

        Player.setInstanceForTesting(null);
        run(5f, 1f / 60f);

        assertThat(playerCamera.getSmoothedVelocity().x).isEqualTo(held.x);
        assertThat(playerCamera.getSmoothedVelocity().y).isEqualTo(held.y);
    }

    @Test
    void aClearedWorldLeavesTheSmoothedVelocityAloneRatherThanReadingAStaleRow() {
        Player player = createPlayer();
        player.setVelocity(5f, -2f);
        run(5f, 1f / 60f);
        Vector2 held = new Vector2(playerCamera.getSmoothedVelocity());

        PhysicsWorld.getInstance().clear();
        run(5f, 1f / 60f);

        assertThat(playerCamera.getSmoothedVelocity().x).isEqualTo(held.x);
        assertThat(playerCamera.getSmoothedVelocity().y).isEqualTo(held.y);
    }
}
