package testsupport;

import bob.platformer.engine.objects.particles.player.AnimationSource;
import bob.platformer.engine.objects.particles.player.PlayerStates;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

/**
 * Hand-written test double for {@link AnimationSource} that returns a real, GL-free
 * {@link Animation} built from an empty {@link TextureRegion} (no {@code Texture}/GL context
 * required), so {@code Player} can be constructed and driven in a headless test JVM.
 */
public class FakeAnimationSource implements AnimationSource {

    private static final float FRAME_DURATION = .15f;

    @Override
    public Animation<TextureRegion> getAnimation(PlayerStates state) {
        return new Animation<>(FRAME_DURATION, new TextureRegion());
    }

}
