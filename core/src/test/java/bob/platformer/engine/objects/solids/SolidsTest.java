package bob.platformer.engine.objects.solids;

import bob.platformer.engine.ecs.SolidRef;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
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
    void clearSolidsForgetsDestroyedSolidsRememberedPositions() {
        Solid solid = Solids.createSolid();
        solid.addVertex(new Vector2(0f, 0f));
        solid.addVertex(new Vector2(1f, 0f));
        solid.getPosition().set(3f, 3f);
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(Solids.getInstance().getSolids());
        int entity = solid.getEntity();

        Solids.clearSolids();

        assertThat(physicsWorld.hasRememberedPosition(entity)).isFalse();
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
        // getSolids() returns a freshly-built list each call (derived from the ECS), so adding to it
        // directly - as this test used to - is a no-op; instead register a real solid, then spy it
        // and re-point its entity's SolidRef at the spy so Solids.draw() picks the spy up.
        Solid solid = spy(Solids.createSolid());
        PhysicsWorld.getInstance().world().set(solid.getEntity(), new SolidRef(solid));
        ShapeRenderer shapeRenderer = mock(ShapeRenderer.class);

        Solids.draw(shapeRenderer);

        verify(solid).drawDebug(shapeRenderer);
    }

}
