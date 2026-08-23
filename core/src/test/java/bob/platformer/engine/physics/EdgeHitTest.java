package bob.platformer.engine.physics;

import bob.platformer.engine.ecs.EdgeBlockRef;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class EdgeHitTest {

    @Test
    void setStoresEveryField() {
        EdgeBlockRef block = new EdgeBlockRef(3, 4);
        EdgeHit hit = new EdgeHit();

        hit.set(5, block, 0.25f, 1.5f, -2.5f, 7f, -8f);

        assertThat(hit.edge).isEqualTo(5);
        assertThat(hit.block).isSameAs(block);
        assertThat(hit.fraction).isCloseTo(0.25f, within(1e-6f));
        assertThat(hit.pointX).isCloseTo(1.5f, within(1e-6f));
        assertThat(hit.pointY).isCloseTo(-2.5f, within(1e-6f));
        assertThat(hit.relativeVx).isCloseTo(7f, within(1e-6f));
        assertThat(hit.relativeVy).isCloseTo(-8f, within(1e-6f));
    }

    @Test
    void setOverwritesAPreviousHitRatherThanMergingWithIt() {
        EdgeBlockRef first = new EdgeBlockRef(0, 1);
        EdgeBlockRef second = new EdgeBlockRef(9, 2);
        EdgeHit hit = new EdgeHit();
        hit.set(5, first, 0.25f, 1.5f, -2.5f, 7f, -8f);

        hit.set(11, second, 0.75f, -4f, 6f, 0f, 3f);

        assertThat(hit.edge).isEqualTo(11);
        assertThat(hit.block).isSameAs(second);
        assertThat(hit.fraction).isCloseTo(0.75f, within(1e-6f));
        assertThat(hit.pointX).isCloseTo(-4f, within(1e-6f));
        assertThat(hit.pointY).isCloseTo(6f, within(1e-6f));
        assertThat(hit.relativeVx).isCloseTo(0f, within(1e-6f));
        assertThat(hit.relativeVy).isCloseTo(3f, within(1e-6f));
    }

    @Test
    void aFreshHitStartsZeroedWithNoBlock() {
        EdgeHit hit = new EdgeHit();

        assertThat(hit.edge).isZero();
        assertThat(hit.block).isNull();
        assertThat(hit.fraction).isZero();
        assertThat(hit.pointX).isZero();
        assertThat(hit.pointY).isZero();
        assertThat(hit.relativeVx).isZero();
        assertThat(hit.relativeVy).isZero();
    }

}
