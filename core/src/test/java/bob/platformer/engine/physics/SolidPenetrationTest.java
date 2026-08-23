package bob.platformer.engine.physics;

import bob.platformer.engine.files.LevelLoader;
import bob.platformer.engine.objects.particles.Particle;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.solids.Solids;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SolidPenetrationTest extends AcceptanceTest {

    private static final float DELTA = 0.1f;
    private static final int FRAMES = 120;
    private static final float PENETRATION_TOLERANCE = 1e-4f;

    private void loadLevel(String name) {
        LevelLoader.loadLevel(Gdx.files.internal("physics-repros/" + name));
        PhysicsWorld.getInstance().syncSolids(Solids.getInstance().getSolids());
    }

    private static int rayCrossings(Solid solid, float x, float y) {
        List<Vector2> vertices = solid.getShape().getVertices();
        int crossings = 0;
        for (int i = 0; i < vertices.size(); i++) {
            Vector2 a = vertices.get(i);
            Vector2 b = vertices.get((i + 1) % vertices.size());
            if ((a.y > y) != (b.y > y)) {
                float crossingX = a.x + ((y - a.y) / (b.y - a.y)) * (b.x - a.x);
                if (crossingX > x) {
                    crossings++;
                }
            }
        }
        return crossings;
    }

    private static float distanceToBoundary(Solid solid, float x, float y) {
        List<Vector2> vertices = solid.getShape().getVertices();
        float nearest = Float.POSITIVE_INFINITY;
        for (int i = 0; i < vertices.size(); i++) {
            Vector2 a = vertices.get(i);
            Vector2 b = vertices.get((i + 1) % vertices.size());
            float dx = b.x - a.x;
            float dy = b.y - a.y;
            float lengthSquared = (dx * dx) + (dy * dy);
            float t = lengthSquared == 0f ? 0f
                : MathUtils.clamp((((x - a.x) * dx) + ((y - a.y) * dy)) / lengthSquared, 0f, 1f);
            float distance = Vector2.dst(x, y, a.x + (t * dx), a.y + (t * dy));
            nearest = Math.min(nearest, distance);
        }
        return nearest;
    }

    private static boolean isInside(Solid solid, float x, float y) {
        return (rayCrossings(solid, x, y) & 1) == 1
            && distanceToBoundary(solid, x, y) > PENETRATION_TOLERANCE;
    }

    private void assertStaysOutsideEverySolidFor(Particle particle, int frames) {
        List<Solid> solids = Solids.getInstance().getSolids();
        for (Solid solid : solids) {
            assertThat(isInside(solid, particle.getX(), particle.getY()))
                .as("the particle must start outside every solid, or a parity flip proves nothing")
                .isFalse();
        }

        for (int frame = 1; frame <= frames; frame++) {
            PhysicsWorld.getInstance().step(DELTA);
            float x = particle.getX();
            float y = particle.getY();
            for (int i = 0; i < solids.size(); i++) {
                Solid solid = solids.get(i);
                assertThat(isInside(solid, x, y))
                    .as("frame %d: particle at (%s, %s) crossed the boundary of solid %d "
                            + "- ray crossings %d (odd means inside), %s deep",
                        frame, x, y, i, rayCrossings(solid, x, y),
                        distanceToBoundary(solid, x, y))
                    .isFalse();
            }
        }
    }

    @Test
    void droppingIntoAConcaveNotchNeverCrossesIntoTheSolid() {
        loadLevel("v-notch");

        Particle particle = new Particle();
        particle.setPosition(2.24f, 4f);
        particle.setVelocity(0f, 0f);

        assertStaysOutsideEverySolidFor(particle, FRAMES);
    }

    @Test
    void slidingUpAndBackDownTheNotchsRightFaceNeverCrossesIntoTheSolid() {
        loadLevel("v-notch");

        Particle particle = new Particle();
        particle.setPosition(3.1f, 1.2f);
        particle.setVelocity(2.4f, 2f);

        assertStaysOutsideEverySolidFor(particle, FRAMES);
    }

    @Test
    void slidingDownTheWavySlopeNeverCrossesIntoTheSolid() {
        loadLevel("curvature");

        Particle particle = new Particle();
        particle.setPosition(7.58f, 5.5f);
        particle.setVelocity(-6f, 0f);

        assertStaysOutsideEverySolidFor(particle, FRAMES);
    }

}
