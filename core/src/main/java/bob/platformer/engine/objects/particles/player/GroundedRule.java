package bob.platformer.engine.objects.particles.player;

public class GroundedRule {

    public static final float MIN_SKID_SPEED_RATIO = .4f;
    public static final float STEEP_SLOPE_DEGREES = 32f;
    public static final float MAX_BRACE_SPEED_RATIO = .15f;
    public static final float MIN_RUN_SPEED_RATIO = .55f;
    public static final float MIN_WALK_SPEED_RATIO = .05f;

    public AnimationState apply(PlayerMotionState motion) {
        if (!motion.isGrounded()) {
            return null;
        }

        float speedRatio = motion.getSpeedRatio();

        if (isOpposingInput(motion) && speedRatio > MIN_SKID_SPEED_RATIO) {
            return AnimationState.SKID;
        }
        if (isSteep(motion)) {
            if (motion.getInputDir() == 0 && isMovingDownSlope(motion)) {
                return AnimationState.SLIDE;
            }
            if (speedRatio < MAX_BRACE_SPEED_RATIO) {
                return AnimationState.SLOPE_BRACE;
            }
        }
        if (speedRatio >= MIN_RUN_SPEED_RATIO) {
            return AnimationState.RUN;
        }
        if (speedRatio >= MIN_WALK_SPEED_RATIO) {
            return AnimationState.WALK;
        }
        return AnimationState.IDLE;
    }

    private boolean isOpposingInput(PlayerMotionState motion) {
        return motion.getInputDir() * motion.getTangentSpeed() < 0f;
    }

    private boolean isSteep(PlayerMotionState motion) {
        return motion.getSurfaceAngleDeg() > STEEP_SLOPE_DEGREES;
    }

    private boolean isMovingDownSlope(PlayerMotionState motion) {
        return motion.getTangentSpeed() * motion.getGroundNormal().x > 0f;
    }

}
