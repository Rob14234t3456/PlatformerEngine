package bob.platformer.engine.camera;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class DeadzoneTest {

    private final Deadzone deadzone = new Deadzone();
    private final Vector2 camera = new Vector2(5f, 3f);
    private final Vector2 out = new Vector2();

    @Test
    void focusAtCameraCentreLeavesCameraUnchanged() {
        Vector2 result = deadzone.solve(camera, camera.x, camera.y, out);

        assertThat(result.x).isEqualTo(camera.x);
        assertThat(result.y).isEqualTo(camera.y);
        assertThat(deadzone.contains(camera, camera.x, camera.y)).isTrue();
    }

    @Test
    void focusStrictlyInsideBoxLeavesCameraUnchanged() {
        float x = camera.x + deadzone.halfWidth * .5f;
        float y = camera.y - deadzone.halfHeight * .5f;

        Vector2 result = deadzone.solve(camera, x, y, out);

        assertThat(result.x).isEqualTo(camera.x);
        assertThat(result.y).isEqualTo(camera.y);
        assertThat(deadzone.contains(camera, x, y)).isTrue();
    }

    @Test
    void focusExactlyOnBoundaryLeavesCameraUnchanged() {
        Vector2 origin = new Vector2(0f, 0f);
        float x = deadzone.halfWidth;
        float y = deadzone.halfHeight;

        Vector2 result = deadzone.solve(origin, x, y, out);

        assertThat(result.x).isEqualTo(0f);
        assertThat(result.y).isEqualTo(0f);
        assertThat(deadzone.contains(origin, x, y)).isTrue();
    }

    @Test
    void breachingRightEdgeMovesTargetRightByBreachAndLeavesYUntouched() {
        float d = 0.4f;
        float x = camera.x + deadzone.halfWidth + d;

        Vector2 result = deadzone.solve(camera, x, camera.y, out);

        assertThat(result.x).isCloseTo(camera.x + d, within(1e-5f));
        assertThat(result.y).isEqualTo(camera.y);
        assertThat(deadzone.contains(camera, x, camera.y)).isFalse();
    }

    @Test
    void breachingLeftEdgeMovesTargetLeftByBreachAndLeavesYUntouched() {
        float d = 0.7f;
        float x = camera.x - deadzone.halfWidth - d;

        Vector2 result = deadzone.solve(camera, x, camera.y, out);

        assertThat(result.x).isCloseTo(camera.x - d, within(1e-5f));
        assertThat(result.y).isEqualTo(camera.y);
    }

    @Test
    void breachingTopEdgeMovesTargetUpByBreachAndLeavesXUntouched() {
        float d = 0.25f;
        float y = camera.y + deadzone.halfHeight + d;

        Vector2 result = deadzone.solve(camera, camera.x, y, out);

        assertThat(result.y).isCloseTo(camera.y + d, within(1e-5f));
        assertThat(result.x).isEqualTo(camera.x);
    }

    @Test
    void breachingBottomEdgeMovesTargetDownByBreachAndLeavesXUntouched() {
        float d = 1.3f;
        float y = camera.y - deadzone.halfHeight - d;

        Vector2 result = deadzone.solve(camera, camera.x, y, out);

        assertThat(result.y).isCloseTo(camera.y - d, within(1e-5f));
        assertThat(result.x).isEqualTo(camera.x);
    }

    @Test
    void diagonalBreachMovesEachAxisIndependentlyByItsOwnBreach() {
        float dx = 0.5f;
        float dy = 2f;
        float x = camera.x + deadzone.halfWidth + dx;
        float y = camera.y - deadzone.halfHeight - dy;

        Vector2 result = deadzone.solve(camera, x, y, out);

        assertThat(result.x).isCloseTo(camera.x + dx, within(1e-5f));
        assertThat(result.y).isCloseTo(camera.y - dy, within(1e-5f));

        float moved = result.dst(camera);
        assertThat(moved).isLessThanOrEqualTo(Math.abs(dx) + Math.abs(dy) + 1e-5f);
    }

    @Test
    void zeroHalfExtentsTrackFocusExactly() {
        Deadzone tight = new Deadzone(0f, 0f);
        Vector2 result = tight.solve(camera, 9f, -2f, out);

        assertThat(result.x).isCloseTo(9f, within(1e-5f));
        assertThat(result.y).isCloseTo(-2f, within(1e-5f));
    }

    @Test
    void solveWritesIntoOutAndAllocatesNothing() {
        for (int i = 0; i < 1000; i++) {
            Vector2 result = deadzone.solve(camera, camera.x + i, camera.y - i, out);
            assertThat(result).isSameAs(out);
        }
    }
}
