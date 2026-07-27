package bob.platformer.engine.objects.particles.player;

import bob.platformer.engine.objects.particles.Particle;
import bob.platformer.engine.objects.solids.Solids;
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

    @Test
    void movingLeftWhenUngroundedAppliesSimpleVelocityChange() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_LEFT)).thenReturn(true);

        player.controls();

        assertThat(player.velocity.x).isCloseTo(-player.MOVE_SPEED * DELTA, offset(0.01f));
        assertThat(player.velocity.y).isCloseTo(0f, offset(0.01f));
    }

    @Test
    void movingRightWhenUngroundedAppliesSimpleVelocityChange() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();

        assertThat(player.velocity.x).isCloseTo(player.MOVE_SPEED * DELTA, offset(0.01f));
        assertThat(player.velocity.y).isCloseTo(0f, offset(0.01f));
    }

    @Test
    void movingLeftWhenGroundedProjectsAlongSolidEdge() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Particle.onSolid = Solids.createSolid();
        player.onSolidEdge = new Line2(new Vector2(0, 0), new Vector2(0, 1));
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_LEFT)).thenReturn(true);

        player.controls();

        assertThat(player.velocity.x).isCloseTo(0f, offset(0.01f));
        assertThat(player.velocity.y).isCloseTo(-1f, offset(0.01f));
    }

    @Test
    void movingRightWhenGroundedProjectsAlongSolidEdge() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Particle.onSolid = Solids.createSolid();
        player.onSolidEdge = new Line2(new Vector2(0, 0), new Vector2(0, 1));
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();

        assertThat(player.velocity.x).isCloseTo(0f, offset(0.01f));
        assertThat(player.velocity.y).isCloseTo(1f, offset(0.01f));
    }

    @Test
    void jumpWithNoDirectionalInputAppliesJumpSpeedAlongSolidNormal() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Particle.onSolid = Solids.createSolid();
        player.onSolidEdge = new Line2(new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyJustPressed(player.CONTROL_MOVE_JUMP)).thenReturn(true);

        player.controls();

        assertThat(player.velocity.x).isCloseTo(0f, offset(0.02f));
        assertThat(player.velocity.y).isCloseTo(player.JUMP_SPEED, offset(0.02f));
    }

    @Test
    void jumpWhileHoldingRightBiasesJumpAngleAndCarriesOverMoveVelocity() {
        // horizontal edge (normal (0,1)) with RIGHT held: controls() first runs moveRightonSolid,
        // giving a pre-jump velocity of (1,0) (MOVE_SPEED * DELTA); jump() then adds a jump vector
        // of magnitude JUMP_SPEED rotated -15 degrees from (0,1), i.e. (JUMP_SPEED*sin15, JUMP_SPEED*cos15)
        // ~= (2.329, 8.693), plus a .15f carry-over of the pre-jump velocity (0.15, 0):
        // total x = 1 + 2.329 + 0.15 = 3.479, total y = 0 + 8.693 + 0 = 8.693
        Player player = Player.createForTesting(new FakeAnimationSource());
        Particle.onSolid = Solids.createSolid();
        player.onSolidEdge = new Line2(new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyJustPressed(player.CONTROL_MOVE_JUMP)).thenReturn(true);
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_RIGHT)).thenReturn(true);

        player.controls();

        assertThat(player.velocity.x).isCloseTo(3.479f, offset(0.02f));
        assertThat(player.velocity.y).isCloseTo(8.693f, offset(0.02f));
    }

    @Test
    void jumpWhileHoldingLeftBiasesJumpAngleAndCarriesOverMoveVelocity() {
        // mirror image of the RIGHT case above: moveLeftAlongSolid gives a pre-jump velocity of
        // (-1,0), and the jump vector is rotated +15 degrees instead of -15, flipping the sign of x
        Player player = Player.createForTesting(new FakeAnimationSource());
        Particle.onSolid = Solids.createSolid();
        player.onSolidEdge = new Line2(new Vector2(0, 0), new Vector2(1, 0));
        when(Gdx.input.isKeyJustPressed(player.CONTROL_MOVE_JUMP)).thenReturn(true);
        when(Gdx.input.isKeyPressed(player.CONTROL_MOVE_LEFT)).thenReturn(true);

        player.controls();

        assertThat(player.velocity.x).isCloseTo(-3.479f, offset(0.02f));
        assertThat(player.velocity.y).isCloseTo(8.693f, offset(0.02f));
    }

    @Test
    void jumpIsIgnoredWhenNotGrounded() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        when(Gdx.input.isKeyJustPressed(player.CONTROL_MOVE_JUMP)).thenReturn(true);

        player.controls();

        assertThat(player.velocity.x).isCloseTo(0f, offset(0.01f));
        assertThat(player.velocity.y).isCloseTo(0f, offset(0.01f));
    }

    @Test
    void controlsResetToIdleWhenGroundedAndNoInput() {
        AnimationSource animationSource = mock(AnimationSource.class);
        when(animationSource.getAnimation(any(PlayerStates.class)))
            .thenReturn(new Animation<>(0.15f, new TextureRegion()));
        Player player = Player.createForTesting(animationSource);
        Particle.onSolid = Solids.createSolid();
        player.onSolidEdge = new Line2(new Vector2(0, 0), new Vector2(1, 0));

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
        Particle.onSolid = Solids.createSolid();
        player.onSolidEdge = new Line2(new Vector2(0, 0), new Vector2(1, 0));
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
        Particle.onSolid = Solids.createSolid();
        player.onSolidEdge = new Line2(new Vector2(0, 0), new Vector2(1, 0));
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
        player.velocity.set(0f, 5f);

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
        player.velocity.set(0f, -5f);

        player.controls();
        player.draw(mock(Batch.class));

        verify(animationSource).getAnimation(PlayerStates.FALLING);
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
