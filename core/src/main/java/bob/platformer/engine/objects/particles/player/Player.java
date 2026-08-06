package bob.platformer.engine.objects.particles.player;

import bob.platformer.engine.objects.particles.Particle;
import bob.platformer.engine.render.Renderable;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Disposable;

import java.util.Objects;

public class Player extends Particle implements Renderable {

    // singleton
    private static Player INSTANCE;

    // render-only footprint; matches the 1x1, unscaled Sprite this used to extend, so the drawn
    // result is unchanged now that Particle no longer carries any Sprite state to derive it from
    private static final float WIDTH = 1f;
    private static final float HEIGHT = 1f;

    private final AnimationSource animationSource;

    private Player(AnimationSource animationSource) {
        super();

        this.animationSource = animationSource;
        animationTime = 0;

        playerState = PlayerStates.IDLE;
    }

    public final int CONTROL_MOVE_RIGHT = Input.Keys.D;
    public final int CONTROL_MOVE_LEFT = Input.Keys.A;
    public final int CONTROL_MOVE_JUMP = Input.Keys.W;

    public final float MOVE_SPEED = 10f;
    public final float JUMP_SPEED = 9f;

    private float animationTime;
    private PlayerStates playerState;

    public static Player getInstance() {

        if (Objects.isNull(INSTANCE)) {
            FileHandle atlasFile = Gdx.files.internal("packs/pack.atlas");
            INSTANCE = new Player(new TextureAtlasAnimationSource(new TextureAtlas(atlasFile)));
        }
        return INSTANCE;
    }

    /**
     * Whether the singleton has been created yet, without creating it. Lets code that only cares
     * "if there's a player, is it on me" (see {@code Solid.logic()}'s platform-carry check) avoid
     * forcing a real {@code Player} into existence - and the disk/atlas load that comes with it -
     * merely by asking the question.
     */
    public static boolean hasInstance() {
        return Objects.nonNull(INSTANCE);
    }

    public static Player createForTesting(AnimationSource animationSource) {
        return new Player(animationSource);
    }

    public static void setInstanceForTesting(Player player) {
        INSTANCE = player;
    }

    public void dispose() {
        if (animationSource instanceof Disposable) {
            ((Disposable) animationSource).dispose();
        }
    }

    public void controls() {

        playerState = PlayerStates.IDLE;

        float delta = Gdx.graphics.getDeltaTime();

        if (Gdx.input.isKeyPressed(CONTROL_MOVE_LEFT)) {
            playerState = PlayerStates.WALKING;
            moveLeft(delta);
        }

        if (Gdx.input.isKeyPressed(CONTROL_MOVE_RIGHT)) {
            playerState = PlayerStates.WALKING;
            moveRight(delta);
        }

        if (Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP) && Objects.nonNull(getContactSolid())) {
            jump();
        }

        if (Objects.isNull(getContactSolid())) {
            if (getVy() > 0) {
                playerState = PlayerStates.JUMPING;
            } else {
                playerState = PlayerStates.FALLING;
            }
        }
    }

    private void moveLeft(float delta) {

        if (Objects.nonNull(getContactSolid())) {
            moveLeftAlongSolid(delta);
        } else {
            addVelocity(-MOVE_SPEED * delta, 0);
        }
    }

    private void moveRight(float delta) {

        if (Objects.nonNull(getContactSolid())) {
            moveRightAlongSolid(delta);
        } else {
            addVelocity(MOVE_SPEED * delta, 0);
        }
    }

    private void moveLeftAlongSolid(float delta) {

        Vector2 edgeOrientation = getContactEdge().getNormal().rotate90(1);
        edgeOrientation.nor().scl(MOVE_SPEED).scl(delta);
        addVelocity(edgeOrientation.x, edgeOrientation.y);
    }

    private void moveRightAlongSolid(float delta) {

        Vector2 edgeOrientation = getContactEdge().getNormal().rotate90(1);
        edgeOrientation.nor().scl(-MOVE_SPEED).scl(delta);
        addVelocity(edgeOrientation.x, edgeOrientation.y);
    }

    private void jump() {

        Vector2 jumpAcceleration = getContactEdge().getNormal().nor().scl(JUMP_SPEED);
        float velocityInfluenceX = getVx() * .15f;
        float velocityInfluenceY = getVy() * .15f;

        if (Gdx.input.isKeyPressed(CONTROL_MOVE_RIGHT)) {
            jumpAcceleration.rotateDeg(-15f);
        }

        if (Gdx.input.isKeyPressed(CONTROL_MOVE_LEFT)) {
            jumpAcceleration.rotateDeg(15f);
        }

        addVelocity(jumpAcceleration.x + velocityInfluenceX, jumpAcceleration.y + velocityInfluenceY);
    }

    @Override
    public void draw(Batch batch) {

        animationTime += Gdx.graphics.getDeltaTime();
        TextureRegion currentFrame = animationSource.getAnimation(playerState).getKeyFrame(animationTime);

        // flip the animation to the player's x velocity orientation
        currentFrame.flip(currentFrame.isFlipX() && getVx() > 0
            || !currentFrame.isFlipX() && getVx() < 0, false);

        batch.draw(currentFrame, getX(), getY(),
            -(WIDTH * 0.3f), -HEIGHT + 1f, 1, 1, .3f, .3f, 0f);
    }

}
