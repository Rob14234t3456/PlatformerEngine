package bob.platformer.engine.ecs;

import com.badlogic.gdx.utils.IntArray;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WorldQueryTest {

    private static class ComponentA {
    }

    private static class ComponentB {
    }

    @Test
    void entitiesWithIntoHoldsTheSameEntitiesAsEntitiesWith() {
        World world = new World();
        int e1 = world.createEntity();
        int e2 = world.createEntity();
        int e3 = world.createEntity();
        world.set(e1, new ComponentA());
        world.set(e3, new ComponentA());
        world.set(e2, new ComponentB());

        IntArray out = new IntArray();
        world.entitiesWithInto(ComponentA.class, out);

        assertThat(out.toArray())
                .containsExactlyInAnyOrder(world.entitiesWith(ComponentA.class).toArray());
    }

    @Test
    void entitiesWithIntoReflectsAnEntityAddedBetweenCalls() {
        World world = new World();
        int e1 = world.createEntity();
        world.set(e1, new ComponentA());

        IntArray out = new IntArray();
        world.entitiesWithInto(ComponentA.class, out);
        assertThat(out.toArray()).containsExactly(e1);

        int e2 = world.createEntity();
        world.set(e2, new ComponentA());
        world.entitiesWithInto(ComponentA.class, out);

        assertThat(out.toArray()).containsExactlyInAnyOrder(e1, e2);
    }

    @Test
    void entitiesWithIntoReflectsAnEntityRemovedBetweenCalls() {
        World world = new World();
        int e1 = world.createEntity();
        int e2 = world.createEntity();
        world.set(e1, new ComponentA());
        world.set(e2, new ComponentA());

        IntArray out = new IntArray();
        world.entitiesWithInto(ComponentA.class, out);
        assertThat(out.toArray()).containsExactlyInAnyOrder(e1, e2);

        world.destroyEntity(e1);
        world.entitiesWithInto(ComponentA.class, out);

        assertThat(out.toArray()).containsExactly(e2);
    }

    @Test
    void entitiesWithIntoYieldsEmptyWhenTheLastEntityWithAComponentIsRemoved() {
        World world = new World();
        int e1 = world.createEntity();
        world.set(e1, new ComponentA());

        world.destroyEntity(e1);

        IntArray out = new IntArray();
        IntArray result = world.entitiesWithInto(ComponentA.class, out);

        assertThat(result).isNotNull();
        assertThat(result.toArray()).isEmpty();
    }

    @Test
    void entitiesWithIntoYieldsEmptyForAComponentTypeNeverRegistered() {
        World world = new World();
        int e1 = world.createEntity();
        world.set(e1, new ComponentA());

        IntArray out = new IntArray();
        IntArray result = world.entitiesWithInto(ComponentB.class, out);

        assertThat(result).isNotNull();
        assertThat(result.toArray()).isEmpty();
    }

    @Test
    void entitiesWithIntoReturnsTheCallerOwnedBufferOnEveryCall() {
        World world = new World();
        int e1 = world.createEntity();
        world.set(e1, new ComponentA());

        IntArray out = new IntArray();
        for (int i = 0; i < 10_000; i++) {
            assertThat(world.entitiesWithInto(ComponentA.class, out)).isSameAs(out);
        }
    }
}
