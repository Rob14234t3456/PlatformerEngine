package bob.platformer.engine.objects.solids;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class OscillatingSquareTest extends AcceptanceTest {

    @Test
    void constructionSetsBaseSquareVerticesAndPositionOffset() {
        OscillatingSquare square = Solids.createOscillatingSquare();

        List<Vector2> vertices = square.getBaseShape().getVertices();
        assertThat(vertices).hasSize(4);
        assertThat(vertices.get(0)).isEqualTo(new Vector2(0f, 0f));
        assertThat(vertices.get(1)).isEqualTo(new Vector2(0f, 1f));
        assertThat(vertices.get(2)).isEqualTo(new Vector2(1f, 1f));
        assertThat(vertices.get(3)).isEqualTo(new Vector2(1f, 0f));

        assertThat(square.getPosition().x).isCloseTo(3f, within(0.0001f));
        assertThat(square.getPosition().y).isCloseTo(3f, within(0.0001f));
    }

    @Test
    void firstLogicCallSetsVelocityTowardsOrbitTargetAtFrameTimePointZeroOne() {
        OscillatingSquare square = Solids.createOscillatingSquare();

        square.logic();

        float expectedX = (float) Math.cos(Math.PI * 0.01f);
        float expectedY = (float) Math.sin(Math.PI * 0.01f);
        assertThat(square.getVelocity().x).isCloseTo(expectedX, within(0.0001f));
        assertThat(square.getVelocity().y).isCloseTo(expectedY, within(0.0001f));
    }

    @Test
    void logicAdvancesFrameTimeByFixedIncrementModTwo() {
        // frameTime isn't exposed directly; it's pinned here by independently re-running the same
        // (frameTime + .01f) % 2 recurrence the production code uses (including the mod-2 wrap,
        // exercised by calling logic() past the point where frameTime would otherwise exceed 2)
        // and checking that resulting velocity matches the orbit-target formula for that frameTime.
        OscillatingSquare square = Solids.createOscillatingSquare();
        int calls = 250;

        float frameTime = 0f;
        for (int i = 0; i < calls; i++) {
            square.logic();
            frameTime = (frameTime + .01f) % 2;
        }

        Vector2 position = square.getPosition();
        float expectedX = (float) (3 + Math.cos(Math.PI * frameTime)) - position.x;
        float expectedY = (float) (3 + Math.sin(Math.PI * frameTime)) - position.y;

        assertThat(square.getVelocity().x).isCloseTo(expectedX, within(0.001f));
        assertThat(square.getVelocity().y).isCloseTo(expectedY, within(0.001f));
    }

}
