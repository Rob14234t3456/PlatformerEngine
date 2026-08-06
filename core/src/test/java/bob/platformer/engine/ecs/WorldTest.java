package bob.platformer.engine.ecs;

import com.badlogic.gdx.utils.IntArray;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// note: World.entitiesWith returns a gdx IntArray, which is not Iterable; tests below convert to
// int[] via toArray() so AssertJ's array assertions (containsExactly/isEmpty) can be used directly.

class WorldTest {

    private static class ComponentA {
        final String value;

        ComponentA(String value) {
            this.value = value;
        }
    }

    private static class ComponentB {
    }

    @Test
    void createEntityReturnsIncreasingIds() {
        World world = new World();

        int first = world.createEntity();
        int second = world.createEntity();

        assertThat(second).isGreaterThan(first);
    }

    @Test
    void setAndGetRoundTripAComponentByEntityAndType() {
        World world = new World();
        int entity = world.createEntity();

        world.set(entity, new ComponentA("hello"));

        assertThat(world.get(entity, ComponentA.class).value).isEqualTo("hello");
        assertThat(world.has(entity, ComponentA.class)).isTrue();
        assertThat(world.has(entity, ComponentB.class)).isFalse();
    }

    @Test
    void getReturnsNullForAnEntityWithoutThatComponent() {
        World world = new World();
        int entity = world.createEntity();

        assertThat(world.get(entity, ComponentA.class)).isNull();
    }

    @Test
    void destroyEntityRemovesItFromEveryComponentStore() {
        World world = new World();
        int entity = world.createEntity();
        world.set(entity, new ComponentA("x"));
        world.set(entity, new ComponentB());

        world.destroyEntity(entity);

        assertThat(world.has(entity, ComponentA.class)).isFalse();
        assertThat(world.has(entity, ComponentB.class)).isFalse();
        assertThat(world.entitiesWith(ComponentA.class).toArray()).isEmpty();
    }

    @Test
    void entitiesWithPreservesCreationOrderAndFiltersByComponent() {
        World world = new World();
        int e1 = world.createEntity();
        int e2 = world.createEntity();
        int e3 = world.createEntity();

        world.set(e1, new ComponentA("a1"));
        world.set(e3, new ComponentA("a3"));
        world.set(e2, new ComponentB());

        assertThat(world.entitiesWith(ComponentA.class).toArray()).containsExactly(e1, e3);
        assertThat(world.entitiesWith(ComponentB.class).toArray()).containsExactly(e2);
    }

    @Test
    void entitiesWithPreservesOrderAfterAnEarlierEntityIsDestroyed() {
        World world = new World();
        int e1 = world.createEntity();
        int e2 = world.createEntity();
        int e3 = world.createEntity();
        world.set(e1, new ComponentA("a1"));
        world.set(e2, new ComponentA("a2"));
        world.set(e3, new ComponentA("a3"));

        world.destroyEntity(e1);

        assertThat(world.entitiesWith(ComponentA.class).toArray()).containsExactly(e2, e3);
    }

    @Test
    void entitiesWithReturnsEmptyForAnUnusedComponentType() {
        World world = new World();

        assertThat(world.entitiesWith(ComponentA.class)).isInstanceOf(IntArray.class);
        assertThat(world.entitiesWith(ComponentA.class).toArray()).isEmpty();
    }

    @Test
    void clearResetsEntitiesAndComponentStoresAndIdAllocation() {
        World world = new World();
        int entity = world.createEntity();
        world.set(entity, new ComponentA("x"));

        world.clear();

        assertThat(world.entitiesWith(ComponentA.class).toArray()).isEmpty();
        int newEntity = world.createEntity();
        assertThat(newEntity).isEqualTo(0);
        assertThat(world.has(newEntity, ComponentA.class)).isFalse();
    }

}
