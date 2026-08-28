package bob.platformer.engine.objects.particles.player;

import org.junit.jupiter.api.Test;

import static bob.platformer.engine.objects.particles.player.AnimationState.BOUNCE;
import static bob.platformer.engine.objects.particles.player.AnimationState.FALL;
import static bob.platformer.engine.objects.particles.player.AnimationState.IDLE;
import static bob.platformer.engine.objects.particles.player.AnimationState.IDLE_FIDGET;
import static bob.platformer.engine.objects.particles.player.AnimationState.JUMP_LAUNCH;
import static bob.platformer.engine.objects.particles.player.AnimationState.LAND_HARD;
import static bob.platformer.engine.objects.particles.player.AnimationState.LAND_SOFT;
import static bob.platformer.engine.objects.particles.player.AnimationState.RISE;
import static bob.platformer.engine.objects.particles.player.AnimationState.RUN;
import static bob.platformer.engine.objects.particles.player.AnimationState.WALK;
import static bob.platformer.engine.objects.particles.player.PlayMode.LOOP;
import static bob.platformer.engine.objects.particles.player.PlayMode.LOOP_PINGPONG;
import static bob.platformer.engine.objects.particles.player.PlayMode.NORMAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

class AnimationStateTest {

    @Test
    void idleRegionNameIsCorrect() {
        assertThat(IDLE.getRegionName()).isEqualTo("playerv3/idle/idle");
    }

    @Test
    void walkRegionNameIsCorrect() {
        assertThat(WALK.getRegionName()).isEqualTo("playerv3/walk/walk");
    }

    @Test
    void riseRegionNameIsCorrect() {
        assertThat(RISE.getRegionName()).isEqualTo("playerv3/rise/rise");
    }

    @Test
    void fallRegionNameIsCorrect() {
        assertThat(FALL.getRegionName()).isEqualTo("playerv3/fall/fall");
    }

    @Test
    void eachStateCarriesItsOwnFrameDurationRatherThanOneSharedValue() {
        assertThat(IDLE.getFrameDurations()).containsOnly(.11f);
        assertThat(WALK.getFrameDurations()).containsOnly(.11f);
        assertThat(RUN.getFrameDurations()).containsOnly(.08f);
        assertThat(RISE.getFrameDurations()).containsOnly(.07f);
        assertThat(FALL.getFrameDurations()).containsOnly(.09f);
    }

    @Test
    void aUniformStateStillCarriesOneDurationPerFrame() {
        assertThat(IDLE.getFrameDurations()).hasSize(IDLE.getFrameCount());
        assertThat(FALL.getFrameDurations()).hasSize(FALL.getFrameCount());
    }

    @Test
    void statesThatNeedAcceleratingTimingCarryPerFrameDurations() {
        assertThat(LAND_HARD.getFrameDurations())
            .containsExactly(.035f, .045f, .05f, .05f, .06f, .07f);
        assertThat(JUMP_LAUNCH.getFrameDurations()).containsExactly(.03f, .035f, .045f, .05f);
        assertThat(BOUNCE.getFrameDurations()).containsExactly(.035f, .04f, .05f, .06f);
    }

    @Test
    void mutatingTheReturnedDurationsDoesNotCorruptTheState() {
        float[] durations = LAND_HARD.getFrameDurations();
        durations[0] = 99f;

        assertThat(LAND_HARD.getFrameDurations()[0]).isCloseTo(.035f, offset(1e-6f));
    }

    @Test
    void durationIsTheSumOfThePlayedSequence() {
        assertThat(IDLE.getDuration()).isCloseTo(8 * .11f, offset(1e-5f));
        assertThat(LAND_HARD.getDuration()).isCloseTo(.31f, offset(1e-5f));
        assertThat(AnimationState.APEX.getDuration())
            .as("a ping-pong sequence plays 2n-2 frames")
            .isCloseTo(4 * .08f, offset(1e-5f));
    }

    @Test
    void playModesMatchTheDesignedLoopingBehaviour() {
        assertThat(IDLE.getPlayMode()).isEqualTo(LOOP);
        assertThat(WALK.getPlayMode()).isEqualTo(LOOP);
        assertThat(RISE.getPlayMode()).isEqualTo(NORMAL);
        assertThat(FALL.getPlayMode()).isEqualTo(LOOP);
        assertThat(AnimationState.APEX.getPlayMode()).isEqualTo(LOOP_PINGPONG);
    }

    @Test
    void onlyTheTransientsAreOneShots() {
        assertThat(LAND_SOFT.isOneShot()).isTrue();
        assertThat(LAND_HARD.isOneShot()).isTrue();
        assertThat(JUMP_LAUNCH.isOneShot()).isTrue();
        assertThat(BOUNCE.isOneShot()).isTrue();
        assertThat(IDLE_FIDGET.isOneShot()).isTrue();
        assertThat(IDLE.isOneShot()).isFalse();
        assertThat(WALK.isOneShot()).isFalse();
        assertThat(FALL.isOneShot()).isFalse();
    }

    @Test
    void aLandingIsCutShortByAJumpButNotByOrdinaryLocomotion() {
        assertThat(LAND_SOFT.getInterruptibleBy()).containsExactlyInAnyOrder(JUMP_LAUNCH, BOUNCE);
        assertThat(LAND_HARD.getInterruptibleBy()).containsExactlyInAnyOrder(JUMP_LAUNCH, BOUNCE);
        assertThat(LAND_SOFT.getInterruptibleBy()).doesNotContain(IDLE, WALK, RUN);
    }

    @Test
    void aFidgetIsAbandonedTheMomentAnythingElseHappens() {
        assertThat(IDLE_FIDGET.getInterruptibleBy())
            .contains(WALK, RUN, RISE, FALL, JUMP_LAUNCH, LAND_SOFT)
            .doesNotContain(IDLE, IDLE_FIDGET);
    }

    @Test
    void statesThatAreNotOneShotsHaveNoInterruptSet() {
        assertThat(IDLE.getInterruptibleBy()).isEmpty();
        assertThat(WALK.getInterruptibleBy()).isEmpty();
        assertThat(FALL.getInterruptibleBy()).isEmpty();
    }

    @Test
    void onlyTheTransientsHoldAMinimumTime() {
        assertThat(LAND_SOFT.getMinHold()).isCloseTo(.10f, offset(1e-6f));
        assertThat(LAND_HARD.getMinHold()).isCloseTo(.16f, offset(1e-6f));
        assertThat(JUMP_LAUNCH.getMinHold()).isCloseTo(.12f, offset(1e-6f));
        assertThat(BOUNCE.getMinHold()).isCloseTo(.12f, offset(1e-6f));
        assertThat(IDLE.getMinHold()).isCloseTo(0f, offset(1e-6f));
    }

}
