package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;
import util.geometry.Line2;

import java.util.List;

import static bob.platformer.engine.camera.PlayerCamera.VERTICAL_BIAS;
import static bob.platformer.engine.objects.particles.player.Player.JUMP_SPEED;
import static bob.platformer.engine.objects.solids.Solids.createSolid;
import static java.util.stream.IntStream.range;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VerticalFollowTest extends AcceptanceTest {

    private static final float GRAVITY = -12f;
    private static final float STEP = 1f / 240f;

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

    private Player createPlayerAt(float x, float y) {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setPosition(x, y);
        return player;
    }

    private void ground(Player player) {
        Vector2 edgeStart = new Vector2(0f, 0f);
        Vector2 edgeEnd = new Vector2(1f, 0f);

        Solid solid = createSolid();
        solid.addVertex(edgeStart);
        solid.addVertex(edgeEnd);

        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(List.of(solid));

        List<Line2> edges = solid.getShape().getEdges();
        int indexInBlock = range(0, edges.size())
            .filter(i -> edges.get(i).vector1.epsilonEquals(edgeStart) && edges.get(i).vector2.epsilonEquals(edgeEnd))
            .findFirst()
            .orElseThrow(() -> new AssertionError("no edge from " + edgeStart + " to " + edgeEnd));
        physicsWorld.particles().setContact(player.getRow(), solid.getEntity(), indexInBlock);

        player.controls();
        assertThat(player.isGrounded()).isTrue();
    }

    private void placeCameraAt(float x, float y) {
        camera().position.set(x, y, 0f);
        camera().update();
    }

    private Camera camera() {
        return viewport.getCamera();
    }

    private void run(float seconds) {
        int steps = Math.round(seconds / STEP);
        for (int i = 0; i < steps; i++) {
            playerCamera.update(STEP);
        }
    }

    @Test
    void aGroundedPlayerClimbingAStaircaseIsFollowedVertically() {
        Player player = createPlayerAt(12f, 12f);
        ground(player);
        playerCamera.snapToTarget();

        for (float step = 13f; step <= 15f; step += 1f) {
            player.setPosition(12f, step);
            run(2f);
        }

        assertThat(camera().position.y)
            .isCloseTo(15f + VERTICAL_BIAS - Deadzone.HALF_HEIGHT, within(1e-3f));
    }

    @Test
    void aJumpStraightUpAndBackDownLeavesTheCameraHeightUnchanged() {
        Player player = createPlayerAt(12f, 12f);
        playerCamera.snapToTarget();
        assertThat(player.isGrounded()).isFalse();

        float resting = camera().position.y;
        float airtime = -2f * JUMP_SPEED / GRAVITY;
        float peakOffset = 0f;

        int steps = Math.round(airtime / STEP);
        for (int i = 0; i <= steps; i++) {
            float t = i * STEP;
            float offset = JUMP_SPEED * t + .5f * GRAVITY * t * t;
            peakOffset = Math.max(peakOffset, offset);
            player.setPosition(12f, 12f + offset);
            playerCamera.update(STEP);

            assertThat(camera().position.y).isCloseTo(resting, within(1e-4f));
        }

        assertThat(peakOffset).isGreaterThan(Deadzone.HALF_HEIGHT);
        assertThat(camera().position.y).isCloseTo(resting, within(1e-4f));
        assertThat(camera().position.x).isCloseTo(12f, within(1e-4f));
    }

    @Test
    void aFallDeeperThanTheAirborneDeadzoneIsStillFollowed() {
        Player player = createPlayerAt(12f, 12f);
        playerCamera.snapToTarget();
        assertThat(player.isGrounded()).isFalse();

        float resting = camera().position.y;
        player.setPosition(12f, 6f);
        run(6f);

        assertThat(camera().position.y).isLessThan(resting);
        assertThat(camera().position.y).isCloseTo(10.35f, within(1e-3f));
    }

    @Test
    void aSettledCameraSitsVerticalBiasAboveTheGroundedPlayer() {
        Player player = createPlayerAt(12f, 12f);
        ground(player);

        placeCameraAt(12f, 5f);
        run(6f);
        float fromBelow = camera().position.y;

        placeCameraAt(12f, 19f);
        run(6f);
        float fromAbove = camera().position.y;

        assertThat(fromBelow).isCloseTo(12f + VERTICAL_BIAS - Deadzone.HALF_HEIGHT, within(1e-3f));
        assertThat(fromAbove).isCloseTo(12f + VERTICAL_BIAS + Deadzone.HALF_HEIGHT, within(1e-3f));
        assertThat((fromBelow + fromAbove) * .5f).isCloseTo(12f + VERTICAL_BIAS, within(1e-3f));
        assertThat((fromBelow + fromAbove) * .5f).isNotCloseTo(12f, within(1e-3f));
    }

    @Test
    void theVerticalBiasDoesNotChangeHorizontalFollowing() {
        Player player = createPlayerAt(12f, 12f);
        ground(player);
        playerCamera.snapToTarget();

        float resting = camera().position.y;
        player.setPosition(20f, 12f);
        run(4f);

        assertThat(camera().position.x).isCloseTo(20f - Deadzone.HALF_WIDTH, within(1e-3f));
        assertThat(camera().position.y).isCloseTo(resting, within(1e-4f));
    }

    @Test
    void landingRestoresTheGroundedDeadzoneHeight() {
        Player player = createPlayerAt(12f, 12f);
        playerCamera.snapToTarget();

        float resting = camera().position.y;
        player.setPosition(12f, 14f);
        run(2f);

        assertThat(camera().position.y).isCloseTo(resting, within(1e-4f));

        ground(player);
        run(4f);

        assertThat(camera().position.y)
            .isCloseTo(14f + VERTICAL_BIAS - Deadzone.HALF_HEIGHT, within(1e-3f));
    }
}
