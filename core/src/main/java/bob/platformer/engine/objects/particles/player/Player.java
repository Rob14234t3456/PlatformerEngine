package bob.platformer.engine.objects.particles.player;

import bob.platformer.engine.objects.particles.Particle;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;

import java.util.Objects;

public class Player extends Particle {
    // singleton

    public final int CONTROL_MOVE_RIGHT = Input.Keys.D;
    public final int CONTROL_MOVE_LEFT = Input.Keys.A;
    public final int CONTROL_MOVE_JUMP = Input.Keys.W;

    public final float MOVE_SPEED = 10f;
    public final float JUMP_SPEED = 9f;

    private float animationTime;
    private PlayerStates playerState;

    private static Player INSTANCE;

    private Player() {
        super();
        setOriginCenter();

        animationTime = 0;

        playerState = PlayerStates.IDLE;
    }

    public static Player getInstance() {
        if (Objects.isNull(INSTANCE)) {
            INSTANCE = new Player();
        }
        return INSTANCE;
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

        if (Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP) && Objects.nonNull(onSolid)) {
            jump();
        }

        if (Objects.isNull(onSolid)) {
            if (velocity.y > 0) {
                playerState = PlayerStates.JUMPING;
            } else {
                playerState = PlayerStates.FALLING;
            }
        }
    }

    private void moveLeft(float delta) {
        if (Objects.nonNull(onSolid)) {
            moveLeftAlongSolid(delta);
        } else {
            this.velocity.x -= MOVE_SPEED * delta;
        }
    }

    private void moveRight(float delta) {
        if (Objects.nonNull(onSolid)) {
            moveRightAlongSolid(delta);
        } else {
            this.velocity.x += MOVE_SPEED * delta;
        }
    }

    private void moveLeftAlongSolid(float delta) {
        Vector2 edgeOrientation = onSolidEdge.getNormal().rotate90(1);
        this.velocity.add(edgeOrientation.nor().scl(MOVE_SPEED).scl(delta));
    }

    private void moveRightAlongSolid(float delta) {
        Vector2 edgeOrientation = onSolidEdge.getNormal().rotate90(1);
        this.velocity.add(edgeOrientation.nor().scl(-MOVE_SPEED).scl(delta));
    }

    private void jump() {
        Vector2 jumpAcceleration = onSolidEdge.getNormal().nor().scl(JUMP_SPEED);
        Vector2 velocityInfluence = velocity.cpy().scl(.15f);

        if (Gdx.input.isKeyPressed(CONTROL_MOVE_RIGHT)) {
            jumpAcceleration.rotateDeg(-15f);
        }

        if (Gdx.input.isKeyPressed(CONTROL_MOVE_LEFT)) {
            jumpAcceleration.rotateDeg(15f);
        }

        this.velocity
            .add(jumpAcceleration)
            .add(velocityInfluence);
    }

    @Override
    public void draw(Batch batch) {
        animationTime += Gdx.graphics.getDeltaTime();
        TextureRegion currentFrame = playerState.getAnimation().getKeyFrame(animationTime);

        // flip the animation to the player's x velocity orientation
        currentFrame.flip(currentFrame.isFlipX() && velocity.x > 0
            || !currentFrame.isFlipX() && velocity.x < 0, false);

        float width = getWidth() * getScaleX();
        float height = getHeight() * getScaleY();
        batch.draw(currentFrame, getX(), getY(),
            -(width * 0.3f), -(height) + 1f, 1, 1, .3f, .3f, 0f);
    }

}
