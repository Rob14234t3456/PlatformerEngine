package bob.platformer.engine.objects.particles.player;

import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;
import util.geometry.Line2;

import java.util.List;

import static bob.platformer.engine.objects.particles.player.PlayMode.LOOP;
import static bob.platformer.engine.objects.particles.player.Player.CONTROL_MOVE_JUMP;
import static bob.platformer.engine.objects.particles.player.Player.CONTROL_MOVE_LEFT;
import static bob.platformer.engine.objects.particles.player.Player.CONTROL_MOVE_RIGHT;
import static bob.platformer.engine.objects.particles.player.Player.GROUND_MEMORY_SECONDS;
import static bob.platformer.engine.objects.particles.player.Player.JUMP_BUFFER_SECONDS;
import static bob.platformer.engine.objects.particles.player.Player.JUMP_SPEED;
import static bob.platformer.engine.objects.particles.player.Player.MOVE_SPEED;
import static bob.platformer.engine.objects.particles.player.Player.RETAINED_JUMP_VELOCITY;
import static bob.platformer.engine.objects.particles.player.Player.createForTesting;
import static bob.platformer.engine.objects.particles.player.AnimationState.BOUNCE;
import static bob.platformer.engine.objects.particles.player.AnimationState.FALL;
import static bob.platformer.engine.objects.particles.player.AnimationState.IDLE;
import static bob.platformer.engine.objects.particles.player.AnimationState.LAND_SOFT;
import static bob.platformer.engine.objects.particles.player.AnimationState.RISE;
import static bob.platformer.engine.objects.particles.player.AnimationState.WALK;
import static bob.platformer.engine.objects.solids.Solids.createSolid;
import static bob.platformer.engine.physics.PhysicsWorld.getInstance;
import static java.lang.Math.ceil;
import static java.util.List.of;
import static java.util.stream.IntStream.range;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyFloat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlayerTest extends AcceptanceTest {

    private static final float DELTA = 0.1f;

    /**
     * A realistic 60Hz frame. The buffering and ground-memory windows are measured in seconds and
     * are only a frame or two long at that rate, so tests that count frames against them need a
     * plausible frame time rather than the coarse {@link #DELTA} the velocity tests use.
     */
    private static final float FRAME = 1f / 60f;

    private static final int MAX_TRANSIENT_FRAMES = 20;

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
        PhysicsWorld physicsWorld = getInstance();
        physicsWorld.syncSolids(of(solid));

        // a 2-vertex polygon closes into two edges, (start -> end) and its reverse; assert we grab
        // the one that actually matches, rather than assuming an index.
        List<Line2> edges = solid.getShape().getEdges();
        int indexInBlock = range(0, edges.size())
            .filter(i -> edges.get(i).vector1.epsilonEquals(edgeStart) && edges.get(i).vector2.epsilonEquals(edgeEnd))
            .findFirst()
            .orElseThrow(() -> new AssertionError("no edge from " + edgeStart + " to " + edgeEnd));
        physicsWorld.particles().setContact(player.getRow(), solid.getEntity(), indexInBlock);
    }

    private void advanceUntilTheLandingTransientEnds(Player player) {
        for (int frame = 0; frame < MAX_TRANSIENT_FRAMES; frame++) {
            player.controls();
            if (!player.getAnimationState().isOneShot()) {
                return;
            }
        }
        throw new AssertionError("landing transient never gave way to a steady state");
    }

    @Test
    void movingLeftWhenUngroundedAppliesSimpleVelocityChange() {
        Player player = createForTesting(new FakeAnimationSource());
        when(Gdx.input.isKeyPressed(CONTROL_MOVE_LEFT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(-MOVE_SPEED * DELTA, offset(0.01f));
        assertThat(player.getVy()).isCloseTo(0f, offset(0.01f));
    }

    @Test
    void movingRightWhenUngroundedAppliesSimpleVelocityChange() {
        Player player = createForTesting(new FakeAnimationSource());
        when(Gdx.input.isKeyPressed(CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(MOVE_SPEED * DELTA, offset(0.01f));
        assertThat(player.getVy()).isCloseTo(0f, offset(0.01f));
    }

    @Test
    void movingLeftWhenGroundedProjectsAlongSolidEdge() {
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(0, 1));
        when(Gdx.input.isKeyPressed(CONTROL_MOVE_LEFT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(0f, offset(0.01f));
        assertThat(player.getVy()).isCloseTo(-1f, offset(0.01f));
    }

    @Test
    void movingRightWhenGroundedProjectsAlongSolidEdge() {
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(0, 1));
        when(Gdx.input.isKeyPressed(CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(0f, offset(0.01f));
        assertThat(player.getVy()).isCloseTo(1f, offset(0.01f));
    }

    @Test
    void jumpWithNoDirectionalInputAppliesJumpSpeedAlongSolidNormal() {
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(0f, offset(0.02f));
        assertThat(player.getVy()).isCloseTo(JUMP_SPEED, offset(0.02f));
    }

    @Test
    void jumpCarriesOverRetainedFractionOfThePreJumpVelocity() {
        // The carry-over on its own, with no directional input to rotate the jump vector and no
        // ground-relative acceleration mixed in: a player already moving along the floor at 5
        // units/s keeps RETAINED_JUMP_VELOCITY of that on top of what it already had, so vx ends at
        // 5 * (1 + RETAINED_JUMP_VELOCITY) while vy is the untouched JUMP_SPEED.
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        player.setVelocity(5f, 0f);
        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(5f * (1f + RETAINED_JUMP_VELOCITY), offset(0.02f));
        assertThat(player.getVy()).isCloseTo(JUMP_SPEED, offset(0.02f));
    }

    @Test
    void jumpWhileHoldingRightBiasesJumpAngleAndCarriesOverMoveVelocity() {
        // horizontal edge (normal (0,1)) with RIGHT held: controls() first runs moveRightonSolid,
        // giving a pre-jump velocity of (1,0) (MOVE_SPEED * DELTA); jump() then adds a jump vector
        // of magnitude JUMP_SPEED rotated -15 degrees from (0,1), i.e. (JUMP_SPEED*sin15, JUMP_SPEED*cos15)
        // ~= (2.329, 8.693), plus a RETAINED_JUMP_VELOCITY carry-over of the pre-jump velocity
        // (0.8, 0): total x = 1 + 2.329 + 0.8 = 4.129, total y = 0 + 8.693 + 0 = 8.693
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(true);
        when(Gdx.input.isKeyPressed(CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(4.129f, offset(0.02f));
        assertThat(player.getVy()).isCloseTo(8.693f, offset(0.02f));
    }

    @Test
    void jumpWhileHoldingLeftBiasesJumpAngleAndCarriesOverMoveVelocity() {
        // mirror image of the RIGHT case above: moveLeftAlongSolid gives a pre-jump velocity of
        // (-1,0), and the jump vector is rotated +15 degrees instead of -15, flipping the sign of x
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(true);
        when(Gdx.input.isKeyPressed(CONTROL_MOVE_LEFT)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(-4.129f, offset(0.02f));
        assertThat(player.getVy()).isCloseTo(8.693f, offset(0.02f));
    }

    @Test
    void jumpIsIgnoredWhenNotGrounded() {
        Player player = createForTesting(new FakeAnimationSource());
        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(true);

        player.controls();

        assertThat(player.getVx()).isCloseTo(0f, offset(0.01f));
        assertThat(player.getVy()).isCloseTo(0f, offset(0.01f));
    }

    @Test
    void jumpPressedWhileAirborneFiresOnTheFrameContactIsMade() {
        // The buffering case: the press and the contact never coincide. Frame 1 has the press and no
        // contact, frame 2 has the contact and no press - which the old
        // "isKeyJustPressed && contact != null" gate would drop on the floor.
        when(Gdx.graphics.getDeltaTime()).thenReturn(FRAME);
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(true);

        player.controls();

        assertThat(player.getVy()).as("airborne press must not jump on its own").isCloseTo(0f, offset(0.01f));

        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(false);
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));

        player.controls();

        assertThat(player.getVy()).isCloseTo(JUMP_SPEED, offset(0.02f));
    }

    @Test
    void jumpPressedTooLongBeforeLandingIsNotBuffered() {
        // same setup as above, but enough frames pass for the buffer to lapse
        when(Gdx.graphics.getDeltaTime()).thenReturn(FRAME);
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(true);

        player.controls();

        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(false);
        int framesToOutlastBuffer = (int) ceil(JUMP_BUFFER_SECONDS / FRAME) + 1;
        range(0, framesToOutlastBuffer).forEach(i -> player.controls());
        player.setVelocity(0f, 0f);
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));

        player.controls();

        assertThat(player.getVy()).isCloseTo(0f, offset(0.01f));
    }

    @Test
    void aSingleJumpPressCannotFireTwiceWhileStillBuffered() {
        // the press stays "just pressed" for one frame only, but the buffer outlives it, so the
        // window has to be consumed by the jump rather than merely expiring
        when(Gdx.graphics.getDeltaTime()).thenReturn(FRAME);
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(true);

        player.controls();
        float afterFirstJump = player.getVy();
        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(false);
        player.setVelocity(0f, 0f);
        player.controls();

        assertThat(afterFirstJump).isCloseTo(JUMP_SPEED, offset(0.02f));
        assertThat(player.getVy()).as("second frame must not re-fire the same press")
            .isCloseTo(0f, offset(0.01f));
    }

    @Test
    void groundedSurvivesTheContactlessFramesBetweenBounces() {
        // A bouncy player holds contact only on the frames a hit actually resolves. Without the
        // ground-memory window every gap between bounces would read as mid-air.
        when(Gdx.graphics.getDeltaTime()).thenReturn(FRAME);
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));

        player.controls();
        assertThat(player.isGrounded()).isTrue();

        getInstance().particles().clearContact(player.getRow());
        player.controls();

        assertThat(player.isGrounded()).as("one contactless frame is not airborne").isTrue();

        int framesToOutlastMemory = (int) ceil(GROUND_MEMORY_SECONDS / FRAME) + 1;
        range(0, framesToOutlastMemory).forEach(i -> player.controls());

        assertThat(player.isGrounded()).as("but staying off the surface eventually is").isFalse();
    }

    @Test
    void contactWithLittleNormalVelocityCountsAsSlidingAlongTheSurface() {
        // floor edge (0,0)->(1,0) has normal (0,1), so vy is the normal component: 0.5 is well under
        // MAX_SLIDE_NORMAL_SPEED even though the player is moving quickly *along* the surface
        when(Gdx.graphics.getDeltaTime()).thenReturn(FRAME);
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        player.setVelocity(8f, 0.5f);

        player.controls();

        assertThat(player.isGrounded()).isTrue();
    }

    @Test
    void contactWithLargeNormalVelocityIsAirborneDespiteTouchingTheSurface() {
        // same contact, same edge, but leaving it at 4 units/s along the normal - a real bounce, so
        // controls and animation must treat it as mid-air rather than as ground
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getClip(any(AnimationState.class)))
            .thenReturn(AnimationClip.uniform(LOOP, of(new TextureRegion()), 0.15f));
        when(Gdx.graphics.getDeltaTime()).thenReturn(FRAME);
        Player player = createForTesting(animationSource);
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        player.setVelocity(0f, 4f);

        player.controls();
        player.draw(mock(Batch.class));

        assertThat(player.isGrounded()).isFalse();
        assertThat(player.canJump()).as("airborne, but still in contact with something to push off")
            .isTrue();
        verify(animationSource).getClip(BOUNCE);
    }

    @Test
    void jumpFiresOnTheFirstBounceEvenThoughItIsTooFastToBeASlide() {
        // The bug this pins: MAX_SLIDE_NORMAL_SPEED used to gate jumping as well as the slide
        // classification, so a bouncy player could not jump out of their own bounce. At bounce =
        // 0.5f a landing at 6 units/s rebounds at 3 - correctly "not sliding", but still a surface
        // in contact - and the jump was refused until a later, slower bounce fell under the
        // threshold, which played as "I can only jump on the second bounce".
        when(Gdx.graphics.getDeltaTime()).thenReturn(FRAME);
        Player player = createForTesting(new FakeAnimationSource());
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        player.setVelocity(0f, 3f);
        when(Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)).thenReturn(true);

        player.controls();

        // JUMP_SPEED along the normal, on top of the 3 the bounce already gave, plus the
        // RETAINED_JUMP_VELOCITY carry-over of the pre-jump velocity: 3 + 9 + 2.4. Under the old
        // gate this frame did nothing at all and vy stayed at 3.
        assertThat(player.getVy()).isCloseTo(14.4f, offset(0.02f));
        assertThat(player.canJump()).as("the contact is spent, not still good for a second jump")
            .isFalse();
    }

    @Test
    void aHardBounceOffAWallDoesNotHijackGroundRelativeMovement() {
        // groundNormal and contactNormal are separate for this case. The player is grounded on the
        // floor (normal (0,1)) by memory, then bounces hard off a wall (normal (1,0)) - too fast to
        // be a slide. Sharing one normal would project the next LEFT input along the *wall*, so
        // pressing left would accelerate the player straight up instead of moving them left.
        when(Gdx.graphics.getDeltaTime()).thenReturn(FRAME);
        Player player = createForTesting(new FakeAnimationSource());
        Solid floor = createSolid();
        putOnEdge(player, floor, new Vector2(0, 0), new Vector2(1, 0));

        player.controls();
        assertThat(player.isGrounded()).isTrue();

        // now hard contact with a vertical wall, whose edge (0,1)->(0,0) has normal (1,0)
        Solid wall = createSolid();
        putOnEdge(player, wall, new Vector2(0, 1), new Vector2(0, 0));
        player.setVelocity(4f, 0f);
        when(Gdx.input.isKeyPressed(CONTROL_MOVE_LEFT)).thenReturn(true);

        player.controls();

        // still grounded on the floor's memory, so movement runs along the floor tangent: vx picks
        // up -MOVE_SPEED * FRAME and vy is untouched by the input
        assertThat(player.getVx()).isCloseTo(4f - MOVE_SPEED * FRAME, offset(0.01f));
        assertThat(player.getVy()).as("left must not become up").isCloseTo(0f, offset(0.01f));
    }

    @Test
    void controlsPlayALandingTransientOnTheFirstGroundedFrameAfterFallingIn() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getClip(any(AnimationState.class)))
            .thenReturn(AnimationClip.uniform(LOOP, of(new TextureRegion()), 0.15f));
        Player player = createForTesting(animationSource);
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));

        player.controls();
        player.draw(mock(Batch.class));

        verify(animationSource).getClip(LAND_SOFT);
    }

    @Test
    void controlsResetToIdleWhenGroundedAndNoInput() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getClip(any(AnimationState.class)))
            .thenReturn(AnimationClip.uniform(LOOP, of(new TextureRegion()), 0.15f));
        Player player = createForTesting(animationSource);
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));

        advanceUntilTheLandingTransientEnds(player);
        player.draw(mock(Batch.class));

        verify(animationSource).getClip(IDLE);
    }

    @Test
    void controlsSwitchToWalkingOnLeftInputWhenGrounded() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getClip(any(AnimationState.class)))
            .thenReturn(AnimationClip.uniform(LOOP, of(new TextureRegion()), 0.15f));
        Player player = createForTesting(animationSource);
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyPressed(CONTROL_MOVE_LEFT)).thenReturn(true);

        advanceUntilTheLandingTransientEnds(player);
        player.draw(mock(Batch.class));

        verify(animationSource).getClip(WALK);
    }

    @Test
    void controlsSwitchToWalkingOnRightInputWhenGrounded() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getClip(any(AnimationState.class)))
            .thenReturn(AnimationClip.uniform(LOOP, of(new TextureRegion()), 0.15f));
        Player player = createForTesting(animationSource);
        Solid solid = createSolid();
        putOnEdge(player, solid, new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyPressed(CONTROL_MOVE_RIGHT)).thenReturn(true);

        advanceUntilTheLandingTransientEnds(player);
        player.draw(mock(Batch.class));

        verify(animationSource).getClip(WALK);
    }

    @Test
    void controlsSwitchToRisingWhenUngroundedAndRisingVelocity() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getClip(any(AnimationState.class)))
            .thenReturn(AnimationClip.uniform(LOOP, of(new TextureRegion()), 0.15f));
        Player player = createForTesting(animationSource);
        player.setVelocity(0f, 5f);

        player.controls();
        player.draw(mock(Batch.class));

        verify(animationSource).getClip(RISE);
    }

    @Test
    void controlsSwitchToFallingWhenUngroundedAndFallingVelocity() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getClip(any(AnimationState.class)))
            .thenReturn(AnimationClip.uniform(LOOP, of(new TextureRegion()), 0.15f));
        Player player = createForTesting(animationSource);
        player.setVelocity(0f, -5f);

        player.controls();
        player.draw(mock(Batch.class));

        verify(animationSource).getClip(FALL);
    }

    @Test
    void inputIsVisibleToAWorldLevelPhysicsStep() {
        // Regression: Main.logic() steps every particle row at once via PhysicsWorld.step(), not via
        // Particle.physicsStep(). While velocity was a plain Vector2 field on Particle that only
        // physicsStep() synchronised into the row, everything controls() wrote was silently
        // discarded each frame - gravity and collision kept working (they read and write the row
        // directly), but no player input had any effect at all. Every other test here drives
        // physicsStep(), so none of them can see it; this one drives the path the game actually uses.
        Player player = createForTesting(new FakeAnimationSource());
        when(Gdx.input.isKeyPressed(CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();
        getInstance().step(DELTA);

        // controls() gives vx = MOVE_SPEED * DELTA = 1, then the step's air resistance takes
        // vx += vx * -1 * DELTA, leaving 0.9 - rather than the 0 a discarded write would leave
        assertThat(player.getVx()).isCloseTo(0.9f, offset(0.01f));
    }

    @Test
    void drawInvokesBatchDrawWithAnimationFrame() {
        Player player = createForTesting(new FakeAnimationSource());
        Batch batch = mock(Batch.class);

        player.draw(batch);

        verify(batch).draw(any(TextureRegion.class), anyFloat(), anyFloat(), anyFloat(), anyFloat(),
            anyFloat(), anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

}
