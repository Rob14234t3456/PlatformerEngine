package bob.platformer.engine.objects.particles.player;

import lombok.Getter;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

import static bob.platformer.engine.objects.particles.player.PlayMode.LOOP;
import static bob.platformer.engine.objects.particles.player.PlayMode.LOOP_PINGPONG;
import static bob.platformer.engine.objects.particles.player.PlayMode.NORMAL;

@Getter
public enum AnimationState {

    IDLE            ("playerv3/idle/idle",                  LOOP,           8,  0f,     .11f),
    IDLE_FIDGET     ("playerv3/idle_fidget/idle_fidget",     NORMAL,        10,  0f,     .07f),
    WALK            ("playerv3/walk/walk",                  LOOP,           8,  0f,     .11f),
    RUN             ("playerv3/run/run",                    LOOP,           8,  0f,     .08f),
    SKID            ("playerv3/skid/skid",                  NORMAL,         6,  0f,     .05f),
    SLOPE_BRACE     ("playerv3/slope_brace/slope_brace",    LOOP,           5,  0f,     .13f),
    SLIDE           ("playerv3/slide/slide",                LOOP,           6,  0f,     .09f),
    LAND_SOFT       ("playerv3/land_soft/land_soft",        NORMAL,         4,  .10f,   .045f),
    LAND_HARD       ("playerv3/land_hard/land_hard",        NORMAL,         6,  .16f,   .035f, .045f, .05f, .05f, .06f, .07f),
    JUMP_LAUNCH     ("playerv3/jump_launch/jump_launch",    NORMAL,         4,  .12f,   .03f, .035f, .045f, .05f),
    BOUNCE          ("playerv3/bounce/bounce",              NORMAL,         4,  .12f,   .035f, .04f, .05f, .06f),
    RISE            ("playerv3/rise/rise",                  NORMAL,         4,  0f,     .07f),
    APEX            ("playerv3/apex/apex",                  LOOP_PINGPONG,  3,  0f,     .08f),
    FALL            ("playerv3/fall/fall",                  LOOP,           6,  0f,     .09f),
    FALL_FAST       ("playerv3/fall_fast/fall_fast",        NORMAL,         4,  0f,     .05f),
    WALL_SLIDE      ("playerv3/wall_slide/wall_slide",      LOOP,           6,  0f,     .10f);

    private static final Set<AnimationState> ONE_SHOTS =
        EnumSet.of(IDLE_FIDGET, LAND_SOFT, LAND_HARD, JUMP_LAUNCH, BOUNCE);

    static {
        LAND_SOFT.interruptibleBy = Set.of(JUMP_LAUNCH, BOUNCE);
        LAND_HARD.interruptibleBy = Set.of(JUMP_LAUNCH, BOUNCE);
        JUMP_LAUNCH.interruptibleBy = Set.of(BOUNCE, LAND_SOFT, LAND_HARD);
        BOUNCE.interruptibleBy = Set.of(JUMP_LAUNCH);
        IDLE_FIDGET.interruptibleBy = EnumSet.complementOf(EnumSet.of(IDLE, IDLE_FIDGET));
    }

    private final String regionName;
    private final PlayMode playMode;
    private final int frameCount;
    private final float minHold;
    private final float duration;
    private final float[] frameDurations;

    private Set<AnimationState> interruptibleBy = Set.of();

    AnimationState(String regionName, PlayMode playMode, int frameCount, float minHold,
                   float... frameDurations) {
        if (frameDurations.length != 1 && frameDurations.length != frameCount) {
            throw new IllegalArgumentException(
                "expected 1 or " + frameCount + " frame durations but got " + frameDurations.length);
        }

        this.regionName = regionName;
        this.playMode = playMode;
        this.frameCount = frameCount;
        this.minHold = minHold;

        if (frameDurations.length == 1) {
            this.frameDurations = new float[frameCount];
            Arrays.fill(this.frameDurations, frameDurations[0]);
        } else {
            this.frameDurations = frameDurations.clone();
        }

        float elapsed = 0f;
        for (int frameIndex : playMode.sequence(frameCount)) {
            elapsed += this.frameDurations[frameIndex];
        }
        this.duration = elapsed;
    }

    public float[] getFrameDurations() {
        return frameDurations.clone();
    }

    public boolean isOneShot() {
        return ONE_SHOTS.contains(this);
    }

}
