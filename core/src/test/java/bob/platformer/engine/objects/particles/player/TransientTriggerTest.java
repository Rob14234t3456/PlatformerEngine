package bob.platformer.engine.objects.particles.player;

import org.junit.jupiter.api.Test;

import static bob.platformer.engine.objects.particles.player.TransientTrigger.HARD_LANDING_IMPACT_SPEED;
import static org.assertj.core.api.Assertions.assertThat;

class TransientTriggerTest {

    private final TransientTrigger trigger = new TransientTrigger();

    private static PlayerMotionState airborne() {
        return PlayerMotionState.builder().grounded(false).build();
    }

    private static PlayerMotionState landingAt(float impactSpeed) {
        return PlayerMotionState.builder()
            .grounded(true)
            .impactSpeed(impactSpeed)
            .build();
    }

    @Test
    void steadyAirborneMotionTriggersNothing() {
        assertThat(trigger.poll(airborne())).isNull();
        assertThat(trigger.poll(airborne())).isNull();
    }

    @Test
    void theFirstGroundedFrameCountsAsALanding() {
        assertThat(trigger.poll(landingAt(0f))).isEqualTo(AnimationState.LAND_SOFT);
    }

    @Test
    void touchingDownGentlyLandsSoftly() {
        trigger.poll(airborne());

        assertThat(trigger.poll(landingAt(HARD_LANDING_IMPACT_SPEED - .01f)))
            .isEqualTo(AnimationState.LAND_SOFT);
    }

    @Test
    void touchingDownAtTheHardLandingSpeedLandsHard() {
        trigger.poll(airborne());

        assertThat(trigger.poll(landingAt(HARD_LANDING_IMPACT_SPEED)))
            .isEqualTo(AnimationState.LAND_HARD);
    }

    @Test
    void landingFiresOnceAndNotAgainWhileStandingStill() {
        trigger.poll(airborne());
        trigger.poll(landingAt(2f));

        assertThat(trigger.poll(landingAt(2f))).isNull();
        assertThat(trigger.poll(landingAt(2f))).isNull();
    }

    @Test
    void landingFiresAgainAfterLeavingTheGround() {
        trigger.poll(airborne());
        trigger.poll(landingAt(2f));
        trigger.poll(airborne());

        assertThat(trigger.poll(landingAt(2f))).isEqualTo(AnimationState.LAND_SOFT);
    }

    @Test
    void jumpingFiresOnceWhileTheFlagStaysSet() {
        PlayerMotionState jumping = PlayerMotionState.builder()
            .grounded(false)
            .jumpFired(true)
            .build();

        assertThat(trigger.poll(jumping)).isEqualTo(AnimationState.JUMP_LAUNCH);
        assertThat(trigger.poll(jumping)).isNull();
    }

    @Test
    void bouncingFiresOnceWhileTheFlagStaysSet() {
        PlayerMotionState bouncing = PlayerMotionState.builder()
            .grounded(false)
            .bounced(true)
            .build();

        assertThat(trigger.poll(bouncing)).isEqualTo(AnimationState.BOUNCE);
        assertThat(trigger.poll(bouncing)).isNull();
    }

    @Test
    void aBounceOntoTheGroundBeatsTheLanding() {
        trigger.poll(airborne());

        PlayerMotionState bouncedLanding = PlayerMotionState.builder()
            .grounded(true)
            .impactSpeed(9f)
            .bounced(true)
            .build();

        assertThat(trigger.poll(bouncedLanding)).isEqualTo(AnimationState.BOUNCE);
    }

}
