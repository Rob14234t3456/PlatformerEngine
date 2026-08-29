package bob.platformer.engine.objects.particles.player;

import bob.platformer.engine.objects.particles.Particle;
import bob.platformer.engine.render.Renderable;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import util.geometry.Line2;

import java.util.Objects;

public class Player extends Particle implements Renderable {

    // singleton
    private static Player INSTANCE;

    private final PlayerRenderer renderer;

    private Player(AnimationSource animationSource) {
        super();

        this.renderer = new PlayerRenderer(animationSource);

        setBounce(.2f);
    }

    public static final int CONTROL_MOVE_RIGHT = Input.Keys.D;
    public static final int CONTROL_MOVE_LEFT = Input.Keys.A;
    public static final int CONTROL_MOVE_JUMP = Input.Keys.W;

    public static final float MOVE_SPEED = 10f;
    public static final float JUMP_SPEED = 9f;
    public static final float RETAINED_JUMP_VELOCITY = .8f;

    /**
     * How long a jump press stays live, waiting for the player to become grounded.
     *
     * <p>Without this, jumping requires {@code isKeyJustPressed} and a contact to land on the same
     * frame. That is merely unforgiving for a non-bouncy player (who holds continuous contact while
     * on the ground), but close to unusable for a bouncy one: a particle with {@code bounce > 0}
     * deliberately leaves the surface after every hit, so it holds contact on a minority of frames
     * and a press is more likely to fall in one of the gaps than on a contact frame.
     */
    public static final float JUMP_BUFFER_SECONDS = .16f;

    /**
     * How long a surface contact keeps counting after it ends - both for {@link #isGrounded()} and
     * for {@link #canJump()}.
     *
     * <p>The other half of the same problem. Contact is a per-frame fact - the sweep sets it on the
     * frame a hit resolves and clears it on every frame that resolves nothing - so a bouncing player
     * is contact-less for whole frames <i>between</i> bounces even while visibly running along a
     * surface. Treating those gaps as mid-air would flip controls and animation back and forth every
     * frame however {@link #MAX_SLIDE_NORMAL_SPEED} is tuned, because on those frames there is no
     * contact edge to measure against in the first place. Doubles as conventional coyote time when
     * walking off a ledge.
     */
    public static final float GROUND_MEMORY_SECONDS = .1f;

    /**
     * The largest speed <i>along the contact edge's normal</i> that still counts as sliding along
     * that surface rather than bouncing off it.
     *
     * <p>Velocity splits into a tangential part (travel along the surface) and a normal part
     * (departure from it), and only the normal part distinguishes the two cases - a fast slide and a
     * slow one are both slides - so that is what is measured. Below this the player is grounded for
     * the purposes of animation and controls; above it they are genuinely airborne.
     *
     * <p>This deliberately does <b>not</b> gate jumping - see {@link #canJump()}. Touching a surface
     * is what makes a jump possible; how fast you are leaving it only decides whether you look and
     * steer like you are running along it.
     *
     * <p>Note what this costs a non-bouncy player: <b>nothing</b>. {@code PhysicsSystem} resolves a
     * hit to {@code tangent * (1 - friction) - normal * bounce}, so at {@code bounce = 0} - the
     * default for every particle - the normal component after a hit is exactly zero, and every
     * contact classifies as a slide. The threshold only starts discriminating once a body actually
     * bounces.
     */
    public static final float MAX_SLIDE_NORMAL_SPEED = 1.5f;

    private final AnimationStateSelector animationStateSelector = new AnimationStateSelector();

    private AnimationState animationState = AnimationState.IDLE;
    private float facing = FacingLatch.FACING_RIGHT;

    /**
     * The normal of the last surface the player was <i>sliding along</i>, used to steer
     * ground-relative movement. Kept so that movement still works during the
     * {@link #GROUND_MEMORY_SECONDS} window, when there is no live contact edge to read one from.
     *
     * <p>Separate from {@link #contactNormal} on purpose: a hard bounce off a wall must not become
     * the surface that walking is projected onto. Sharing one field, a player still grounded on
     * memory from the floor who clips a wall would have their next LEFT/RIGHT input projected along
     * the <i>wall</i> tangent - i.e. pressing left would accelerate them straight up.
     */
    private final Vector2 groundNormal = new Vector2(0f, 1f);

    /**
     * The normal of the last surface the player touched <i>at all</i>, slide or bounce, used to aim
     * the jump. This is the surface a jump pushes off, so a bounce off a wall gives a wall jump.
     */
    private final Vector2 contactNormal = new Vector2(0f, 1f);

    private float timeSinceGrounded = Float.POSITIVE_INFINITY;
    private float timeSinceContact = Float.POSITIVE_INFINITY;
    private float timeSinceJumpPressed = Float.POSITIVE_INFINITY;
    private float groundTime;

    private boolean jumpFired;
    private boolean bounced;

    public static Player getInstance() {
        if (Objects.isNull(INSTANCE)) {
            FileHandle atlasFile = Gdx.files.internal("packs/pack.atlas");
            INSTANCE = new Player(new TextureAtlasAnimationSource(new TextureAtlas(atlasFile)));
        }
        return INSTANCE;
    }

    /**
     * Whether the singleton has been created yet, without creating it. Lets code that only cares
     * "is there a player at all" avoid forcing a real {@code Player} into existence - and the
     * disk/atlas load that comes with it - merely by asking the question.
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
        renderer.dispose();
    }

    public void controls() {
        float delta = Gdx.graphics.getDeltaTime();

        jumpFired = false;
        bounced = false;

        // before anything reads isGrounded(), and before jump() perturbs the velocity the sliding
        // test is measured against
        updateGroundContact(delta);

        int inputDir = 0;

        if (Gdx.input.isKeyPressed(CONTROL_MOVE_LEFT)) {
            inputDir--;
            moveLeft(delta);
        }

        if (Gdx.input.isKeyPressed(CONTROL_MOVE_RIGHT)) {
            inputDir++;
            moveRight(delta);
        }

        if (timeSinceJumpPressed <= JUMP_BUFFER_SECONDS && canJump()) {
            jump();
        }

        animationState = animationStateSelector.select(motionState(inputDir), delta);
        facing = animationStateSelector.getFacing();
    }

    public PlayerMotionState motionState(int inputDir) {
        Vector2 tangent = groundNormal.cpy().rotate90(-1);

        float tangentSpeed = getVx() * tangent.x + getVy() * tangent.y;
        float normalSpeed = getVx() * groundNormal.x + getVy() * groundNormal.y;

        return PlayerMotionState.builder()
            .grounded(isGrounded())
            .hasContact(canJump())
            .groundNormal(groundNormal.cpy())
            .contactNormal(contactNormal.cpy())
            .surfaceAngleDeg(MathUtils.acos(MathUtils.clamp(groundNormal.y, -1f, 1f))
                * MathUtils.radiansToDegrees)
            .gravityAlignment(groundNormal.y)
            .tangentSpeed(tangentSpeed)
            .normalSpeed(normalSpeed)
            .speedRatio(Math.abs(tangentSpeed) / MOVE_SPEED)
            .verticalVelocity(getVy())
            .airTime(timeSinceGrounded)
            .groundTime(groundTime)
            .impactSpeed(getImpactSpeed())
            .inputDir(inputDir)
            .jumpFired(jumpFired)
            .bounced(bounced)
            .build();
    }

    private void updateGroundContact(float delta) {
        timeSinceGrounded += delta;
        timeSinceContact += delta;
        timeSinceJumpPressed += delta;

        if (Gdx.input.isKeyJustPressed(CONTROL_MOVE_JUMP)) {
            timeSinceJumpPressed = 0f;
        }

        resolveContactEdge();

        groundTime = isGrounded() ? groundTime + delta : 0f;
    }

    private void resolveContactEdge() {
        Line2 contactEdge = getContactEdge();
        if (Objects.isNull(contactEdge)) {
            return;
        }

        // Touching the surface is enough to jump off it, however fast the hit threw us back off.
        Vector2 normal = contactEdge.getNormal();
        contactNormal.set(normal);
        timeSinceContact = 0f;

        if (Math.abs(getVx() * normal.x + getVy() * normal.y) > MAX_SLIDE_NORMAL_SPEED) {
            bounced = true;
            return; // departing fast enough to be a real bounce, not a slide
        }

        groundNormal.set(normal);
        timeSinceGrounded = 0f;
    }

    public boolean isGrounded() {
        return timeSinceGrounded <= GROUND_MEMORY_SECONDS;
    }

    /**
     * Whether there is a surface to push off right now - true on any contact, and for
     * {@link #GROUND_MEMORY_SECONDS} afterwards.
     *
     * <p>Deliberately weaker than {@link #isGrounded()}. Gating the jump on <i>sliding</i> makes a
     * bouncy player unable to jump out of their own bounce: at {@code bounce = 0.5f} a landing at
     * 6 units/s rebounds at 3, which {@link #MAX_SLIDE_NORMAL_SPEED} correctly calls airborne, so
     * the first hit off any real drop refuses the jump and only a later, slower bounce accepts it.
     * Every collision is a jump opportunity; the slide test only decides how the player looks and
     * steers, not whether the surface is there.
     */
    public boolean canJump() {
        return timeSinceContact <= GROUND_MEMORY_SECONDS;
    }

    public AnimationState getAnimationState() {
        return animationState;
    }

    public float getFacing() {
        return facing;
    }

    private void moveLeft(float delta) {
        if (isGrounded()) {
            moveAlongGround(delta, MOVE_SPEED);
        } else {
            addVelocity(-MOVE_SPEED * delta, 0);
        }
    }

    private void moveRight(float delta) {
        if (isGrounded()) {
            moveAlongGround(delta, -MOVE_SPEED);
        } else {
            addVelocity(MOVE_SPEED * delta, 0);
        }
    }

    /**
     * Accelerates along the ground tangent. The sign convention is inherited from the edge-relative
     * version this replaces: the tangent is the ground normal rotated 90 degrees, which points
     * "left" along the surface, so a positive {@code speed} moves left.
     */
    private void moveAlongGround(float delta, float speed) {
        Vector2 tangent = groundNormal.cpy().rotate90(1);
        tangent.nor().scl(speed).scl(delta);
        addVelocity(tangent.x, tangent.y);
    }

    private void jump() {
        // contactNormal, not groundNormal: the jump pushes off whatever was last actually touched,
        // which for a bouncy player is often a surface the slide test rejected.
        Vector2 jumpAcceleration = contactNormal.cpy().scl(JUMP_SPEED);
        float velocityInfluenceX = getVx() * RETAINED_JUMP_VELOCITY;
        float velocityInfluenceY = getVy() * RETAINED_JUMP_VELOCITY;

        if (Gdx.input.isKeyPressed(CONTROL_MOVE_RIGHT)) {
            jumpAcceleration.rotateDeg(-15f);
        }

        if (Gdx.input.isKeyPressed(CONTROL_MOVE_LEFT)) {
            jumpAcceleration.rotateDeg(15f);
        }

        addVelocity(jumpAcceleration.x + velocityInfluenceX, jumpAcceleration.y + velocityInfluenceY);

        jumpFired = true;

        // Consume every window. Without this a single press could fire on consecutive frames while
        // still buffered, and the remembered contact could be spent again mid-air as a second jump.
        // timeSinceGrounded goes too so that the frame after a jump animates as airborne rather than
        // spending the rest of the memory window still looking like it is running along the ground.
        timeSinceJumpPressed = Float.POSITIVE_INFINITY;
        timeSinceContact = Float.POSITIVE_INFINITY;
        timeSinceGrounded = Float.POSITIVE_INFINITY;
        groundTime = 0f;
    }

    @Override
    public void draw(Batch batch) {
        renderer.draw(batch, animationState, getX(), getY(), facing, Gdx.graphics.getDeltaTime(),
            1f, 1f, 0f);
    }

}
