package bob.platformer.engine.objects.particles.player;

import org.junit.jupiter.api.Test;

import static bob.platformer.engine.objects.particles.player.FacingLatch.FACING_LEFT;
import static org.assertj.core.api.Assertions.assertThat;

class AnimationStateSelectorTest {

    private static final float FRAME = .016f;

    private final AnimationStateSelector selector = new AnimationStateSelector();

    private static PlayerMotionState.PlayerMotionStateBuilder standingStill() {
        return PlayerMotionState.builder()
            .grounded(true)
            .hasContact(true)
            .gravityAlignment(1f);
    }

    private static PlayerMotionState.PlayerMotionStateBuilder airborneAt(float verticalVelocity) {
        return PlayerMotionState.builder()
            .grounded(false)
            .verticalVelocity(verticalVelocity);
    }

    private AnimationState settleOntoTheGround() {
        selector.select(standingStill().build(), FRAME);
        return selector.select(standingStill().build(), .2f);
    }

    @Test
    void touchingTheGroundForTheFirstTimeLands() {
        assertThat(selector.select(standingStill().build(), FRAME)).isEqualTo(AnimationState.LAND_SOFT);
    }

    @Test
    void aLandingHoldsAgainstIdleUntilItsHoldElapses() {
        selector.select(standingStill().build(), FRAME);

        assertThat(selector.select(standingStill().build(), .05f)).isEqualTo(AnimationState.LAND_SOFT);
    }

    @Test
    void aLandingGivesWayToIdleOnceItsHoldElapses() {
        assertThat(settleOntoTheGround()).isEqualTo(AnimationState.IDLE);
    }

    @Test
    void aJumpCutsALandingShortWithoutWaitingOutItsHold() {
        selector.select(standingStill().build(), FRAME);

        PlayerMotionState jumping = airborneAt(9f).jumpFired(true).build();

        assertThat(selector.select(jumping, FRAME)).isEqualTo(AnimationState.JUMP_LAUNCH);
    }

    @Test
    void aJumpLaunchFiresOnceAndThenGivesWayToTheRise() {
        PlayerMotionState jumping = airborneAt(9f).jumpFired(true).build();
        selector.select(jumping, FRAME);

        assertThat(selector.select(jumping, .2f)).isEqualTo(AnimationState.RISE);
    }

    @Test
    void fallingWithoutContactFalls() {
        assertThat(selector.select(airborneAt(-5f).build(), FRAME)).isEqualTo(AnimationState.FALL);
    }

    @Test
    void fallingAgainstAWallSlidesRatherThanFalls() {
        PlayerMotionState motion = airborneAt(-5f)
            .hasContact(true)
            .gravityAlignment(0f)
            .build();

        assertThat(selector.select(motion, FRAME)).isEqualTo(AnimationState.WALL_SLIDE);
    }

    @Test
    void runningOnTheGroundRunsOnceTheLandingClears() {
        settleOntoTheGround();

        PlayerMotionState running = standingStill()
            .inputDir(1)
            .tangentSpeed(8f)
            .speedRatio(.8f)
            .build();

        assertThat(selector.select(running, FRAME)).isEqualTo(AnimationState.RUN);
    }

    @Test
    void standingStillLongEnoughPromotesIdleToAFidget() {
        settleOntoTheGround();

        assertThat(selector.select(standingStill().build(), 3.7f)).isEqualTo(AnimationState.IDLE);
        assertThat(selector.select(standingStill().build(), .2f)).isEqualTo(AnimationState.IDLE_FIDGET);
    }

    @Test
    void aFidgetPlaysOutAndReturnsToIdleWithoutImmediatelyRepeating() {
        settleOntoTheGround();
        selector.select(standingStill().build(), 3.9f);

        assertThat(selector.select(standingStill().build(), .69f)).isEqualTo(AnimationState.IDLE_FIDGET);
        assertThat(selector.select(standingStill().build(), .02f)).isEqualTo(AnimationState.IDLE);
        assertThat(selector.select(standingStill().build(), .02f)).isEqualTo(AnimationState.IDLE);
    }

    @Test
    void aFidgetIsCutShortByAnyRealMovement() {
        settleOntoTheGround();
        selector.select(standingStill().build(), 3.9f);

        PlayerMotionState running = standingStill()
            .inputDir(1)
            .tangentSpeed(8f)
            .speedRatio(.8f)
            .build();

        assertThat(selector.select(running, FRAME)).isEqualTo(AnimationState.RUN);
    }

    @Test
    void theSelectedStateIsAlsoReadableAfterwards() {
        AnimationState selected = selector.select(airborneAt(-5f).build(), FRAME);

        assertThat(selector.getCurrent()).isEqualTo(selected);
    }

    @Test
    void facingIsLatchedFromTheSameMotionSnapshot() {
        selector.select(standingStill().inputDir(-1).build(), FRAME);

        assertThat(selector.getFacing()).isEqualTo(FACING_LEFT);
    }

}
