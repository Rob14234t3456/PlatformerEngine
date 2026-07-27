package bob.platformer.engine.files;

import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LevelLoaderTest extends AcceptanceTest {

    @Test
    void loadsAllSolidsAndVerticesFromAFixtureLevelDirectory() {
        FileHandle levelDir = Gdx.files.internal("levels/fixture-level");

        LevelLoader.loadLevel(levelDir);

        List<Solid> solids = Solids.getInstance().getSolids();
        assertThat(solids).hasSize(2);

        List<Vector2> rectangleVertices = solids.get(0).getBaseShape().getVertices();
        assertThat(rectangleVertices).containsExactly(
            new Vector2(0.5f, 0.5f), new Vector2(0.5f, 1.5f), new Vector2(3.5f, 1.5f), new Vector2(3.5f, 0.5f));

        List<Vector2> triangleVertices = solids.get(1).getBaseShape().getVertices();
        assertThat(triangleVertices).containsExactly(
            new Vector2(1.0f, 2.0f), new Vector2(2.0f, 4.0f), new Vector2(3.0f, 2.0f));
    }

    @Test
    void loadLevelByNameRoundTripsWhatWasJustSaved() {
        Solid solid = Solids.createSolid();
        solid.getBaseShape().addVertex(new Vector2(0f, 0f));
        solid.getBaseShape().addVertex(new Vector2(1f, 0f));
        solid.getBaseShape().addVertex(new Vector2(1f, 1f));

        LevelSaver.saveSolidsToFile("bug2-level", Solids.getInstance().getSolids());

        // pins code-review-report.md bug #2 (loadLevel(String) building an already-doubled "solids.csv" path); expected to fail until fixed
        LevelLoader.loadLevel("bug2-level");

        List<Solid> loaded = Solids.getInstance().getSolids();
        assertThat(loaded).hasSize(1);
        assertThat(loaded.get(0).getBaseShape().getVertices())
            .containsExactly(new Vector2(0f, 0f), new Vector2(1f, 0f), new Vector2(1f, 1f));
    }

    @Test
    void aZeroVertexSolidInTheMiddleOfTheListDoesNotBreakTheRoundTrip() {
        Solid solidA = Solids.createSolid();
        solidA.getBaseShape().addVertex(new Vector2(0f, 0f));
        solidA.getBaseShape().addVertex(new Vector2(1f, 0f));
        solidA.getBaseShape().addVertex(new Vector2(1f, 1f));

        Solids.createSolid();

        Solid solidC = Solids.createSolid();
        solidC.getBaseShape().addVertex(new Vector2(2f, 2f));
        solidC.getBaseShape().addVertex(new Vector2(3f, 2f));
        solidC.getBaseShape().addVertex(new Vector2(3f, 3f));
        solidC.getBaseShape().addVertex(new Vector2(2f, 3f));

        LevelSaver.saveSolidsToFile("bug1-level", Solids.getInstance().getSolids());

        FileHandle levelDir = Gdx.files.local(Paths.LEVEL_PATH.getPath() + "bug1-level");
        // pins code-review-report.md bug #1 (blank line from a zero-vertex solid crashing Float.parseFloat); expected to fail until fixed
        LevelLoader.loadLevel(levelDir);

        List<Solid> loaded = Solids.getInstance().getSolids();
        assertThat(loaded).hasSize(2);
        assertThat(loaded.get(0).getBaseShape().getVertices())
            .containsExactly(new Vector2(0f, 0f), new Vector2(1f, 0f), new Vector2(1f, 1f));
        assertThat(loaded.get(1).getBaseShape().getVertices())
            .containsExactly(new Vector2(2f, 2f), new Vector2(3f, 2f), new Vector2(3f, 3f), new Vector2(2f, 3f));
    }

}
