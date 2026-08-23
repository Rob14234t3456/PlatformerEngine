package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import org.junit.jupiter.api.Test;

import static bob.platformer.engine.objects.particles.player.PlayMode.LOOP;
import static bob.platformer.engine.objects.particles.player.PlayMode.NORMAL;
import static java.util.List.of;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

class AnimationPlayerTest {

    private final TextureRegion first = new TextureRegion();
    private final TextureRegion second = new TextureRegion();
    private final TextureRegion third = new TextureRegion();

    private final AnimationClip looping = AnimationClip.uniform(LOOP, of(first, second, third), .1f);
    private final AnimationClip oneShot = AnimationClip.uniform(NORMAL, of(third, second), .1f);

    private final AnimationPlayer player = new AnimationPlayer();

    @Test
    void aFreshPlayerHasNoClipAndAStoppedClock() {
        assertThat(player.getClip()).isNull();
        assertThat(player.getElapsed()).isZero();
        assertThat(player.isFinished()).isFalse();
    }

    @Test
    void advancingAccumulatesTheDeltasOntoTheClock() {
        player.setClip(looping);

        player.advance(.04f);
        player.advance(.03f);

        assertThat(player.getElapsed()).isCloseTo(.07f, offset(1e-6f));
    }

    @Test
    void theCurrentFrameFollowsTheClock() {
        player.setClip(looping);

        assertThat(player.getCurrentFrameIndex()).isZero();
        assertThat(player.getCurrentFrame()).isSameAs(first);

        player.advance(.15f);

        assertThat(player.getCurrentFrameIndex()).isEqualTo(1);
        assertThat(player.getCurrentFrame()).isSameAs(second);
    }

    @Test
    void changingTheClipRestartsTheClockRatherThanDroppingIntoTheMiddle() {
        player.setClip(looping);
        player.advance(.25f);
        assertThat(player.getCurrentFrameIndex()).isEqualTo(2);

        player.setClip(oneShot);

        assertThat(player.getElapsed()).isZero();
        assertThat(player.getCurrentFrame()).isSameAs(third);
    }

    @Test
    void reSettingTheSameClipLeavesTheClockRunning() {
        player.setClip(looping);
        player.advance(.15f);

        player.setClip(looping);

        assertThat(player.getElapsed()).isCloseTo(.15f, offset(1e-6f));
        assertThat(player.getCurrentFrameIndex()).isEqualTo(1);
    }

    @Test
    void restartingSendsTheClipBackToItsFirstFrame() {
        player.setClip(looping);
        player.advance(.25f);

        player.restart();

        assertThat(player.getElapsed()).isZero();
        assertThat(player.getCurrentFrame()).isSameAs(first);
    }

    @Test
    void aOneShotReportsItselfFinishedOnlyOnceItsLastFrameHasPlayedOut() {
        player.setClip(oneShot);

        player.advance(.19f);
        assertThat(player.isFinished()).isFalse();

        player.advance(.02f);
        assertThat(player.isFinished()).isTrue();
        assertThat(player.getCurrentFrame()).isSameAs(second);
    }

    @Test
    void aLoopingClipIsNeverFinished() {
        player.setClip(looping);

        player.advance(30f);

        assertThat(player.isFinished()).isFalse();
    }

    @Test
    void switchingAwayFromAFinishedOneShotClearsTheFinishedFlag() {
        player.setClip(oneShot);
        player.advance(1f);
        assertThat(player.isFinished()).isTrue();

        player.setClip(looping);

        assertThat(player.isFinished()).isFalse();
        assertThat(player.getClip()).isSameAs(looping);
    }

}
