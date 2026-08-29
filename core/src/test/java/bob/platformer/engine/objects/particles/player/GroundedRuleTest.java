package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GroundedRuleTest {

    private static final Vector2 RIGHT_LEANING_SLOPE = new Vector2(.64f, .77f);

    private final GroundedRule rule = new GroundedRule();

    private static PlayerMotionState.PlayerMotionStateBuilder grounded() {
        return PlayerMotionState.builder()
            .grounded(true)
            .hasContact(true);
    }

    @Test
    void airborneMotionIsNotThisRulesBusiness() {
        assertThat(rule.apply(PlayerMotionState.builder().grounded(false).build())).isNull();
    }

    @Test
    void inputOpposingTheDirectionOfTravelAboveTheSkidRatioSkids() {
        PlayerMotionState motion = grounded()
            .inputDir(-1)
            .tangentSpeed(4.1f)
            .speedRatio(GroundedRule.MIN_SKID_SPEED_RATIO + .01f)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.SKID);
    }

    @Test
    void inputOpposingTheDirectionOfTravelExactlyAtTheSkidRatioDoesNotSkid() {
        PlayerMotionState motion = grounded()
            .inputDir(-1)
            .tangentSpeed(4f)
            .speedRatio(GroundedRule.MIN_SKID_SPEED_RATIO)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.WALK);
    }

    @Test
    void inputAgreeingWithTheDirectionOfTravelNeverSkids() {
        PlayerMotionState motion = grounded()
            .inputDir(1)
            .tangentSpeed(5f)
            .speedRatio(.5f)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.WALK);
    }

    @Test
    void driftingDownASteepSlopeWithoutInputSlides() {
        PlayerMotionState motion = grounded()
            .groundNormal(RIGHT_LEANING_SLOPE)
            .surfaceAngleDeg(GroundedRule.STEEP_SLOPE_DEGREES + .01f)
            .inputDir(0)
            .tangentSpeed(3f)
            .speedRatio(.3f)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.SLIDE);
    }

    @Test
    void driftingWithoutInputExactlyAtTheSteepAngleDoesNotSlide() {
        PlayerMotionState motion = grounded()
            .groundNormal(RIGHT_LEANING_SLOPE)
            .surfaceAngleDeg(GroundedRule.STEEP_SLOPE_DEGREES)
            .inputDir(0)
            .tangentSpeed(3f)
            .speedRatio(.3f)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.WALK);
    }

    @Test
    void climbingASteepSlopeIsNotASlide() {
        PlayerMotionState motion = grounded()
            .groundNormal(RIGHT_LEANING_SLOPE)
            .surfaceAngleDeg(40f)
            .inputDir(0)
            .tangentSpeed(-3f)
            .speedRatio(.3f)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.WALK);
    }

    @Test
    void slidingDownASteepSlopeUnderInputIsNotASlide() {
        PlayerMotionState motion = grounded()
            .groundNormal(RIGHT_LEANING_SLOPE)
            .surfaceAngleDeg(40f)
            .inputDir(1)
            .tangentSpeed(3f)
            .speedRatio(.3f)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.WALK);
    }

    @Test
    void barelyMovingOnASteepSlopeBraces() {
        PlayerMotionState motion = grounded()
            .groundNormal(RIGHT_LEANING_SLOPE)
            .surfaceAngleDeg(40f)
            .inputDir(1)
            .tangentSpeed(.5f)
            .speedRatio(GroundedRule.MAX_BRACE_SPEED_RATIO - .01f)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.SLOPE_BRACE);
    }

    @Test
    void movingExactlyAtTheBraceRatioOnASteepSlopeDoesNotBrace() {
        PlayerMotionState motion = grounded()
            .groundNormal(RIGHT_LEANING_SLOPE)
            .surfaceAngleDeg(40f)
            .inputDir(1)
            .tangentSpeed(1.5f)
            .speedRatio(GroundedRule.MAX_BRACE_SPEED_RATIO)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.WALK);
    }

    @Test
    void barelyMovingOnFlatGroundIsIdleRatherThanABrace() {
        PlayerMotionState motion = grounded()
            .inputDir(1)
            .tangentSpeed(.1f)
            .speedRatio(.01f)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.IDLE);
    }

    @Test
    void exactlyAtTheRunRatioRuns() {
        PlayerMotionState motion = grounded()
            .inputDir(1)
            .tangentSpeed(5.5f)
            .speedRatio(GroundedRule.MIN_RUN_SPEED_RATIO)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.RUN);
    }

    @Test
    void justBelowTheRunRatioWalks() {
        PlayerMotionState motion = grounded()
            .inputDir(1)
            .tangentSpeed(5.4f)
            .speedRatio(GroundedRule.MIN_RUN_SPEED_RATIO - .01f)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.WALK);
    }

    @Test
    void exactlyAtTheWalkRatioWalks() {
        PlayerMotionState motion = grounded()
            .inputDir(1)
            .tangentSpeed(.5f)
            .speedRatio(GroundedRule.MIN_WALK_SPEED_RATIO)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.WALK);
    }

    @Test
    void justBelowTheWalkRatioIsIdle() {
        PlayerMotionState motion = grounded()
            .inputDir(0)
            .tangentSpeed(.4f)
            .speedRatio(GroundedRule.MIN_WALK_SPEED_RATIO - .01f)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.IDLE);
    }

}
