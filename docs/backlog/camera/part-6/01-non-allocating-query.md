# C6-01 — A non-allocating component query on `World`

**Stage:** 1 · **Blocks:** [02](02-camera-target-component.md),
[part-5/04](../part-5/04-camera-zone-entities.md) · **Depends on:** nothing

## Context

`World.entitiesWith(Class<?>)` builds and returns a fresh collection every time it is called. That is
fine at load time and unacceptable once per frame — the camera would allocate a collection every frame
for the rest of the game's life, handing the GC a steady stream of short-lived garbage in the middle of
the render loop.

Both remaining consumers of the ECS in this backlog are per-frame:
[part-5/04](../part-5/04-camera-zone-entities.md) asks which zone contains the player, and
[03](03-camera-reads-targets.md) sums a centroid over camera targets. Neither may ship until the query
is allocation-free, which is why this item has no dependencies and is one of the parallel starters.

This is an engine change, not a camera change. It happens to be driven by the camera, but nothing in it
is camera-specific.

## Scope

### In scope

- A way to iterate the entities holding a given component without allocating on the call.
- Keeping the existing `entitiesWith` behaviour available for load-time callers.
- Correct behaviour when entities are added or removed between calls.

### Out of scope

- Systems, or any scheduling of behaviour. The engine's ECS is deliberately data-only and this item does
  not change that.
- Multi-component queries. Every consumer here queries a single component type; adding a join now would
  be building for a caller that does not exist.
- Archetypes, bitsets, or any restructuring of `stores`. This is a small, surgical change.

## Definition of done

- A per-frame caller can iterate all entities carrying a component type and allocate nothing on the hot
  path. Verify with an allocation-sensitive test, or failing that a test that calls the query many
  thousands of times and asserts the returned container is the same instance each time.
- The result reflects entities added or removed since the previous call. A cache that goes stale on
  insertion is the failure mode this item exists to avoid, so it must be pinned by a test that adds an
  entity between two queries.
- Callers cannot corrupt engine state by holding the returned container past the next call. Either
  document the borrowed-buffer contract or return a read-only view — the implementer's call, but it must
  be an explicit decision, not an accident.
- Removing the last entity with a component type yields an empty result rather than a null.
- `WorldQueryTest` pins: iteration matching `entitiesWith`; add-between-calls; remove-between-calls;
  empty result; repeated calls returning a stable instance; a component type never registered.
- `docs/architecture.md`'s ECS section describes the query and when to use which form.

## Implementation details

The store is already `Map<Class<?>, IntMap<Object>>`, so the entity ids for a component type are
recoverable without a scan — the cost being paid today is packaging them into a new collection.

The straightforward shape is a reusable `IntArray` per component type, refilled on demand:

```java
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
```

Passing the buffer in keeps `World` free of per-type caches and makes the lifetime obvious at the call
site: the caller owns the array, so it holds one as a field and reuses it. `IntMap.Keys` iterates
without boxing.

Whether `entitiesWith(Class)` is then reimplemented in terms of this, or left alone, does not matter
much — but if it is reimplemented, it must keep allocating its own array, since its callers keep the
result.

Iteration order of an `IntMap` is unspecified. [part-5/04](../part-5/04-camera-zone-entities.md) requires
zone precedence to follow level file order, so it cannot rely on this query's order — it will need to
sort or maintain its own ordered list. Say so in the query's contract so the next caller does not assume
otherwise.

### Rejected alternative

Caching a live list per component type inside `World`, invalidated on add and remove. It removes the
refill loop entirely, but it makes every mutation path responsible for invalidation, and a missed
invalidation produces an entity that is silently invisible to a query — the hardest class of ECS bug to
find. The refill loop is cheap enough that buying that risk is not worth it.
