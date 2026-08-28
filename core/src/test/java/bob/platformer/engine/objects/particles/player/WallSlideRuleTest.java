package bob.platformer.engine.objects.particles.player;

import org.junit.jupiter.api.Test;

import static bob.platformer.engine.objects.particles.player.WallSlideRule.MAX_WALL_GRAVITY_ALIGNMENT;
import static org.assertj.core.api.Assertions.assertThat;

class WallSlideRuleTest {

    private final WallSlideRule rule = new WallSlideRule();

    private static PlayerMotionState.PlayerMotionStateBuilder againstAWall() {
        return PlayerMotionState.builder()
            .grounded(false)
            .hasContact(true)
            .gravityAlignment(0f)
            .verticalVelocity(-4f);
    }

    @Test
    void slidingDownASheerWallIsAWallSlide() {
        assertThat(rule.apply(againstAWall().build())).isEqualTo(AnimationState.WALL_SLIDE);
    }

    @Test
    void slidingJustBelowTheAlignmentLimitIsAWallSlide() {
        PlayerMotionState motion = againstAWall()
            .gravityAlignment(MAX_WALL_GRAVITY_ALIGNMENT - .01f)
            .build();

        assertThat(rule.apply(motion)).isEqualTo(AnimationState.WALL_SLIDE);
    }

    @Test
    void surfacesExactlyAtTheAlignmentLimitAreTooFlatToClingTo() {
        PlayerMotionState motion = againstAWall()
            .gravityAlignment(MAX_WALL_GRAVITY_ALIGNMENT)
            .build();

        assertThat(rule.apply(motion)).isNull();
    }

    @Test
    void ridingAWallUpwardsIsNotAWallSlide() {
        assertThat(rule.apply(againstAWall().verticalVelocity(0f).build())).isNull();
    }

    @Test
    void touchingNothingIsNotAWallSlide() {
        assertThat(rule.apply(againstAWall().hasContact(false).build())).isNull();
    }

}
