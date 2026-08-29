package testsupport;

import bob.platformer.engine.files.LevelLoader;
import bob.platformer.engine.menu.Menus;
import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.objects.solids.Solids;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.backends.headless.HeadlessApplication;
import com.badlogic.gdx.backends.headless.HeadlessApplicationConfiguration;
import com.badlogic.gdx.backends.headless.HeadlessFiles;
import com.badlogic.gdx.files.FileHandle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;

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
 *
 * <p>Also redirects {@code Gdx.files.local(...)} - the root {@link bob.platformer.engine.files.LevelSaver}
 * writes through - into a per-test {@link TempDir}. {@code HeadlessFiles} roots {@code local} at the
 * process working directory, captured in a {@code static final} at class-load time, so a test that
 * saves a level writes wherever the JVM happened to be started: harmless under {@code :core:test}
 * (which points {@code workingDir} at {@code build/testRun}), but it lands in the developer's
 * {@code assets/levels/} the moment anything runs these tests from the repository root or from an IDE
 * default. A temp root makes that structural rather than a property of the launcher, and gives every
 * test a clean slate instead of leaking saved levels into the next one.
 */
public abstract class AcceptanceTest {

    private static boolean headlessStarted = false;

    @TempDir
    File localRoot;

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
        Solids.setWireframeEnabled(false);
        LevelLoader.resetProperties();
        PhysicsWorld.getInstance().clear();
        Menus.clearMenus();
        Player.setInstanceForTesting(null);
        Gdx.input = mock(Input.class);
        Gdx.files = new TempDirLocalFiles(localRoot);
    }

    /**
     * {@link HeadlessFiles} with {@code Local} handles re-rooted at a temp directory. Everything else
     * delegates ({@code HeadlessFiles} is {@code final}, so this wraps rather than extends), which
     * keeps {@code internal} resolving the classpath fixtures under {@code src/test/resources}.
     */
    private static class TempDirLocalFiles implements Files {

        private final Files delegate = new HeadlessFiles();
        private final File localRoot;

        TempDirLocalFiles(File localRoot) {
            this.localRoot = localRoot;
        }

        @Override
        public FileHandle local(String path) {
            // File(File, String) resolves a leading separator against the parent on both Windows and
            // Unix, which matters because LEVEL_PATH is "/levels/".
            return new FileHandle(new File(localRoot, path));
        }

        @Override
        public FileHandle getFileHandle(String path, FileType type) {
            return type == FileType.Local ? local(path) : delegate.getFileHandle(path, type);
        }

        @Override
        public String getLocalStoragePath() {
            return localRoot.getAbsolutePath();
        }

        @Override
        public boolean isLocalStorageAvailable() {
            return true;
        }

        @Override
        public FileHandle classpath(String path) {
            return delegate.classpath(path);
        }

        @Override
        public FileHandle internal(String path) {
            return delegate.internal(path);
        }

        @Override
        public FileHandle external(String path) {
            return delegate.external(path);
        }

        @Override
        public FileHandle absolute(String path) {
            return delegate.absolute(path);
        }

        @Override
        public String getExternalStoragePath() {
            return delegate.getExternalStoragePath();
        }

        @Override
        public boolean isExternalStorageAvailable() {
            return delegate.isExternalStorageAvailable();
        }
    }

}
