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
    private final Map<AnimationState, AnimationClip> clips = new EnumMap<>(AnimationState.class);

    public TextureAtlasAnimationSource(TextureAtlas textureAtlas) {
        this.textureAtlas = textureAtlas;
        for (AnimationState state : AnimationState.values()) {
            Array<AtlasRegion> regions = textureAtlas.findRegions(state.getRegionName());
            List<TextureRegion> frames = new ArrayList<>(regions.size);
            for (TextureRegion region : regions) {
                frames.add(region);
            }
            clips.put(state, AnimationClip.perFrame(state.getPlayMode(), frames, state.getFrameDurations()));
        }
    }

    @Override
    public AnimationClip getClip(AnimationState state) {
        return clips.get(state);
    }

    @Override
    public void dispose() {
        textureAtlas.dispose();
    }

}
