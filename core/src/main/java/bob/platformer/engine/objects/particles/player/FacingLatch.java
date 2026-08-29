package bob.platformer.engine.objects.particles.player;

public class FacingLatch {

    public static final float FACING_RIGHT = 1f;
    public static final float FACING_LEFT = -1f;
    public static final float MIN_FACING_SPEED_RATIO = .15f;

    private float facing = FACING_RIGHT;

    public float update(PlayerMotionState motion) {
        if (motion.getInputDir() != 0) {
            facing = Math.signum(motion.getInputDir());
        } else if (motion.getSpeedRatio() > MIN_FACING_SPEED_RATIO && motion.getTangentSpeed() != 0f) {
            facing = Math.signum(motion.getTangentSpeed());
        }
        return facing;
    }

    public float getFacing() {
        return facing;
    }

}
