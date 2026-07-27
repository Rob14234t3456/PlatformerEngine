package bob.platformer.engine;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PhysicsConstantsTest {

    @Test
    void gravityMatchesDocumentedValue() {
        assertThat(PhysicsConstants.GRAVITY.getValue()).isCloseTo(-12f, within(0.0001f));
    }

    @Test
    void airResistanceMatchesDocumentedValue() {
        assertThat(PhysicsConstants.AIR_RESISTANCE.getValue()).isCloseTo(1f, within(0.0001f));
    }

    @Test
    void defaultFrictionMatchesDocumentedValue() {
        assertThat(PhysicsConstants.DEFAULT_FRICTION.getValue()).isCloseTo(.005f, within(0.0001f));
    }

}
