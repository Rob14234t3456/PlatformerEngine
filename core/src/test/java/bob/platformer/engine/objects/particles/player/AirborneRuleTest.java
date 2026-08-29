package bob.platformer.engine.objects.particles.player;

import org.junit.jupiter.api.Test;

import static bob.platformer.engine.objects.particles.player.AirborneRule.FALL_VELOCITY;
import static bob.platformer.engine.objects.particles.player.AirborneRule.FAST_FALL_VELOCITY;
import static bob.platformer.engine.objects.particles.player.AirborneRule.RISE_VELOCITY;
import static org.assertj.core.api.Assertions.assertThat;

class AirborneRuleTest {

    private final AirborneRule rule = new AirborneRule();

    private static PlayerMotionState airborneAt(float verticalVelocity) {
        return PlayerMotionState.builder()
            .grounded(false)
            .verticalVelocity(verticalVelocity)
            .build();
    }

    @Test
    void groundedMotionIsNotThisRulesBusiness() {
        PlayerMotionState motion = PlayerMotionState.builder()
            .grounded(true)
            .verticalVelocity(-20f)
            .build();

        assertThat(rule.apply(motion)).isNull();
    }

    @Test
    void fallingFasterThanTheFastFallVelocityIsAFastFall() {
        assertThat(rule.apply(airborneAt(FAST_FALL_VELOCITY - .01f))).isEqualTo(AnimationState.FALL_FAST);
    }

    @Test
    void fallingExactlyAtTheFastFallVelocityIsStillAnOrdinaryFall() {
        assertThat(rule.apply(airborneAt(FAST_FALL_VELOCITY))).isEqualTo(AnimationState.FALL);
    }

    @Test
    void fallingJustBelowTheFallVelocityFalls() {
        assertThat(rule.apply(airborneAt(FALL_VELOCITY - .01f))).isEqualTo(AnimationState.FALL);
    }

    @Test
    void fallingExactlyAtTheFallVelocityIsTheApex() {
        assertThat(rule.apply(airborneAt(FALL_VELOCITY))).isEqualTo(AnimationState.APEX);
    }

    @Test
    void hangingMotionlessIsTheApex() {
        assertThat(rule.apply(airborneAt(0f))).isEqualTo(AnimationState.APEX);
    }

    @Test
    void risingExactlyAtTheRiseVelocityIsStillTheApex() {
        assertThat(rule.apply(airborneAt(RISE_VELOCITY))).isEqualTo(AnimationState.APEX);
    }

    @Test
    void risingFasterThanTheRiseVelocityRises() {
        assertThat(rule.apply(airborneAt(RISE_VELOCITY + .01f))).isEqualTo(AnimationState.RISE);
    }

}
