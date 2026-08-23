package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import org.junit.jupiter.api.Test;

import java.util.List;

import static bob.platformer.engine.objects.particles.player.PlayMode.LOOP;
import static bob.platformer.engine.objects.particles.player.PlayMode.LOOP_PINGPONG;
import static bob.platformer.engine.objects.particles.player.PlayMode.NORMAL;
import static java.util.List.of;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.data.Offset.offset;

class AnimationClipTest {

    private final TextureRegion first = new TextureRegion();
    private final TextureRegion second = new TextureRegion();
    private final TextureRegion third = new TextureRegion();

    private final List<TextureRegion> threeFrames = of(first, second, third);

    @Test
    void aUniformClipGivesEveryFrameTheSameDuration() {
        AnimationClip clip = AnimationClip.uniform(LOOP, threeFrames, .1f);

        assertThat(clip.getFrameCount()).isEqualTo(3);
        assertThat(clip.getFrameDuration(0)).isCloseTo(.1f, offset(1e-6f));
        assertThat(clip.getFrameDuration(1)).isCloseTo(.1f, offset(1e-6f));
        assertThat(clip.getFrameDuration(2)).isCloseTo(.1f, offset(1e-6f));
        assertThat(clip.getDuration()).isCloseTo(.3f, offset(1e-6f));
    }

    @Test
    void aPerFrameClipKeepsEachFrameSOwnDuration() {
        AnimationClip clip = AnimationClip.perFrame(NORMAL, of(first, second, third, first, second, third),
            .035f, .045f, .05f, .05f, .06f, .07f);

        assertThat(clip.getFrameCount()).isEqualTo(6);
        assertThat(clip.getFrameDuration(0)).isCloseTo(.035f, offset(1e-6f));
        assertThat(clip.getFrameDuration(5)).isCloseTo(.07f, offset(1e-6f));
        assertThat(clip.getDuration()).isCloseTo(.31f, offset(1e-5f));
    }

    @Test
    void aUniformClipWalksItsFramesInOrder() {
        AnimationClip clip = AnimationClip.uniform(LOOP, threeFrames, .1f);

        assertThat(clip.frameIndexAt(0f)).isZero();
        assertThat(clip.frameIndexAt(.05f)).isZero();
        assertThat(clip.frameIndexAt(.15f)).isEqualTo(1);
        assertThat(clip.frameIndexAt(.25f)).isEqualTo(2);
    }

    @Test
    void aFrameBoundaryBelongsToTheFrameItStarts() {
        AnimationClip clip = AnimationClip.uniform(LOOP, threeFrames, .1f);

        assertThat(clip.frameIndexAt(.1f)).isEqualTo(1);
        assertThat(clip.frameIndexAt(.2f)).isEqualTo(2);
    }

    @Test
    void aPerFrameClipSwitchesOnItsOwnUnevenBoundaries() {
        AnimationClip clip = AnimationClip.perFrame(NORMAL, threeFrames, .03f, .2f, .05f);

        assertThat(clip.frameIndexAt(.029f)).isZero();
        assertThat(clip.frameIndexAt(.03f)).isEqualTo(1);
        assertThat(clip.frameIndexAt(.22f)).isEqualTo(1);
        assertThat(clip.frameIndexAt(.23f)).isEqualTo(2);
    }

    @Test
    void anElapsedTimeAtOrBeforeZeroShowsTheFirstFrame() {
        AnimationClip clip = AnimationClip.uniform(LOOP, threeFrames, .1f);

        assertThat(clip.frameIndexAt(0f)).isZero();
        assertThat(clip.frameIndexAt(-1f)).isZero();
    }

    @Test
    void aNormalClipHoldsItsLastFramePastTheEnd() {
        AnimationClip clip = AnimationClip.uniform(NORMAL, threeFrames, .1f);

        assertThat(clip.frameIndexAt(.3f)).isEqualTo(2);
        assertThat(clip.frameIndexAt(5f)).isEqualTo(2);
        assertThat(clip.frameAt(5f)).isSameAs(third);
    }

    @Test
    void aLoopingClipWrapsBackToTheFirstFramePastTheEnd() {
        AnimationClip clip = AnimationClip.uniform(LOOP, threeFrames, .1f);

        assertThat(clip.frameIndexAt(.3f)).isZero();
        assertThat(clip.frameIndexAt(.35f)).isZero();
        assertThat(clip.frameIndexAt(.45f)).isEqualTo(1);
        assertThat(clip.frameIndexAt(3.05f)).isZero();
    }

    @Test
    void aPingPongClipRunsForwardsThenBackWithoutRepeatingTheEnds() {
        AnimationClip clip = AnimationClip.uniform(LOOP_PINGPONG, threeFrames, .08f);

        assertThat(indicesOver(clip, .08f, 8)).containsExactly(0, 1, 2, 1, 0, 1, 2, 1);
        assertThat(clip.getDuration()).isCloseTo(.32f, offset(1e-6f));
    }

    @Test
    void aPingPongClipOfOneFrameStaysOnThatFrame() {
        AnimationClip clip = AnimationClip.uniform(LOOP_PINGPONG, of(first), .08f);

        assertThat(indicesOver(clip, .08f, 3)).containsExactly(0, 0, 0);
        assertThat(clip.getDuration()).isCloseTo(.08f, offset(1e-6f));
    }

    @Test
    void aPingPongClipCountsTheReturnLegInItsDuration() {
        AnimationClip clip = AnimationClip.perFrame(LOOP_PINGPONG, threeFrames, .1f, .2f, .4f);

        assertThat(clip.getDuration()).isCloseTo(.9f, offset(1e-5f));
    }

    @Test
    void onlyANonLoopingClipEverReportsItselfFinished() {
        AnimationClip oneShot = AnimationClip.uniform(NORMAL, threeFrames, .1f);
        AnimationClip looping = AnimationClip.uniform(LOOP, threeFrames, .1f);

        assertThat(oneShot.isFinishedAt(.29f)).isFalse();
        assertThat(oneShot.isFinishedAt(.3f)).isTrue();
        assertThat(oneShot.isFinishedAt(9f)).isTrue();
        assertThat(looping.isFinishedAt(9f)).isFalse();
    }

    @Test
    void framesAreReadBackByIndex() {
        AnimationClip clip = AnimationClip.uniform(LOOP, threeFrames, .1f);

        assertThat(clip.getFrame(0)).isSameAs(first);
        assertThat(clip.getFrame(2)).isSameAs(third);
        assertThat(clip.frameAt(.15f)).isSameAs(second);
        assertThat(clip.getPlayMode()).isEqualTo(LOOP);
    }

    @Test
    void aClipNeedsAtLeastOneFrame() {
        assertThatThrownBy(() -> AnimationClip.uniform(LOOP, of(), .1f))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("at least one frame");
    }

    @Test
    void aPerFrameClipNeedsOneDurationPerFrame() {
        assertThatThrownBy(() -> AnimationClip.perFrame(LOOP, threeFrames, .1f, .1f))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("3");
    }

    @Test
    void frameDurationsMustBePositive() {
        assertThatThrownBy(() -> AnimationClip.uniform(LOOP, threeFrames, 0f))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("positive");
    }

    @Test
    void aClipDoesNotAliasTheDurationsItWasBuiltFrom() {
        float[] durations = {.1f, .2f, .3f};
        AnimationClip clip = AnimationClip.perFrame(LOOP, threeFrames, durations);

        durations[0] = 9f;

        assertThat(clip.getFrameDuration(0)).isCloseTo(.1f, offset(1e-6f));
    }

    private static int[] indicesOver(AnimationClip clip, float step, int steps) {
        int[] indices = new int[steps];
        for (int i = 0; i < steps; i++) {
            indices[i] = clip.frameIndexAt((i * step) + (step / 2f));
        }
        return indices;
    }

}
