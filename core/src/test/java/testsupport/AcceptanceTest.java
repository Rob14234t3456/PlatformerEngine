package testsupport;

import bob.platformer.engine.menu.Menus;
import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.objects.solids.Solids;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.backends.headless.HeadlessApplication;
import com.badlogic.gdx.backends.headless.HeadlessApplicationConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;

import static org.mockito.Mockito.mock;

/**
 * Base class for tests that need a live (headless) libGDX application context, e.g. because
 * they touch {@code Gdx.files} or {@code Gdx.graphics}. Also resets the engine's global static
 * registries ({@link Solids}, {@link Menus}, {@link PhysicsWorld}, {@link Player}) before every
 * test so tests don't leak state into each other.
 *
 * <p>Resetting {@code Player}'s singleton matters more than it used to: {@code Player}'s row is now
 * a plain {@code int} into {@code PhysicsWorld}'s particle table, so a {@code Player} singleton left
 * over from an earlier test class would hold a row index that's out of bounds the moment
 * {@code PhysicsWorld.clear()} empties that table for the next test - hence clearing the singleton
 * here too, rather than leaving it to whichever test happens to call {@code Player.getInstance()}
 * first.
 */
public abstract class AcceptanceTest {

    private static boolean headlessStarted = false;

    @BeforeAll
    static void startHeadlessGdxOnce() {
        if (!headlessStarted) {
            new HeadlessApplication(new ApplicationAdapter() {
            }, new HeadlessApplicationConfiguration());
            headlessStarted = true;
        }
    }

    @BeforeEach
    void resetSharedState() {
        Solids.clearSolids();
        PhysicsWorld.getInstance().clear();
        Menus.clearMenus();
        Player.setInstanceForTesting(null);
        Gdx.input = mock(Input.class);
    }

}
