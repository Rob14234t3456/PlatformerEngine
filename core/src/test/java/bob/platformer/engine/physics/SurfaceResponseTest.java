package bob.platformer.engine.physics;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SurfaceResponseTest {

    private static final float TOLERANCE = 1e-5f;

    private final SurfaceResponse surfaceResponse = new SurfaceResponse();

    private Vector2 deflectOnFloor(float vx, float vy, float friction, float bounce) {
        return surfaceResponse.deflect(vx, vy, 0f, 0f, 10f, 0f, friction, bounce);
    }

    @Test
    void aFrictionlessNonBouncySurfaceKeepsOnlyTheTangentialComponent() {
        Vector2 deflected = deflectOnFloor(3f, -4f, 0f, 0f);

        assertThat(deflected.x).isCloseTo(3f, within(TOLERANCE));
        assertThat(deflected.y).isCloseTo(0f, within(TOLERANCE));
    }

    @Test
    void fullBounceMirrorsTheVelocityAcrossTheSurfaceNormal() {
        Vector2 deflected = deflectOnFloor(3f, -4f, 0f, 1f);

        assertThat(deflected.x).isCloseTo(3f, within(TOLERANCE));
        assertThat(deflected.y).isCloseTo(4f, within(TOLERANCE));
    }

    @Test
    void fullBounceAgreesWithTheReflectionFormula() {
        float vx = 3f;
        float vy = -4f;
        float normalX = 0f;
        float normalY = 1f;
        float dot = (vx * normalX) + (vy * normalY);

        Vector2 deflected = deflectOnFloor(vx, vy, 0f, 1f);

        assertThat(deflected.x).isCloseTo(vx - (2f * dot * normalX), within(TOLERANCE));
        assertThat(deflected.y).isCloseTo(vy - (2f * dot * normalY), within(TOLERANCE));
    }

    @Test
    void fullBounceStraightDownOntoAFlatFloorGoesStraightUp() {
        Vector2 deflected = deflectOnFloor(0f, -9f, 0f, 1f);

        assertThat(deflected.x).isCloseTo(0f, within(TOLERANCE));
        assertThat(deflected.y).isCloseTo(9f, within(TOLERANCE));
    }

    @Test
    void fullBounceIntoASurfaceAtFortyFiveDegreesTurnsLeftwardMotionUpward() {
        Vector2 deflected = surfaceResponse.deflect(-1f, 0f, 0f, 0f, 1f, -1f, 0f, 1f);

        assertThat(deflected.x).isCloseTo(0f, within(TOLERANCE));
        assertThat(deflected.y).isCloseTo(1f, within(TOLERANCE));
    }

    @Test
    void halfBounceReturnsHalfOfTheNormalComponent() {
        Vector2 deflected = deflectOnFloor(3f, -4f, 0f, 0.5f);

        assertThat(deflected.x).isCloseTo(3f, within(TOLERANCE));
        assertThat(deflected.y).isCloseTo(2f, within(TOLERANCE));
    }

    @Test
    void fullFrictionKillsTheTangentialComponent() {
        Vector2 deflected = deflectOnFloor(3f, -4f, 1f, 0f);

        assertThat(deflected.x).isCloseTo(0f, within(TOLERANCE));
        assertThat(deflected.y).isCloseTo(0f, within(TOLERANCE));
    }

    @Test
    void partialFrictionScalesOnlyTheTangentialComponent() {
        Vector2 deflected = deflectOnFloor(4f, -4f, 0.25f, 1f);

        assertThat(deflected.x).isCloseTo(3f, within(TOLERANCE));
        assertThat(deflected.y).isCloseTo(4f, within(TOLERANCE));
    }

    @Test
    void edgeDirectionDoesNotChangeTheResult() {
        Vector2 forwards = deflectOnFloor(3f, -4f, 0.25f, 0.5f);
        float forwardsX = forwards.x;
        float forwardsY = forwards.y;

        Vector2 backwards = surfaceResponse.deflect(3f, -4f, 10f, 0f, 0f, 0f, 0.25f, 0.5f);

        assertThat(backwards.x).isCloseTo(forwardsX, within(TOLERANCE));
        assertThat(backwards.y).isCloseTo(forwardsY, within(TOLERANCE));
    }

    @Test
    void velocityAlreadyParallelToTheSurfaceIsUnchanged() {
        Vector2 deflected = deflectOnFloor(6f, 0f, 0f, 1f);

        assertThat(deflected.x).isCloseTo(6f, within(TOLERANCE));
        assertThat(deflected.y).isCloseTo(0f, within(TOLERANCE));
    }

    @Test
    void theReturnedVectorIsTheSameInstanceReusedAcrossCalls() {
        Vector2 first = deflectOnFloor(3f, -4f, 0f, 0f);
        Vector2 second = deflectOnFloor(1f, -1f, 0f, 0f);

        assertThat(second).isSameAs(first);
        assertThat(second.x).isCloseTo(1f, within(TOLERANCE));
        assertThat(second.y).isCloseTo(0f, within(TOLERANCE));
    }

}
