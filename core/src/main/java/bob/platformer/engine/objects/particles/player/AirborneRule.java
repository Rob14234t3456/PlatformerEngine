package bob.platformer.engine.objects.particles.player;

public class AirborneRule {

    public static final float FAST_FALL_VELOCITY = -11f;
    public static final float FALL_VELOCITY = -2f;
    public static final float RISE_VELOCITY = 2f;

    public AnimationState apply(PlayerMotionState motion) {
        if (motion.isGrounded()) {
            return null;
        }

        float verticalVelocity = motion.getVerticalVelocity();
        if (verticalVelocity < FAST_FALL_VELOCITY) {
            return AnimationState.FALL_FAST;
        }
        if (verticalVelocity < FALL_VELOCITY) {
            return AnimationState.FALL;
        }
        if (verticalVelocity <= RISE_VELOCITY) {
            return AnimationState.APEX;
        }
        return AnimationState.RISE;
    }

}
