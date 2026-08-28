package bob.platformer.engine.objects.particles.player;

public class WallSlideRule {

    public static final float MAX_WALL_GRAVITY_ALIGNMENT = .35f;

    public AnimationState apply(PlayerMotionState motion) {
        if (motion.hasContact()
            && motion.getGravityAlignment() < MAX_WALL_GRAVITY_ALIGNMENT
            && motion.getVerticalVelocity() < 0f) {
            return AnimationState.WALL_SLIDE;
        }
        return null;
    }

}
