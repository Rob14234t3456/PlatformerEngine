package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureAtlas.AtlasRegion;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class TextureAtlasAnimationSource implements AnimationSource, Disposable {

    private final TextureAtlas textureAtlas;
    private final Map<PlayerStates, AnimationClip> clips = new EnumMap<>(PlayerStates.class);

    public TextureAtlasAnimationSource(TextureAtlas textureAtlas) {
        this.textureAtlas = textureAtlas;
        for (PlayerStates state : PlayerStates.values()) {
            Array<AtlasRegion> regions = textureAtlas.findRegions(state.getRegionName());
            List<TextureRegion> frames = new ArrayList<>(regions.size);
            for (TextureRegion region : regions) {
                frames.add(region);
            }
            clips.put(state, AnimationClip.uniform(state.getPlayMode(), frames, state.getFrameDuration()));
        }
    }

    @Override
    public AnimationClip getClip(PlayerStates state) {
        return clips.get(state);
    }

    @Override
    public void dispose() {
        textureAtlas.dispose();
    }

}
