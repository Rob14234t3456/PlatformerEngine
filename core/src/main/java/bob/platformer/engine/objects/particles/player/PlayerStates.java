package bob.platformer.engine.objects.particles.player;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

public enum PlayerStates {

    IDLE        ("playerv2/idle/idle"),
    WALKING     ("playerv2/walking/walking"),
    JUMPING     ("playerv2/jumping/jumping"),
    FALLING     ("playerv2/falling/falling");

    private final Animation<TextureRegion> animation;
    private final TextureAtlas textureAtlas = new TextureAtlas(Gdx.files.internal("packs/pack.atlas"));

    PlayerStates(String animationPath) {

        this.animation = new Animation<>(
            .15f, textureAtlas.findRegions(animationPath), Animation.PlayMode.LOOP);
    }

    public Animation<TextureRegion> getAnimation() {
        return this.animation;
    }

}
