package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import static bob.platformer.engine.objects.particles.player.Player.MOVE_SPEED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static testsupport.Grounding.ground;

class LookAheadLeadTest extends AcceptanceTest {

    private static final float LEAD_AT_FULL_RUN = 2f;
    private static final float STEP = 1f / 60f;
    private static final float SETTLE_SECONDS = 2f;
    private static final float TRAVEL_SECONDS = 1.5f;

    private Viewport viewport;
    private PlayerCamera playerCamera;
    private Player player;

    @BeforeEach
    void createCameraAndPlayer() {
        Gdx.gl = mock(GL20.class);
        Gdx.graphics = mock(Graphics.class);
        when(Gdx.graphics.getDeltaTime()).thenReturn(STEP);

        player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        player.setVelocity(0f, 0f);
        ground(player);

        newCamera();
    }

    private void newCamera() {
        viewport = new ExtendViewport(12, 8);
        viewport.update(1200, 800, true);
        playerCamera = new PlayerCamera(viewport);
    }

    private Camera camera() {
        return viewport.getCamera();
    }

    private void run(float startX, float velocityX, float delta) {
        newCamera();
        player.setPosition(startX, 12f);
        camera().position.set(startX, 12f, 0f);
        camera().update();

        for (int i = 0; i < Math.round(SETTLE_SECONDS / delta); i++) {
            player.setVelocity(velocityX, 0f);
            playerCamera.update(delta);
        }
        for (int i = 0; i < Math.round(TRAVEL_SECONDS / delta); i++) {
            player.setPosition(player.getX() + velocityX * delta, player.getY());
            player.setVelocity(velocityX, 0f);
            playerCamera.update(delta);
        }
    }

    private float leadAfterRunning(float startX, float velocityX, float delta) {
        run(startX, velocityX, delta);
        return (camera().position.x - player.getX()) * Math.signum(velocityX);
    }

    private float lookAheadOffsetAfterRunning(float startX, float velocityX) {
        run(startX, velocityX, STEP);
        return playerCamera.getFocus().x - player.getX();
    }

    private float expectedLead(float velocityX) {
        float speedRatio = Math.abs(velocityX) / MOVE_SPEED;
        return speedRatio * LEAD_AT_FULL_RUN - (1f - speedRatio) * Deadzone.HALF_WIDTH;
    }

    @Test
    void aSustainedRunToTheRightLeavesTheCameraAheadOfThePlayer() {
        float lead = leadAfterRunning(10f, MOVE_SPEED, STEP);

        assertThat(lead).isPositive();
        assertThat(lead).isCloseTo(LEAD_AT_FULL_RUN, within(.15f));
    }

    @Test
    void aSustainedRunToTheLeftLeavesTheCameraAheadOfThePlayer() {
        float lead = leadAfterRunning(30f, -MOVE_SPEED, STEP);

        assertThat(lead).isPositive();
        assertThat(lead).isCloseTo(LEAD_AT_FULL_RUN, within(.15f));
    }

    @Test
    void theLeadKeepsGrowingWithSpeedRatherThanSaturatingBelowAFullRun() {
        float halfSpeedLead = leadAfterRunning(10f, MOVE_SPEED * .5f, STEP);
        float threeQuarterSpeedLead = leadAfterRunning(10f, MOVE_SPEED * .75f, STEP);

        assertThat(halfSpeedLead).isCloseTo(expectedLead(MOVE_SPEED * .5f), within(.15f));
        assertThat(threeQuarterSpeedLead).isCloseTo(expectedLead(MOVE_SPEED * .75f), within(.15f));
        assertThat(threeQuarterSpeedLead).isGreaterThan(halfSpeedLead);
    }

    @Test
    void theLookAheadOffsetItselfStaysProportionalToSpeedBelowAFullRun() {
        float halfSpeedOffset = lookAheadOffsetAfterRunning(10f, MOVE_SPEED * .5f);
        float fullSpeedOffset = lookAheadOffsetAfterRunning(10f, MOVE_SPEED);

        assertThat(halfSpeedOffset).isCloseTo(fullSpeedOffset * .5f, within(1e-2f));
    }

    @Test
    void theSteadyStateLeadIsTheSameAtSixtyAndTwoHundredAndFortyHertz() {
        float coarse = leadAfterRunning(10f, MOVE_SPEED, 1f / 60f);
        float fine = leadAfterRunning(10f, MOVE_SPEED, 1f / 240f);

        assertThat(fine).isCloseTo(coarse, within(.1f));
    }
}
