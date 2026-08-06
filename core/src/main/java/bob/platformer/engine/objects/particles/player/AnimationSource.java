package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

public interface AnimationSource {

    Animation<TextureRegion> getAnimation(PlayerStates state);

}
