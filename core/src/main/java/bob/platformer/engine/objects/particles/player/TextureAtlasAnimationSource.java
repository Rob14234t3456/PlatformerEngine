package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;

import java.util.EnumMap;
import java.util.Map;

public class TextureAtlasAnimationSource implements AnimationSource, Disposable {

    private static final float FRAME_DURATION = .15f;

    private final TextureAtlas textureAtlas;
    private final Map<PlayerStates, Animation<TextureRegion>> animations = new EnumMap<>(PlayerStates.class);

    public TextureAtlasAnimationSource(TextureAtlas textureAtlas) {
        this.textureAtlas = textureAtlas;
        for (PlayerStates state : PlayerStates.values()) {
            animations.put(state, new Animation<>(
                FRAME_DURATION, textureAtlas.findRegions(state.getRegionName()), Animation.PlayMode.LOOP));
        }
    }

    @Override
    public Animation<TextureRegion> getAnimation(PlayerStates state) {
        return animations.get(state);
    }

    @Override
    public void dispose() {
        textureAtlas.dispose();
    }

}
