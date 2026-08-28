package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;

public class PlayerCamera {

    private static final float FOLLOW_STIFFNESS = 6f;

    public static final float VERTICAL_BIAS = .75f;

    private final Viewport viewport;
    private final Deadzone deadzone = new Deadzone();
    private final Vector2 position = new Vector2();
    private final Vector2 focus = new Vector2();
    private final Vector2 target = new Vector2();

    public PlayerCamera(Viewport viewport) {
        this.viewport = viewport;
    }

    public void update(float delta) {
        if (!Player.hasInstance()) {
            return;
        }

        Camera camera = viewport.getCamera();
        position.set(camera.position.x, camera.position.y);

        computeFocus(focus);
        deadzone.solve(position, focus.x, focus.y, target);
        clampToBounds(target);

        Vector2 next = Damping.towards(position, target, FOLLOW_STIFFNESS, delta);
        camera.position.set(next.x, next.y, 0f);
        camera.update();
    }

    private void computeFocus(Vector2 out) {
        Player player = Player.getInstance();
        out.set(player.getX(), player.getY() + VERTICAL_BIAS);
    }

    private void clampToBounds(Vector2 target) {
    }
}
