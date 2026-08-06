package bob.platformer.engine.objects.particles.player;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlayerStatesTest {

    @Test
    void idleRegionNameIsCorrect() {
        assertThat(PlayerStates.IDLE.getRegionName()).isEqualTo("playerv2/idle/idle");
    }

    @Test
    void walkingRegionNameIsCorrect() {
        assertThat(PlayerStates.WALKING.getRegionName()).isEqualTo("playerv2/walking/walking");
    }

    @Test
    void jumpingRegionNameIsCorrect() {
        assertThat(PlayerStates.JUMPING.getRegionName()).isEqualTo("playerv2/jumping/jumping");
    }

    @Test
    void fallingRegionNameIsCorrect() {
        assertThat(PlayerStates.FALLING.getRegionName()).isEqualTo("playerv2/falling/falling");
    }

}
