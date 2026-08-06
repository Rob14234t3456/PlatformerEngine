package bob.platformer.engine.objects.particles.player;

import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;
import util.geometry.Line2;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyFloat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlayerTest extends AcceptanceTest {

    private static final float DELTA = 0.1f;

    @BeforeEach
    void mockGraphics() {
        Gdx.graphics = mock(Graphics.class);
        when(Gdx.graphics.getDeltaTime()).thenReturn(DELTA);
    }

    /**
     * Simulates "this player is already resting on {@code solid}, along the edge from
     * {@code edgeStart} to {@code edgeEnd}" without running a real collision sweep - these tests are
     * about controls()/jump()'s response to a given contact, not about the sweep itself (that's
     * ParticleTest's job). Registers a synthetic edge owned by {@code solid} and points the player's
     * row at it directly, the same join (contact-edge-row -> owner-entity -> SolidRef) the real
     * sweep uses.
     */
    private void putOnEdge(Player player, Solid solid, Vector2 edgeStart, Vector2 edgeEnd) {
        assertThat(solid.getShape().getEdges())
            .as("putOnEdge assumes solid has no edges yet, so the new edge lands at index 0")
            .isEmpty();

        solid.addVertex(edgeStart);
        solid.addVertex(edgeEnd);
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(List.of(solid));

        // a 2-vertex polygon closes into two edges, (start -> end) and its reverse; assert we grab
        // the one that actually matches, rather than assuming an index.
        List<Line2> edges = solid.getShape().getEdges();
        int indexInBlock = IntStream.range(0, edges.size())
            .filter(i -> edges.get(i).vector1.epsilonEquals(edgeStart) && edges.get(i).vector2.epsilonEquals(edgeEnd))
            .findFirst()
            .orElseThrow(() -> new AssertionError("no edge from " + edgeStart + " to " + edgeEnd));
        physicsWorld.particles().setContact(player.getRow(), solid.getEntity(), indexInBlock);
    }

    @Test
    void movingLeftWhenUngroundedAppliesSimpleVelocityChange() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_LEFT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(-player.MOVE_SPEED * DELTA, offset(0.01f));
        assertThat(player.getVy()).isCloseTo(0f, offset(0.01f));
    }

    @Test
    void movingRightWhenUngroundedAppliesSimpleVelocityChange() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(player.MOVE_SPEED * DELTA, offset(0.01f));
        assertThat(player.getVy()).isCloseTo(0f, offset(0.01f));
    }

    @Test
    void movingLeftWhenGroundedProjectsAlongSolidEdge() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Solid solid = Solids.createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(0, 1));
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_LEFT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(0f, offset(0.01f));
        assertThat(player.getVy()).isCloseTo(-1f, offset(0.01f));
    }

    @Test
    void movingRightWhenGroundedProjectsAlongSolidEdge() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Solid solid = Solids.createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(0, 1));
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(0f, offset(0.01f));
        assertThat(player.getVy()).isCloseTo(1f, offset(0.01f));
    }

    @Test
    void jumpWithNoDirectionalInputAppliesJumpSpeedAlongSolidNormal() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Solid solid = Solids.createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyJustPressed(player.CONTROL_MOVE_JUMP)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(0f, offset(0.02f));
        assertThat(player.getVy()).isCloseTo(player.JUMP_SPEED, offset(0.02f));
    }

    @Test
    void jumpWhileHoldingRightBiasesJumpAngleAndCarriesOverMoveVelocity() {
        // horizontal edge (normal (0,1)) with RIGHT held: controls() first runs moveRightonSolid,
        // giving a pre-jump velocity of (1,0) (MOVE_SPEED * DELTA); jump() then adds a jump vector
        // of magnitude JUMP_SPEED rotated -15 degrees from (0,1), i.e. (JUMP_SPEED*sin15, JUMP_SPEED*cos15)
        // ~= (2.329, 8.693), plus a .15f carry-over of the pre-jump velocity (0.15, 0):
        // total x = 1 + 2.329 + 0.15 = 3.479, total y = 0 + 8.693 + 0 = 8.693
        Player player = Player.createForTesting(new FakeAnimationSource());
        Solid solid = Solids.createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyJustPressed(player.CONTROL_MOVE_JUMP)).thenReturn(true);
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(3.479f, offset(0.02f));
        assertThat(player.getVy()).isCloseTo(8.693f, offset(0.02f));
    }

    @Test
    void jumpWhileHoldingLeftBiasesJumpAngleAndCarriesOverMoveVelocity() {
        // mirror image of the RIGHT case above: moveLeftAlongSolid gives a pre-jump velocity of
        // (-1,0), and the jump vector is rotated +15 degrees instead of -15, flipping the sign of x
        Player player = Player.createForTesting(new FakeAnimationSource());
        Solid solid = Solids.createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyJustPressed(player.CONTROL_MOVE_JUMP)).thenReturn(true);
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_LEFT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(-3.479f, offset(0.02f));
        assertThat(player.getVy()).isCloseTo(8.693f, offset(0.02f));
    }

    @Test
    void jumpIsIgnoredWhenNotGrounded() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        when(Gdx.input.isKeyJustPressed(player.CONTROL_MOVE_JUMP)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(0f, offset(0.01f));
        assertThat(player.getVy()).isCloseTo(0f, offset(0.01f));
    }

    @Test
    void controlsResetToIdleWhenGroundedAndNoInput() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getAnimation(any(PlayerStates.class)))
            .thenReturn(new Animation<>(0.15f, new TextureRegion()));
        Player player = Player.createForTesting(animationSource);
        Solid solid = Solids.createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));

        player.controls();
        player.draw(mock(Batch.class));

        verify(animationSource).getAnimation(PlayerStates.IDLE);
    }

    @Test
    void controlsSwitchToWalkingOnLeftInputWhenGrounded() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getAnimation(any(PlayerStates.class)))
            .thenReturn(new Animation<>(0.15f, new TextureRegion()));
        Player player = Player.createForTesting(animationSource);
        Solid solid = Solids.createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_LEFT)).thenReturn(true);

        player.controls();
        player.draw(mock(Batch.class));

        verify(animationSource).getAnimation(PlayerStates.WALKING);
    }

    @Test
    void controlsSwitchToWalkingOnRightInputWhenGrounded() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getAnimation(any(PlayerStates.class)))
            .thenReturn(new Animation<>(0.15f, new TextureRegion()));
        Player player = Player.createForTesting(animationSource);
        Solid solid = Solids.createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();
        player.draw(mock(Batch.class));

        verify(animationSource).getAnimation(PlayerStates.WALKING);
    }

    @Test
    void controlsSwitchToJumpingWhenUngroundedAndRisingVelocity() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getAnimation(any(PlayerStates.class)))
            .thenReturn(new Animation<>(0.15f, new TextureRegion()));
        Player player = Player.createForTesting(animationSource);
        player.setVelocity(0f, 5f);

        player.controls();
        player.draw(mock(Batch.class));

        verify(animationSource).getAnimation(PlayerStates.JUMPING);
    }

    @Test
    void controlsSwitchToFallingWhenUngroundedAndFallingVelocity() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getAnimation(any(PlayerStates.class)))
            .thenReturn(new Animation<>(0.15f, new TextureRegion()));
        Player player = Player.createForTesting(animationSource);
        player.setVelocity(0f, -5f);

        player.controls();
        player.draw(mock(Batch.class));

        verify(animationSource).getAnimation(PlayerStates.FALLING);
    }

    @Test
    void inputIsVisibleToAWorldLevelPhysicsStep() {
        // Regression: Main.logic() steps every particle row at once via PhysicsWorld.step(), not via
        // Particle.physicsStep(). While velocity was a plain Vector2 field on Particle that only
        // physicsStep() synchronised into the row, everything controls() wrote was silently
        // discarded each frame - gravity and collision kept working (they read and write the row
        // directly), but no player input had any effect at all. Every other test here drives
        // physicsStep(), so none of them can see it; this one drives the path the game actually uses.
        Player player = Player.createForTesting(new FakeAnimationSource());
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();
        PhysicsWorld.getInstance().step(DELTA);

        // controls() gives vx = MOVE_SPEED * DELTA = 1, then the step's air resistance takes
        // vx += vx * -1 * DELTA, leaving 0.9 - rather than the 0 a discarded write would leave
        assertThat(player.getVx()).isCloseTo(0.9f, offset(0.01f));
    }

    @Test
    void drawInvokesBatchDrawWithAnimationFrame() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Batch batch = mock(Batch.class);

        player.draw(batch);

        verify(batch).draw(any(TextureRegion.class), anyFloat(), anyFloat(), anyFloat(), anyFloat(),
            anyFloat(), anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

}
