package bob.platformer.engine.files;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;

import static bob.platformer.engine.files.Paths.LEVEL_PATH;

/**
 * Resolves the directory the level list is enumerated from.
 *
 * <p>{@code Gdx.files.internal(...)} falls back to the classpath in {@code exists()}, {@code read()}
 * and friends, but <b>not</b> in {@link FileHandle#list()} - listing only ever calls
 * {@code file().list()}, which the desktop and headless backends resolve against the process working
 * directory. That makes the level list depend on who launched the JVM: {@code :lwjgl3:run} sets the
 * working directory to {@code assets/} and sees {@code assets/levels}, but {@code :core:test} sets it
 * to {@code core/build/testRun}, where there is no levels directory at all and the list comes back
 * empty.
 *
 * <p>So listing resolves through the classpath first, which pins it to the built resources of whichever
 * module is running: {@code core/src/test/resources/levels} (the fixtures) under test, and
 * {@code assets/levels} for the desktop launcher, which puts {@code assets/} on its resource path.
 * The working-directory handle stays as the fallback for the packaged-JAR case, where the classpath
 * entry is inside the JAR and cannot be enumerated (it returns an empty list there today too).
 *
 * <p>This only concerns <b>listing</b>. Loading a named level still goes through {@link LevelLoader}
 * and saving through {@link LevelSaver}, both rooted at {@code Gdx.files.local} - reconciling the read
 * root with the write root so that levels saved this session show up in the list is P1-10's job
 * ({@code docs/backlog/part-1/10-level-list-refresh.md}), not this class's.
 */
public class LevelDirectory {

    /** {@code LEVEL_PATH} carries leading and trailing separators for path concatenation; listing wants the bare name. */
    private static final String LEVELS_DIRECTORY = LEVEL_PATH.getPath().replaceAll("^/+|/+$", "");

    public static FileHandle levelsDirectory() {
        FileHandle fromClasspath = classpathLevelsDirectory();
        return fromClasspath != null ? fromClasspath : Gdx.files.internal(LEVELS_DIRECTORY);
    }

    private static FileHandle classpathLevelsDirectory() {
        URL levelsUrl = LevelDirectory.class.getResource("/" + LEVELS_DIRECTORY);
        // A "jar" (or any non-"file") URL is a directory entry we cannot list - let the caller fall back.
        if (levelsUrl == null || !"file".equals(levelsUrl.getProtocol())) {
            return null;
        }

        try {
            return Gdx.files.absolute(new File(levelsUrl.toURI()).getAbsolutePath());
        } catch (URISyntaxException e) {
            return null;
        }
    }

}
