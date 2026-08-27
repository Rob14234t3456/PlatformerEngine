package bob.platformer.engine.ecs;

import com.badlogic.gdx.utils.IntArray;
import com.badlogic.gdx.utils.IntMap;

import java.util.HashMap;
import java.util.Map;

/**
 * A minimal entity/component registry: entities are plain {@code int} ids, and each component type
 * has its own sparse store keyed by entity id. This is the join point between the authoring/gameplay
 * objects ({@code Solid}, {@code Player}) and their rows in the flat physics tables
 * ({@code ParticleTable}, {@code EdgeTable}) - a {@code Solid} or {@code Player} holds an entity id,
 * and the components attached to that id ({@code ParticleRef}, {@code EdgeBlockRef}, {@code SolidRef})
 * are the handles into those tables.
 *
 * <p>There are deliberately no systems here, and components are plain data holders with no logic -
 * this is just enough structure to give row handles a stable, queryable home.
 *
 * <p>Entities are tracked in creation order (an {@link IntArray}, not just the {@link IntMap}
 * stores, whose iteration order is unspecified) so that {@link #entitiesWith(Class)} is
 * deterministic - callers such as {@code Solids.getSolids()} and level save/load depend on solids
 * iterating in the order they were created.
 */
public class World {

    private final IntArray liveEntities = new IntArray();
    private final Map<Class<?>, IntMap<Object>> stores = new HashMap<>();

    private int nextEntity = 0;

    public int createEntity() {
        int entity = nextEntity++;
        liveEntities.add(entity);
        return entity;
    }

    public void destroyEntity(int entity) {
        liveEntities.removeValue(entity);
        stores.values().forEach(store -> store.remove(entity));
    }

    public <T> void set(int entity, T component) {
        storeFor(component.getClass()).put(entity, component);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(int entity, Class<T> type) {
        IntMap<Object> store = stores.get(type);
        return store == null ? null : (T) store.get(entity);
    }

    public boolean has(int entity, Class<?> type) {
        IntMap<Object> store = stores.get(type);
        return store != null && store.containsKey(entity);
    }

    /** Every live entity carrying a component of {@code type}, in creation order. */
    public IntArray entitiesWith(Class<?> type) {
        IntArray result = new IntArray();
        IntMap<Object> store = stores.get(type);
        if (store == null) {
            return result;
        }
        for (int i = 0; i < liveEntities.size; i++) {
            int entity = liveEntities.get(i);
            if (store.containsKey(entity)) {
                result.add(entity);
            }
        }
        return result;
    }

    public IntArray entitiesWithInto(Class<?> type, IntArray out) {
        out.clear();
        IntMap<Object> store = stores.get(type);
        if (store == null) {
            return out;
        }
        for (IntMap.Keys keys = store.keys(); keys.hasNext; ) {
            out.add(keys.next());
        }
        return out;
    }

    public void clear() {
        liveEntities.clear();
        stores.clear();
        nextEntity = 0;
    }

    private IntMap<Object> storeFor(Class<?> type) {
        return stores.computeIfAbsent(type, key -> new IntMap<>());
    }

}
