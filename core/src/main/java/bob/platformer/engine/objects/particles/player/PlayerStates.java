package bob.platformer.engine.objects.particles.player;

import lombok.AllArgsConstructor;
import lombok.Getter;

import static bob.platformer.engine.objects.particles.player.PlayMode.LOOP;
import static bob.platformer.engine.objects.particles.player.PlayMode.NORMAL;

@Getter
@AllArgsConstructor
public enum PlayerStates {

    IDLE        ("playerv3/idle/idle", .11f, LOOP),
    WALKING     ("playerv3/walk/walk", .11f, LOOP),
    JUMPING     ("playerv3/rise/rise", .07f, NORMAL),
    FALLING     ("playerv3/fall/fall", .09f, LOOP);

    private final String regionName;
    private final float frameDuration;
    private final PlayMode playMode;

}
