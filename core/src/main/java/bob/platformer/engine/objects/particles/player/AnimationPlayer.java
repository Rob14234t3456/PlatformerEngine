package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import lombok.Getter;

public class AnimationPlayer {

    @Getter
    private AnimationClip clip;

    @Getter
    private float elapsed;

    public void setClip(AnimationClip clip) {
        if (this.clip == clip) {
            return;
        }
        this.clip = clip;
        restart();
    }

    public void advance(float delta) {
        elapsed += clockDelta(delta);
    }

    public void restart() {
        elapsed = 0f;
    }

    public int getCurrentFrameIndex() {
        return clip.frameIndexAt(elapsed);
    }

    public TextureRegion getCurrentFrame() {
        return clip.frameAt(elapsed);
    }

    public boolean isFinished() {
        return clip != null && clip.isFinishedAt(elapsed);
    }

    private float clockDelta(float delta) {
        return delta;
    }

}
