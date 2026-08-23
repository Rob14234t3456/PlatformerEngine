package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

public final class AnimationClip {

    @Getter
    private final PlayMode playMode;

    @Getter
    private final float duration;

    private final List<TextureRegion> frames;
    private final float[] frameDurations;
    private final int[] sequence;
    private final float[] sequenceEnds;

    public static AnimationClip uniform(PlayMode playMode, List<? extends TextureRegion> frames,
                                        float frameDuration) {
        float[] frameDurations = new float[frames.size()];
        Arrays.fill(frameDurations, frameDuration);
        return new AnimationClip(playMode, frames, frameDurations);
    }

    public static AnimationClip perFrame(PlayMode playMode, List<? extends TextureRegion> frames,
                                         float... frameDurations) {
        return new AnimationClip(playMode, frames, frameDurations.clone());
    }

    private AnimationClip(PlayMode playMode, List<? extends TextureRegion> frames, float[] frameDurations) {
        if (frames.isEmpty()) {
            throw new IllegalArgumentException("an animation clip needs at least one frame");
        }
        if (frames.size() != frameDurations.length) {
            throw new IllegalArgumentException(
                "expected " + frames.size() + " frame durations but got " + frameDurations.length);
        }
        for (float frameDuration : frameDurations) {
            if (frameDuration <= 0f) {
                throw new IllegalArgumentException("frame durations must be positive but got " + frameDuration);
            }
        }

        this.playMode = playMode;
        this.frames = List.copyOf(frames);
        this.frameDurations = frameDurations;
        this.sequence = playMode.sequence(frames.size());
        this.sequenceEnds = new float[sequence.length];

        float elapsed = 0f;
        for (int step = 0; step < sequence.length; step++) {
            elapsed += frameDurations[sequence[step]];
            sequenceEnds[step] = elapsed;
        }
        this.duration = elapsed;
    }

    public int getFrameCount() {
        return frames.size();
    }

    public float getFrameDuration(int frameIndex) {
        return frameDurations[frameIndex];
    }

    public TextureRegion getFrame(int frameIndex) {
        return frames.get(frameIndex);
    }

    public int frameIndexAt(float elapsed) {
        return sequence[stepAt(elapsed)];
    }

    public TextureRegion frameAt(float elapsed) {
        return frames.get(frameIndexAt(elapsed));
    }

    public boolean isFinishedAt(float elapsed) {
        return !playMode.loops() && elapsed >= duration;
    }

    private int stepAt(float elapsed) {
        if (elapsed <= 0f) {
            return 0;
        }
        float clockTime = elapsed;
        if (playMode.loops()) {
            clockTime %= duration;
        } else if (clockTime >= duration) {
            return sequence.length - 1;
        }
        for (int step = 0; step < sequenceEnds.length; step++) {
            if (clockTime < sequenceEnds[step]) {
                return step;
            }
        }
        return sequence.length - 1;
    }

}
