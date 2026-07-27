package bob.platformer.engine.objects.particles;

import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ParticleTest extends AcceptanceTest {

    private static final float DELTA = 0.1f;

    @BeforeEach
    void mockGraphics() {
        Gdx.graphics = mock(Graphics.class);
        when(Gdx.graphics.getDeltaTime()).thenReturn(DELTA);
    }

    @Test
    void physicsStepIntegratesGravityAndAirResistanceWithNoSolidsRegistered() {
        Particle particle = new Particle();
        particle.setPosition(0f, 0f);
        particle.velocity.set(2f, 5f);

        particle.physicsStep();

        // vy = 5 + (-12 * 0.1) = 3.8; then air resistance: v += v * -1 * 0.1
        // vx = 2 + (2 * -1 * 0.1) = 1.8, vy = 3.8 + (3.8 * -1 * 0.1) = 3.42
        assertThat(particle.velocity.x).isCloseTo(1.8f, within(0.0001f));
        assertThat(particle.velocity.y).isCloseTo(3.42f, within(0.0001f));
        assertThat(particle.getX()).isCloseTo(0.18f, within(0.0001f));
        assertThat(particle.getY()).isCloseTo(0.342f, within(0.0001f));
        assertThat(Particle.onSolid).isNull();
        assertThat(particle.onSolidEdge).isNull();
    }

    @Test
    void physicsStepLandsOnAFlatSolidAndSnapsToTheIntersectionPoint() {
        Solid floor = Solids.createSolid();
        floor.getBaseShape().addVertex(new Vector2(-5f, -0.5f));
        floor.getBaseShape().addVertex(new Vector2(5f, -0.5f));
        floor.getBaseShape().addVertex(new Vector2(5f, -3f));
        floor.getBaseShape().addVertex(new Vector2(-5f, -3f));

        // the particle starts exactly on the floor's top edge (y = -0.5): Line2's intersection
        // tolerance (see Line2Test) only accepts a hit whose "otherIntersection" fraction is close
        // to zero, which in practice means the particle must already be touching the edge at the
        // start of the frame - a particle merely approaching the floor this frame will not register
        Particle particle = new Particle();
        particle.setPosition(0f, -0.5f);
        particle.velocity.set(0f, -1f);

        particle.physicsStep();

        assertThat(Particle.onSolid).isSameAs(floor);
        assertThat(particle.onSolidEdge).isNotNull();
        assertThat(particle.onSolidEdge.vector1.x).isCloseTo(-5f, within(0.001f));
        assertThat(particle.onSolidEdge.vector1.y).isCloseTo(-0.5f, within(0.001f));
        assertThat(particle.onSolidEdge.vector2.x).isCloseTo(5f, within(0.001f));
        assertThat(particle.onSolidEdge.vector2.y).isCloseTo(-0.5f, within(0.001f));
        assertThat(particle.getX()).isCloseTo(0f, within(0.001f));
        assertThat(particle.getY()).isCloseTo(-0.5f, within(0.001f));
        assertThat(particle.velocity.x).isCloseTo(0f, within(0.001f));
        assertThat(particle.velocity.y).isCloseTo(0f, within(0.001f));
    }

    @Test
    void physicsStep_resolvesAgainstNearestIntersection_notFirstIteratedOne() {
        // Pins code-review-report.md bug #3: Particle.physicsStep() picks whichever qualifying
        // intersection is nearest along the trajectory, not whichever solid/edge/corner happens to
        // be iterated first. Both solids below sit within Line2's intersection tolerance of the
        // particle's start position, so both qualify; "near" (E = -0.002) is genuinely closer than
        // "far" (E = -0.008) and should win.
        Solid far = Solids.createSolid();
        far.getBaseShape().addVertex(new Vector2(-5f, -0.008f));
        far.getBaseShape().addVertex(new Vector2(5f, -0.008f));

        Solid near = Solids.createSolid();
        near.getBaseShape().addVertex(new Vector2(-5f, -0.002f));
        near.getBaseShape().addVertex(new Vector2(5f, -0.002f));

        Particle particle = new Particle();
        particle.setPosition(0f, 0f);
        particle.velocity.set(0f, -1f);

        particle.physicsStep();

        assertThat(Particle.onSolid).isSameAs(near);
    }

    @Test
    void physicsStep_registersSideCollision_viaLeadingCornerEvenWhenOriginCornerMisses() {
        // Reproduces the reported "sides never collide" bug: physicsStep() used to test only the
        // particle's origin corner (getX(), getY()). A 1x1 wall spanning y=[0.5, 1.5] never overlaps
        // that origin corner (y=0) for a particle of height 1, so the old code found no intersection
        // at all and the particle sailed straight through. The particle's top-left corner (y=0 + 1)
        // does sit inside the wall's span, so testing all 4 corners should catch it.
        Solid wall = Solids.createSolid();
        wall.getBaseShape().addVertex(new Vector2(2f, 0.5f));
        wall.getBaseShape().addVertex(new Vector2(2f, 1.5f));
        wall.getBaseShape().addVertex(new Vector2(3f, 1.5f));
        wall.getBaseShape().addVertex(new Vector2(3f, 0.5f));

        // the particle's origin (and therefore its top-left corner) starts exactly on the wall's
        // face (x=2), matching the "already touching" pattern the intersection tolerance requires
        // (see physicsStepLandsOnAFlatSolidAndSnapsToTheIntersectionPoint above); vy=1.2 cancels this
        // step's gravity exactly (1.2 + GRAVITY * DELTA == 0) so height stays constant for the frame
        Particle particle = new Particle();
        particle.setPosition(2f, 0f);
        particle.velocity.set(5f, 1.2f);

        particle.physicsStep();

        assertThat(Particle.onSolid).isSameAs(wall);
        assertThat(particle.onSolidEdge).isNotNull();
        assertThat(particle.onSolidEdge.vector1.x).isCloseTo(2f, within(0.001f));
        assertThat(particle.onSolidEdge.vector1.y).isCloseTo(0.5f, within(0.001f));
        assertThat(particle.onSolidEdge.vector2.x).isCloseTo(2f, within(0.001f));
        assertThat(particle.onSolidEdge.vector2.y).isCloseTo(1.5f, within(0.001f));
        assertThat(particle.getX()).isCloseTo(2f, within(0.01f));
        assertThat(particle.getY()).isCloseTo(0f, within(0.01f));
        assertThat(particle.velocity.x).isCloseTo(0f, within(0.01f));
        assertThat(particle.velocity.y).isCloseTo(0f, within(0.01f));
    }

    @Test
    void physicsStep_registersBottomCollision_viaTopCornerEvenWhenOriginCornerMisses() {
        // Reproduces the reported "bottom collision is inconsistent" bug: physicsStep() used to
        // test only the particle's origin corner, but the origin is the WRONG contact point for a
        // ceiling hit - it's the particle's top edge that reaches the ceiling first. A particle of
        // height 1 sitting with its top exactly against the ceiling (y=3) has its origin corner a
        // full unit below (y=2), so the old code never found this collision at all.
        Solid ceiling = Solids.createSolid();
        ceiling.getBaseShape().addVertex(new Vector2(-5f, 5.5f));
        ceiling.getBaseShape().addVertex(new Vector2(5f, 5.5f));
        ceiling.getBaseShape().addVertex(new Vector2(5f, 3f));
        ceiling.getBaseShape().addVertex(new Vector2(-5f, 3f));

        Particle particle = new Particle();
        particle.setPosition(0f, 2f);
        particle.velocity.set(0f, 5f);

        particle.physicsStep();

        assertThat(Particle.onSolid).isSameAs(ceiling);
        assertThat(particle.onSolidEdge).isNotNull();
        assertThat(particle.onSolidEdge.vector1.x).isCloseTo(5f, within(0.001f));
        assertThat(particle.onSolidEdge.vector1.y).isCloseTo(3f, within(0.001f));
        assertThat(particle.onSolidEdge.vector2.x).isCloseTo(-5f, within(0.001f));
        assertThat(particle.onSolidEdge.vector2.y).isCloseTo(3f, within(0.001f));
        assertThat(particle.getX()).isCloseTo(0f, within(0.01f));
        assertThat(particle.getY()).isCloseTo(2f, within(0.01f));
        assertThat(particle.velocity.x).isCloseTo(0f, within(0.01f));
        assertThat(particle.velocity.y).isCloseTo(0f, within(0.01f));
    }

    @Test
    void onSolidIsASingleStaticSlotSharedByEveryParticleInstance() {
        // Documents code-review-report.md bug #5: Particle.onSolid is "public static Solid onSolid",
        // one slot shared by every Particle that will ever exist, not per-instance state. This test
        // pins today's (arguably wrong) shared behaviour: landing particleA overwrites the single
        // static slot, and then simply running particleB's physics - even though it never touches
        // particleA's solid - silently clobbers particleA's "grounded" status back to null. There is
        // no way, with the field as it stands, to represent "particleA grounded, particleB airborne"
        // at the same time. Will need revisiting once onSolid becomes instance-level.
        Solid floor = Solids.createSolid();
        floor.getBaseShape().addVertex(new Vector2(-5f, -0.5f));
        floor.getBaseShape().addVertex(new Vector2(5f, -0.5f));
        floor.getBaseShape().addVertex(new Vector2(5f, -3f));
        floor.getBaseShape().addVertex(new Vector2(-5f, -3f));

        Particle particleA = new Particle();
        particleA.setPosition(0f, -0.5f);
        particleA.velocity.set(0f, -1f);
        particleA.physicsStep();

        assertThat(Particle.onSolid).isSameAs(floor);

        Particle particleB = new Particle();
        particleB.setPosition(1000f, 100f);
        particleB.velocity.set(0f, -1f);
        particleB.physicsStep();

        assertThat(Particle.onSolid).isNull();
        assertThat(particleA.onSolid).isNull();
        assertThat(particleB.onSolid).isNull();
    }

}
