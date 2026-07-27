package bob.platformer.engine.objects.solids;

import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

class SolidsTest extends AcceptanceTest {

    @Test
    void createSolidRegistersItIntoGetSolids() {
        Solid solid = Solids.createSolid();

        assertThat(Solids.getInstance().getSolids()).containsExactly(solid);
    }

    @Test
    void createOscillatingSquareRegistersAnOscillatingSquare() {
        OscillatingSquare square = Solids.createOscillatingSquare();

        assertThat(Solids.getInstance().getSolids()).containsExactly(square);
    }

    @Test
    void clearSolidsEmptiesTheList() {
        Solids.createSolid();
        Solids.createOscillatingSquare();

        Solids.clearSolids();

        assertThat(Solids.getInstance().getSolids()).isEmpty();
    }

    @Test
    void logicCallsLogicOnEveryRegisteredSolid() {
        Solid solidA = Solids.createSolid();
        solidA.getVelocity().set(2f, 3f);
        Solid solidB = Solids.createSolid();
        solidB.getVelocity().set(-1f, 4f);

        Solids.logic();

        assertThat(solidA.getPosition().x).isCloseTo(2f, within(0.0001f));
        assertThat(solidA.getPosition().y).isCloseTo(3f, within(0.0001f));
        assertThat(solidB.getPosition().x).isCloseTo(-1f, within(0.0001f));
        assertThat(solidB.getPosition().y).isCloseTo(4f, within(0.0001f));
    }

    @Test
    void drawDelegatesToEachSolidsDrawDebug() {
        Solid solid = spy(new Solid());
        Solids.getInstance().getSolids().add(solid);
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Solids.draw(shapeRenderer);

        verify(solid).drawDebug(shapeRenderer);
    }

}
