package bob.platformer.engine.objects.particles.player;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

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

}
