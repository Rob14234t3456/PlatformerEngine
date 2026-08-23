package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;

public class PlayerRenderer implements Disposable {

    public static final float PIXELS_PER_UNIT = 100f;

    public static final float FRAME_PX = 64f;
    public static final float FEET_BASELINE_PX = 5f;

    public static final float FRAME_SIZE = FRAME_PX / PIXELS_PER_UNIT;
    public static final float ORIGIN_X = FRAME_PX / 2f / PIXELS_PER_UNIT;
    public static final float ORIGIN_Y = FEET_BASELINE_PX / PIXELS_PER_UNIT;

    private static final float FACING_RIGHT = 1f;
    private static final float FACING_LEFT = -1f;

    private final AnimationSource animationSource;
    private final AnimationPlayer animationPlayer = new AnimationPlayer();

    private float facing = FACING_RIGHT;

    public PlayerRenderer(AnimationSource animationSource) {
        this.animationSource = animationSource;
    }

    public void draw(Batch batch, PlayerStates state, float x, float y, float velocityX, float delta,
                     float scaleX, float scaleY, float rotationDeg) {
        animationPlayer.setClip(animationSource.getClip(state));
        animationPlayer.advance(delta);
        updateFacing(velocityX);

        TextureRegion frame = animationPlayer.getCurrentFrame();

        batch.draw(frame,
            x - ORIGIN_X, y - ORIGIN_Y,
            ORIGIN_X, ORIGIN_Y,
            FRAME_SIZE, FRAME_SIZE,
            scaleX * facing, scaleY,
            rotationDeg);
    }

    public float getFacing() {
        return facing;
    }

    private void updateFacing(float velocityX) {
        if (velocityX > 0f) {
            facing = FACING_RIGHT;
        } else if (velocityX < 0f) {
            facing = FACING_LEFT;
        }
    }

    @Override
    public void dispose() {
        if (animationSource instanceof Disposable disposable) {
            disposable.dispose();
        }
    }

}
