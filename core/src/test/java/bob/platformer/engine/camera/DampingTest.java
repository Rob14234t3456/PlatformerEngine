package bob.platformer.engine.camera;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class DampingTest {

    private static final float STIFFNESS = 6f;

    @Test
    void convergesToTheSameValueRegardlessOfStepSize() {
        float single = step(0f, 1f, 1, 1f);
        float sixtyHz = step(0f, 1f, 60, 1f / 60f);
        float twoFortyHz = step(0f, 1f, 240, 1f / 240f);

        assertThat(sixtyHz).isCloseTo(single, within(1e-4f));
        assertThat(twoFortyHz).isCloseTo(single, within(1e-4f));
    }

    @Test
    void zeroDeltaLeavesTheValueExactlyUnchanged() {
        assertThat(Damping.towards(3f, 10f, STIFFNESS, 0f)).isEqualTo(3f);
    }

    @Test
    void zeroStiffnessLeavesTheValueExactlyUnchanged() {
        assertThat(Damping.towards(3f, 10f, 0f, 1f / 60f)).isEqualTo(3f);
    }

    @Test
    void neverOvershootsTheTargetForLargeDeltaOrLargeStiffness() {
        assertThat(Damping.towards(0f, 1f, 1e6f, 1e6f)).isBetween(0f, 1f);
        assertThat(Damping.towards(1f, 0f, 1e6f, 1e6f)).isBetween(0f, 1f);
        assertThat(Damping.factor(1e9f, 1e9f)).isBetween(0f, 1f);
    }

    @Test
    void targetEqualToCurrentIsANoOp() {
        assertThat(Damping.towards(5f, 5f, STIFFNESS, 1f / 60f)).isEqualTo(5f);
    }

    @Test
    void vector2OverloadMutatesInPlaceAndReturnsTheSameInstance() {
        Vector2 current = new Vector2(0f, 0f);
        Vector2 result = Damping.towards(current, new Vector2(10f, 20f), STIFFNESS, 1f / 60f);

        assertThat(result).isSameAs(current);
        assertThat(current.x).isGreaterThan(0f);
        assertThat(current.y).isGreaterThan(0f);
    }

    @Test
    void vector2OverloadConvergesFrameRateIndependently() {
        Vector2 single = new Vector2(0f, 0f);
        Damping.towards(single, new Vector2(1f, 1f), STIFFNESS, 1f);

        Vector2 stepped = new Vector2(0f, 0f);
        for (int i = 0; i < 240; i++) {
            Damping.towards(stepped, new Vector2(1f, 1f), STIFFNESS, 1f / 240f);
        }

        assertThat(stepped.x).isCloseTo(single.x, within(1e-4f));
        assertThat(stepped.y).isCloseTo(single.y, within(1e-4f));
    }

    private static float step(float current, float target, int steps, float delta) {
        float value = current;
        for (int i = 0; i < steps; i++) {
            value = Damping.towards(value, target, STIFFNESS, delta);
        }
        return value;
    }
}
