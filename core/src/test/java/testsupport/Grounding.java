package testsupport;

import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.math.Vector2;
import util.geometry.Line2;

import java.util.List;

import static bob.platformer.engine.objects.solids.Solids.createSolid;
import static java.util.stream.IntStream.range;
import static org.assertj.core.api.Assertions.assertThat;

public final class Grounding {

    private Grounding() {
    }

    public static void ground(Player player) {
        Vector2 edgeStart = new Vector2(0f, 0f);
        Vector2 edgeEnd = new Vector2(1f, 0f);

        Solid solid = createSolid();
        solid.addVertex(edgeStart);
        solid.addVertex(edgeEnd);

        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(List.of(solid));

        List<Line2> edges = solid.getShape().getEdges();
        int indexInBlock = range(0, edges.size())
            .filter(i -> edges.get(i).vector1.epsilonEquals(edgeStart) && edges.get(i).vector2.epsilonEquals(edgeEnd))
            .findFirst()
            .orElseThrow(() -> new AssertionError("no edge from " + edgeStart + " to " + edgeEnd));
        physicsWorld.particles().setContact(player.getRow(), solid.getEntity(), indexInBlock);

        player.controls();
        assertThat(player.isGrounded()).isTrue();
    }
}
