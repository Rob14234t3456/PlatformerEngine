package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.math.Vector2;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public final class PlayerMotionState {

    private final boolean grounded;

    @Getter(AccessLevel.NONE)
    private final boolean hasContact;

    @Builder.Default
    private final Vector2 groundNormal = new Vector2(0f, 1f);

    @Builder.Default
    private final Vector2 contactNormal = new Vector2(0f, 1f);

    private final float surfaceAngleDeg;
    private final float gravityAlignment;
    private final float tangentSpeed;
    private final float normalSpeed;
    private final float speedRatio;
    private final float verticalVelocity;
    private final float airTime;
    private final float groundTime;
    private final float impactSpeed;
    private final int inputDir;
    private final boolean jumpFired;
    private final boolean bounced;

    public boolean hasContact() {
        return hasContact;
    }

}
