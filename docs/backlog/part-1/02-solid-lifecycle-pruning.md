# P1-02 — Prune `lastSyncedPosition` when a solid goes away

**Stage:** 0 · **Fixes:** LE2 · **Blocks:** [03](03-destroy-solid.md)

## Context

[`PhysicsWorld.lastSyncedPosition`](../../../core/src/main/java/bob/platformer/engine/physics/PhysicsWorld.java)
is a `Map<Integer, Vector2>` remembering where each solid was at its last sync. It is what
`positionChanged(solid)` consults to decide whether `rewriteBlock` needs to run.

[`Solids.clearSolids()`](../../../core/src/main/java/bob/platformer/engine/objects/solids/Solids.java)
destroys every solid entity but leaves every entry in that map, so it grows by one entry per solid
ever created, for the process lifetime — every level load leaks the previous level's entries. On its
own that is a small leak.

The sharper edge is aliasing. [`World.clear()`](../../../core/src/main/java/bob/platformer/engine/ecs/World.java)
resets `nextEntity` to `0`, so entity ids **are** reused. A reused id inheriting a stale remembered
position makes `positionChanged` wrongly return `false`, and that solid's edge rows never get
written — a solid that is in the list, has a shape, and silently has no collision.

Today `PhysicsWorld.clear()` clears the world and the map together so the aliasing cannot happen, and
`clearSolids()` clears neither, so it is latent. Any **per-solid** destroy path has to get this right
deliberately, which is why it lands before [03](03-destroy-solid.md).

## Scope

### In scope

- A per-entity prune on `PhysicsWorld`.
- `Solids.clearSolids()` prunes what it destroys.
- A test that pins the aliasing failure mode, not just the leak.

### Out of scope

- `Solids.destroySolid` itself — [03](03-destroy-solid.md).
- Changing `World.clear()`'s id-reset behaviour. Monotonic ids would also dodge the aliasing, but
  `World`'s determinism contract (`entitiesWith` in creation order) and the tests that rely on small
  predictable ids make that a larger, separate decision.
- Replacing the `HashMap<Integer, Vector2>` with a primitive-keyed store. Boxing here is real but
  irrelevant at editor-time volumes; flag it, do not fix it.

## Definition of done

- `PhysicsWorld.forgetSolid(int entity)` exists and removes that entity's `lastSyncedPosition` entry.
- `Solids.clearSolids()` calls it for every entity it destroys, before `markTopologyDirty()`.
- New `PhysicsWorldTest` case: create solid A, sync, `clearSolids()`, create a new solid B that
  receives A's recycled entity id at a *different* position, sync — and assert B's edge rows are
  written correctly (currently they would be skipped if the map still held A's position and the
  topology path did not save it). Force the non-topology path in the assertion so the test is
  actually exercising `positionChanged`.
- New `PhysicsWorldTest` case: `lastSyncedPosition` has no entry for a destroyed entity. Expose this
  through a package-private or test-visible accessor rather than reflection.

## Implementation details

```java
/** Drops a destroyed solid's remembered sync position, so a recycled entity id cannot inherit it. */
public void forgetSolid(int entity) {
    lastSyncedPosition.remove(entity);
}
```

In `Solids`:

```java
public static void clearSolids() {
    PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
    IntArray entities = physicsWorld.world().entitiesWith(SolidRef.class);
    for (int i = 0; i < entities.size; i++) {
        physicsWorld.forgetSolid(entities.get(i));
        physicsWorld.world().destroyEntity(entities.get(i));
    }
    physicsWorld.markTopologyDirty();
}
```

Note `entitiesWith` already returns a fresh `IntArray` copy, so mutating the world while iterating it
is safe — but keep the `forgetSolid` call *before* `destroyEntity` so the loop reads a live id.

`PhysicsWorld.clear()` keeps clearing the whole map; it is not made redundant by this, it is the
bulk path.

### Why not just clear the map on every topology change

`rebuildAllEdges` calls `rememberPosition(solid)` for every solid it writes, so the map is fully
repopulated on each full rebuild anyway — clearing it there would work. It is rejected because it
hides the lifecycle bug rather than fixing it: the map would still be wrong for any code path that
destroys a solid without triggering a rebuild, and the whole point of Part 1 is that destroying
solids becomes a normal operation.
