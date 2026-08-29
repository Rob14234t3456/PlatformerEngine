package bob.platformer.engine.camera;

import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.utils.IntArray;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;
import testsupport.FakeAnimationSource;

import static org.assertj.core.api.Assertions.assertThat;

class CameraTargetTest extends AcceptanceTest {

    private PhysicsWorld physicsWorld;

    @BeforeEach
    void setUp() {
        physicsWorld = PhysicsWorld.getInstance();
    }

    private Player loadPlayer() {
        Player player = Player.createForTesting(new FakeAnimationSource());
        Player.setInstanceForTesting(player);
        return player;
    }

    @Test
    void playerHasExactlyOneCameraTargetAfterLoad() {
        Player player = loadPlayer();

        IntArray targets = physicsWorld.world().entitiesWithInto(CameraTarget.class, new IntArray());

        assertThat(targets.size).isEqualTo(1);
        assertThat(targets.get(0)).isEqualTo(player.getEntity());
    }

    @Test
    void cameraTargetHasExpectedDefaults() {
        Player player = loadPlayer();

        CameraTarget target = physicsWorld.world().get(player.getEntity(), CameraTarget.class);

        assertThat(target).isNotNull();
        assertThat(target.weight).isEqualTo(1f);
        assertThat(target.offsetX).isEqualTo(0f);
        assertThat(target.offsetY).isEqualTo(0f);
        assertThat(target.active).isTrue();
    }

    @Test
    void noDuplicateTargetsAfterLevelReload() {
        loadPlayer();

        physicsWorld.clear();
        Player.setInstanceForTesting(null);

        Player reloaded = loadPlayer();

        IntArray targets = physicsWorld.world().entitiesWithInto(CameraTarget.class, new IntArray());

        assertThat(targets.size).isEqualTo(1);
        assertThat(targets.get(0)).isEqualTo(reloaded.getEntity());
    }

    @Test
    void nonAllocatingQueryFindsThePlayerTarget() {
        Player player = loadPlayer();

        IntArray out = new IntArray();
        physicsWorld.world().entitiesWithInto(CameraTarget.class, out);

        assertThat(out.contains(player.getEntity())).isTrue();
    }
}
