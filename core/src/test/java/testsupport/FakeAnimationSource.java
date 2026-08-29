package testsupport;

import bob.platformer.engine.objects.particles.player.AnimationClip;
import bob.platformer.engine.objects.particles.player.AnimationSource;
import bob.platformer.engine.objects.particles.player.AnimationState;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Hand-written test double for {@link AnimationSource} that returns real, GL-free
 * {@link AnimationClip}s built from empty {@link TextureRegion}s (no {@code Texture}/GL context
 * required), so {@code Player} can be constructed and driven in a headless test JVM. Each state's
 * clip is built once and reused, so repeated lookups hand back the same instance and do not restart
 * the player's clock.
 */
public class FakeAnimationSource implements AnimationSource {

    private static final float FRAME_DURATION = .15f;

    private final Map<AnimationState, AnimationClip> clips = new EnumMap<>(AnimationState.class);

    public FakeAnimationSource() {
        for (AnimationState state : AnimationState.values()) {
            clips.put(state, AnimationClip.uniform(state.getPlayMode(),
                List.of(new TextureRegion(), new TextureRegion()), FRAME_DURATION));
        }
    }

    @Override
    public AnimationClip getClip(AnimationState state) {
        return clips.get(state);
    }

}
