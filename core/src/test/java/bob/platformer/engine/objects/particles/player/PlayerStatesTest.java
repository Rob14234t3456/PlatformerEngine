package bob.platformer.engine.objects.particles.player;

import org.junit.jupiter.api.Test;

import static bob.platformer.engine.objects.particles.player.PlayMode.LOOP;
import static bob.platformer.engine.objects.particles.player.PlayMode.NORMAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

class PlayerStatesTest {

    @Test
    void idleRegionNameIsCorrect() {
        assertThat(PlayerStates.IDLE.getRegionName()).isEqualTo("playerv3/idle/idle");
    }

    @Test
    void walkingRegionNameIsCorrect() {
        assertThat(PlayerStates.WALKING.getRegionName()).isEqualTo("playerv3/walk/walk");
    }

    @Test
    void jumpingRegionNameIsCorrect() {
        assertThat(PlayerStates.JUMPING.getRegionName()).isEqualTo("playerv3/rise/rise");
    }

    @Test
    void fallingRegionNameIsCorrect() {
        assertThat(PlayerStates.FALLING.getRegionName()).isEqualTo("playerv3/fall/fall");
    }

    @Test
    void eachStateCarriesItsOwnFrameDurationRatherThanOneSharedValue() {
        assertThat(PlayerStates.IDLE.getFrameDuration()).isCloseTo(.11f, offset(1e-6f));
        assertThat(PlayerStates.WALKING.getFrameDuration()).isCloseTo(.11f, offset(1e-6f));
        assertThat(PlayerStates.JUMPING.getFrameDuration()).isCloseTo(.07f, offset(1e-6f));
        assertThat(PlayerStates.FALLING.getFrameDuration()).isCloseTo(.09f, offset(1e-6f));
    }

    @Test
    void onlyTheRiseStateHoldsItsLastFrame() {
        assertThat(PlayerStates.IDLE.getPlayMode()).isEqualTo(LOOP);
        assertThat(PlayerStates.WALKING.getPlayMode()).isEqualTo(LOOP);
        assertThat(PlayerStates.JUMPING.getPlayMode()).isEqualTo(NORMAL);
        assertThat(PlayerStates.FALLING.getPlayMode()).isEqualTo(LOOP);
    }

}
