package testsupport;

import bob.platformer.engine.menu.Menus;
import bob.platformer.engine.objects.particles.Particle;
import bob.platformer.engine.objects.solids.Solids;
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
 * registries ({@link Solids}, {@link Menus}, {@link Particle#onSolid}) before every test so tests
 * don't leak state into each other.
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
        Menus.clearMenus();
        Particle.onSolid = null;
        Gdx.input = mock(Input.class);
    }

}
