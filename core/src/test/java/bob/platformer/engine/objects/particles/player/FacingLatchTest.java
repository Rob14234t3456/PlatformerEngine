package bob.platformer.engine.objects.particles.player;

import org.junit.jupiter.api.Test;

import static bob.platformer.engine.objects.particles.player.FacingLatch.FACING_LEFT;
import static bob.platformer.engine.objects.particles.player.FacingLatch.FACING_RIGHT;
import static bob.platformer.engine.objects.particles.player.FacingLatch.MIN_FACING_SPEED_RATIO;
import static org.assertj.core.api.Assertions.assertThat;

class FacingLatchTest {

    private final FacingLatch latch = new FacingLatch();

    private static PlayerMotionState motion(int inputDir, float tangentSpeed, float speedRatio) {
        return PlayerMotionState.builder()
            .inputDir(inputDir)
            .tangentSpeed(tangentSpeed)
            .speedRatio(speedRatio)
            .build();
    }

    @Test
    void aFreshLatchFacesRight() {
        assertThat(latch.getFacing()).isEqualTo(FACING_RIGHT);
    }

    @Test
    void driftingBackwardsBelowTheSpeedThresholdDoesNotFlipTheLatch() {
        float facing = latch.update(motion(0, -5f, MIN_FACING_SPEED_RATIO));

        assertThat(facing).isEqualTo(FACING_RIGHT);
    }

    @Test
    void driftingBackwardsAboveTheSpeedThresholdFlipsTheLatch() {
        float facing = latch.update(motion(0, -5f, MIN_FACING_SPEED_RATIO + .01f));

        assertThat(facing).isEqualTo(FACING_LEFT);
    }

    @Test
    void opposingInputFlipsTheLatchEvenAtAStandstill() {
        float facing = latch.update(motion(-1, 0f, 0f));

        assertThat(facing).isEqualTo(FACING_LEFT);
    }

    @Test
    void inputWinsOverMomentumStillCarryingTheOtherWay() {
        latch.update(motion(0, -8f, .8f));

        float facing = latch.update(motion(1, -8f, .8f));

        assertThat(facing).isEqualTo(FACING_RIGHT);
    }

    @Test
    void skiddingAgainstHeldInputDoesNotOscillateFrameToFrame() {
        for (int frame = 0; frame < 5; frame++) {
            assertThat(latch.update(motion(1, -8f, .8f))).isEqualTo(FACING_RIGHT);
        }
    }

    @Test
    void aStandstillWithNoInputHoldsWhicheverWayTheLatchWasFacing() {
        latch.update(motion(-1, 0f, 0f));

        float facing = latch.update(motion(0, 0f, 0f));

        assertThat(facing).isEqualTo(FACING_LEFT);
    }

    @Test
    void runningRightAfterFacingLeftFlipsBack() {
        latch.update(motion(-1, -8f, .8f));

        float facing = latch.update(motion(0, 8f, .8f));

        assertThat(facing).isEqualTo(FACING_RIGHT);
    }

}
