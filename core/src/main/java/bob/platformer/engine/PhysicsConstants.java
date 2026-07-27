package bob.platformer.engine;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum PhysicsConstants {

    GRAVITY             (-12f),
    AIR_RESISTANCE      (1f),
    DEFAULT_FRICTION    (.005f);

    private final float value;

}
