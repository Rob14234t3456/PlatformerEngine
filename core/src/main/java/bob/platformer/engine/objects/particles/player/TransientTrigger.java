package bob.platformer.engine.objects.particles.player;

public class TransientTrigger {

    public static final float HARD_LANDING_IMPACT_SPEED = 5f;

    private boolean wasBounced;
    private boolean wasGrounded;
    private boolean wasJumpFired;

    public AnimationState poll(PlayerMotionState motion) {
        AnimationState triggered = null;

        if (motion.isBounced() && !wasBounced) {
            triggered = AnimationState.BOUNCE;
        } else if (motion.isGrounded() && !wasGrounded) {
            triggered = motion.getImpactSpeed() >= HARD_LANDING_IMPACT_SPEED
                ? AnimationState.LAND_HARD
                : AnimationState.LAND_SOFT;
        } else if (motion.isJumpFired() && !wasJumpFired) {
            triggered = AnimationState.JUMP_LAUNCH;
        }

        wasBounced = motion.isBounced();
        wasGrounded = motion.isGrounded();
        wasJumpFired = motion.isJumpFired();

        return triggered;
    }

}
