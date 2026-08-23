package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static bob.platformer.engine.objects.particles.player.PlayMode.LOOP;
import static bob.platformer.engine.objects.particles.player.PlayerRenderer.FRAME_SIZE;
import static bob.platformer.engine.objects.particles.player.PlayerRenderer.ORIGIN_X;
import static bob.platformer.engine.objects.particles.player.PlayerRenderer.ORIGIN_Y;
import static bob.platformer.engine.objects.particles.player.PlayerStates.IDLE;
import static bob.platformer.engine.objects.particles.player.PlayerStates.WALKING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlayerRendererTest {

    private static final float FRAME_DURATION = .15f;

    private static final int ARG_REGION = 0;
    private static final int ARG_X = 1;
    private static final int ARG_Y = 2;
    private static final int ARG_ORIGIN_X = 3;
    private static final int ARG_ORIGIN_Y = 4;
    private static final int ARG_WIDTH = 5;
    private static final int ARG_HEIGHT = 6;
    private static final int ARG_SCALE_X = 7;
    private static final int ARG_SCALE_Y = 8;
    private static final int ARG_ROTATION = 9;

    private final TextureRegion firstFrame = new TextureRegion();
    private final TextureRegion secondFrame = new TextureRegion();
    private final AnimationClip clip =
        AnimationClip.uniform(LOOP, List.of(firstFrame, secondFrame), FRAME_DURATION);

    private AnimationSource animationSource;
    private Batch batch;
    private Object[] drawArguments;

    interface DisposableAnimationSource extends AnimationSource, Disposable {
    }

    @BeforeEach
    void setUp() {
        animationSource = mock(AnimationSource.class);
        when(animationSource.getClip(any())).thenReturn(clip);

        batch = mock(Batch.class);
        doAnswer(invocation -> {
            drawArguments = invocation.getArguments();
            return null;
        }).when(batch).draw(any(TextureRegion.class), anyFloat(), anyFloat(), anyFloat(), anyFloat(),
            anyFloat(), anyFloat(), anyFloat(), anyFloat(), anyFloat());
    }

    private float floatArgument(int index) {
        assertThat(drawArguments).as("batch.draw was never called").isNotNull();
        return (float) drawArguments[index];
    }

    @Test
    void drawAnchorsTheQuadSoThatTheGivenPositionIsTheFeetPivot() {
        PlayerRenderer renderer = new PlayerRenderer(animationSource);

        renderer.draw(batch, IDLE, 3f, 2f, 0f, 0f, 1f, 1f, 0f);

        assertThat(floatArgument(ARG_X)).isCloseTo(3f - 0.32f, offset(1e-5f));
        assertThat(floatArgument(ARG_Y)).isCloseTo(2f - 0.05f, offset(1e-5f));
        assertThat(floatArgument(ARG_ORIGIN_X)).isCloseTo(0.32f, offset(1e-5f));
        assertThat(floatArgument(ARG_ORIGIN_Y)).isCloseTo(0.05f, offset(1e-5f));
    }

    @Test
    void drawUsesAUniformSquareQuadForTheSixtyFourPixelFrames() {
        PlayerRenderer renderer = new PlayerRenderer(animationSource);

        renderer.draw(batch, IDLE, 0f, 0f, 0f, 0f, 1f, 1f, 0f);

        assertThat(floatArgument(ARG_WIDTH)).isCloseTo(0.64f, offset(1e-5f));
        assertThat(floatArgument(ARG_HEIGHT)).isCloseTo(0.64f, offset(1e-5f));
    }

    @Test
    void anchorConstantsMatchTheQuad() {
        assertThat(ORIGIN_X).isCloseTo(FRAME_SIZE / 2f, offset(1e-5f));
        assertThat(ORIGIN_Y).isCloseTo(0.05f, offset(1e-5f));
        assertThat(FRAME_SIZE).isCloseTo(0.64f, offset(1e-5f));
    }

    @Test
    void drawTakesTheFrameFromTheGivenStatesAnimation() {
        PlayerRenderer renderer = new PlayerRenderer(animationSource);

        renderer.draw(batch, WALKING, 0f, 0f, 0f, 0f, 1f, 1f, 0f);

        verify(animationSource).getClip(WALKING);
        assertThat(drawArguments[ARG_REGION]).isSameAs(firstFrame);
    }

    @Test
    void movingRightDrawsWithPositiveScaleX() {
        PlayerRenderer renderer = new PlayerRenderer(animationSource);

        renderer.draw(batch, WALKING, 0f, 0f, 5f, 0f, 1f, 1f, 0f);

        assertThat(renderer.getFacing()).isEqualTo(1f);
        assertThat(floatArgument(ARG_SCALE_X)).isCloseTo(1f, offset(1e-5f));
    }

    @Test
    void movingLeftDrawsWithNegativeScaleXRatherThanFlippingTheSharedRegion() {
        PlayerRenderer renderer = new PlayerRenderer(animationSource);

        renderer.draw(batch, WALKING, 0f, 0f, -5f, 0f, 1f, 1f, 0f);

        assertThat(renderer.getFacing()).isEqualTo(-1f);
        assertThat(floatArgument(ARG_SCALE_X)).isCloseTo(-1f, offset(1e-5f));
        assertThat(firstFrame.isFlipX())
            .as("the atlas-owned region must never be mutated")
            .isFalse();
        assertThat(secondFrame.isFlipX()).isFalse();
    }

    @Test
    void facingIsHeldWhileStandingStill() {
        PlayerRenderer renderer = new PlayerRenderer(animationSource);

        renderer.draw(batch, WALKING, 0f, 0f, -5f, 0f, 1f, 1f, 0f);
        renderer.draw(batch, IDLE, 0f, 0f, 0f, 0f, 1f, 1f, 0f);

        assertThat(renderer.getFacing()).isEqualTo(-1f);
        assertThat(floatArgument(ARG_SCALE_X)).isCloseTo(-1f, offset(1e-5f));
    }

    @Test
    void scaleAndRotationArePassedThroughToTheDrawCall() {
        PlayerRenderer renderer = new PlayerRenderer(animationSource);

        renderer.draw(batch, IDLE, 0f, 0f, 0f, 0f, 1.25f, 0.8f, 15f);

        assertThat(floatArgument(ARG_SCALE_X)).isCloseTo(1.25f, offset(1e-5f));
        assertThat(floatArgument(ARG_SCALE_Y)).isCloseTo(0.8f, offset(1e-5f));
        assertThat(floatArgument(ARG_ROTATION)).isCloseTo(15f, offset(1e-5f));
    }

    @Test
    void horizontalScaleCombinesWithFacing() {
        PlayerRenderer renderer = new PlayerRenderer(animationSource);

        renderer.draw(batch, WALKING, 0f, 0f, -5f, 0f, 1.25f, 1f, 0f);

        assertThat(floatArgument(ARG_SCALE_X)).isCloseTo(-1.25f, offset(1e-5f));
    }

    @Test
    void animationTimeAdvancesByTheGivenDelta() {
        PlayerRenderer renderer = new PlayerRenderer(animationSource);

        renderer.draw(batch, IDLE, 0f, 0f, 0f, 0f, 1f, 1f, 0f);
        assertThat(drawArguments[ARG_REGION]).isSameAs(firstFrame);

        renderer.draw(batch, IDLE, 0f, 0f, 0f, FRAME_DURATION, 1f, 1f, 0f);
        assertThat(drawArguments[ARG_REGION]).isSameAs(secondFrame);
    }

    @Test
    void disposeDisposesADisposableAnimationSource() {
        DisposableAnimationSource disposableSource = mock(DisposableAnimationSource.class);
        PlayerRenderer renderer = new PlayerRenderer(disposableSource);

        renderer.dispose();

        verify(disposableSource).dispose();
    }

    @Test
    void disposeToleratesAnAnimationSourceThatOwnsNothing() {
        PlayerRenderer renderer = new PlayerRenderer(animationSource);

        assertThatCode(renderer::dispose).doesNotThrowAnyException();
    }

}
