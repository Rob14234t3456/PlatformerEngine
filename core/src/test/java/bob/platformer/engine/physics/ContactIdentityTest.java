package bob.platformer.engine.physics;

import bob.platformer.engine.objects.particles.Particle;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.within;

/**
 * A particle's contact must survive an {@code EdgeTable} rebuild that shifts or shrinks the owning
 * solid's block, because {@code ParticleTable} today stores contact as an absolute {@code EdgeTable}
 * row rather than an identity stable across rebuilds ({@code (ownerEntity, indexWithinBlock)}).
 */
class ContactIdentityTest extends AcceptanceTest {

    private static final float DELTA = 0.1f;

    private void syncSolids() {
        PhysicsWorld.getInstance().syncSolids(Solids.getInstance().getSolids());
    }

    private void step() {
        PhysicsWorld.getInstance().step(DELTA);
    }

    @Test
    void contactSurvivesARebuildThatShiftsTheOwningSolidsBlock() {
        // A is unrelated to the particle's contact and sits first in the solid list, so growing its
        // vertex count shifts every row after it - including floor B's block - without touching
        // topology B itself owns.
        Solid solidA = Solids.createSolid();
        solidA.addVertex(new Vector2(100f, 100f));
        solidA.addVertex(new Vector2(101f, 100f));

        Solid floorB = Solids.createSolid();
        floorB.addVertex(new Vector2(-5f, -0.5f));
        floorB.addVertex(new Vector2(5f, -0.5f));
        floorB.addVertex(new Vector2(5f, -3f));
        floorB.addVertex(new Vector2(-5f, -3f));
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.setVelocity(0f, -1f);
        step();

        assertThat(particle.getContactSolid()).isSameAs(floorB);
        float expectedX1 = particle.getContactEdge().vector1.x;
        float expectedY1 = particle.getContactEdge().vector1.y;
        float expectedX2 = particle.getContactEdge().vector2.x;
        float expectedY2 = particle.getContactEdge().vector2.y;

        // force a full rebuild that shifts floorB's block, without any further step() in between -
        // per the backlog item, the ordering that currently hides this bug (contact is only read
        // before a rebuild, in Main.logic()) must stop being load-bearing.
        solidA.addVertex(new Vector2(100f, 101f));
        syncSolids();

        assertThat(particle.getContactSolid())
            .as("contact must still resolve to floorB after its block shifted")
            .isSameAs(floorB);
        assertThat(particle.getContactEdge().vector1.x).isCloseTo(expectedX1, within(0.001f));
        assertThat(particle.getContactEdge().vector1.y).isCloseTo(expectedY1, within(0.001f));
        assertThat(particle.getContactEdge().vector2.x).isCloseTo(expectedX2, within(0.001f));
        assertThat(particle.getContactEdge().vector2.y).isCloseTo(expectedY2, within(0.001f));
    }

    @Test
    void contactSurvivesDestructionOfAnEarlierSolidThatShrinksTheTable() {
        // solidA occupies the earliest rows and is destroyed later, so the table shrinks out from
        // under floorC's stale absolute row index rather than merely shifting it.
        Solid solidA = Solids.createSolid();
        solidA.addVertex(new Vector2(100f, 100f));
        solidA.addVertex(new Vector2(101f, 100f));
        solidA.addVertex(new Vector2(101f, 101f));
        solidA.addVertex(new Vector2(100f, 101f));
        solidA.addVertex(new Vector2(100.5f, 102f));

        Solid floorC = Solids.createSolid();
        floorC.addVertex(new Vector2(-5f, -0.5f));
        floorC.addVertex(new Vector2(5f, -0.5f));
        floorC.addVertex(new Vector2(5f, -3f));
        floorC.addVertex(new Vector2(-5f, -3f));
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.setVelocity(0f, -1f);
        step();

        assertThat(particle.getContactSolid()).isSameAs(floorC);

        Solids.destroySolid(solidA);
        syncSolids();

        assertThatCode(particle::getContactSolid)
            .as("a stale absolute row past the shrunken table's end must not throw")
            .doesNotThrowAnyException();
        assertThat(particle.getContactSolid())
            .as("contact should resolve to floorC")
            .isSameAs(floorC);
    }

    @Test
    void destroyingTheSolidUnderAParticleLeavesItWithNoContactRatherThanThrowing() {
        Solid floor = floorSlab();
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.setVelocity(0f, -1f);
        step();
        assertThat(particle.getContactSolid()).isSameAs(floor);

        Solids.destroySolid(floor);
        syncSolids();

        assertThatCode(particle::getContactEdge)
            .as("the destroyed owner's block is gone; resolving must return no edge, not throw")
            .doesNotThrowAnyException();
        assertThat(particle.getContactSolid()).isNull();
        assertThat(particle.getContactEdge()).isNull();
    }

    @Test
    void steppingBeforeTheRebuildIgnoresADestroyedSolidsStaleEdgeRows() {
        // destroySolid drops the solid's EdgeBlockRef immediately but leaves its rows in EdgeTable
        // until the next syncSolids. Main.logic() syncs before it steps, so the game never steps in
        // that window - this pins that the ordering is not load-bearing, the same way 01 did for
        // reading contact before a rebuild.
        Solid floor = floorSlab();
        syncSolids();

        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.setVelocity(0f, -1f);
        step();
        assertThat(particle.getContactSolid()).isSameAs(floor);

        Solids.destroySolid(floor);   // deliberately no syncSolids() before the step below

        assertThatCode(this::step)
            .as("a stale row whose owner has no EdgeBlockRef must not be resolved")
            .doesNotThrowAnyException();
        assertThat(particle.getContactSolid())
            .as("a destroyed solid's leftover rows are not colliders")
            .isNull();
        assertThat(particle.getVy())
            .as("the particle falls through the ghost floor instead of resting on it")
            .isLessThan(0f);
    }

    private Solid floorSlab() {
        Solid floor = Solids.createSolid();
        floor.addVertex(new Vector2(-5f, -0.5f));
        floor.addVertex(new Vector2(5f, -0.5f));
        floor.addVertex(new Vector2(5f, -3f));
        floor.addVertex(new Vector2(-5f, -3f));
        return floor;
    }

}
