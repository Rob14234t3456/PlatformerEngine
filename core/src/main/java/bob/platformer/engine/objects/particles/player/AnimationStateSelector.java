package bob.platformer.engine.objects.particles.player;

import java.util.Objects;

public class AnimationStateSelector {

    public static final float IDLE_FIDGET_SECONDS = 4f;

    private final TransientTrigger transientTrigger = new TransientTrigger();
    private final WallSlideRule wallSlideRule = new WallSlideRule();
    private final AirborneRule airborneRule = new AirborneRule();
    private final GroundedRule groundedRule = new GroundedRule();
    private final FacingLatch facingLatch = new FacingLatch();

    private AnimationState current = AnimationState.IDLE;
    private float heldTime;
    private float idleTime;

    public AnimationState select(PlayerMotionState motion, float delta) {
        heldTime += delta;

        AnimationState triggered = transientTrigger.poll(motion);
        AnimationState base = base(motion);
        AnimationState challenger = Objects.isNull(triggered) ? base : triggered;

        AnimationState next = isHeld(challenger) ? current : challenger;
        next = withIdleFidget(next, delta);

        if (next != current) {
            current = next;
            heldTime = 0f;
        }

        facingLatch.update(motion);
        return current;
    }

    public AnimationState getCurrent() {
        return current;
    }

    public float getFacing() {
        return facingLatch.getFacing();
    }

    private AnimationState base(PlayerMotionState motion) {
        AnimationState wallSlide = wallSlideRule.apply(motion);
        if (!Objects.isNull(wallSlide)) {
            return wallSlide;
        }
        AnimationState airborne = airborneRule.apply(motion);
        if (!Objects.isNull(airborne)) {
            return airborne;
        }
        return groundedRule.apply(motion);
    }

    private boolean isHeld(AnimationState challenger) {
        if (!current.isOneShot() || current.getInterruptibleBy().contains(challenger)) {
            return false;
        }
        return heldTime < Math.max(current.getMinHold(), current.getDuration());
    }

    private AnimationState withIdleFidget(AnimationState next, float delta) {
        if (next == AnimationState.IDLE) {
            idleTime += delta;
            if (idleTime > IDLE_FIDGET_SECONDS) {
                idleTime = 0f;
                return AnimationState.IDLE_FIDGET;
            }
        } else if (next != AnimationState.IDLE_FIDGET) {
            idleTime = 0f;
        }
        return next;
    }

}
