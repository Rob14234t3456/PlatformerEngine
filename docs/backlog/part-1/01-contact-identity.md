# P1-01 — Stable contact identity across an `EdgeTable` rebuild

**Stage:** 0 · **Fixes:** LE1 · **Blocks:** [03](03-destroy-solid.md), [05](05-delete-tool.md),
[part-2/08](../part-2/08-curve-table-and-bake.md)

## Context

[`ParticleTable`](../../../core/src/main/java/bob/platformer/engine/physics/ParticleTable.java) stores a
particle's contact as `contactEdgeRow` — an **absolute row index** into the shared
[`EdgeTable`](../../../core/src/main/java/bob/platformer/engine/physics/EdgeTable.java).
[`PhysicsWorld.rebuildAllEdges`](../../../core/src/main/java/bob/platformer/engine/physics/PhysicsWorld.java)
calls `edges.clear()` and re-appends every solid's edges from scratch, and never touches any
particle's contact row. Every topology change — placing a vertex, creating a solid, loading a level —
runs exactly that rebuild.

It does not fire today, and the reason is ordering luck in `Main.logic()`:

```java
Solids.logic();                                              // reads contact, via Player.getContactSolid()
physicsWorld.syncSolids(Solids.getInstance().getSolids());   // may rebuild, invalidating indices
physicsWorld.step(Gdx.graphics.getDeltaTime());              // writes contact, valid against the new table
```

The only reader runs *before* the rebuild and the only writer *after* it, so a stale index is always
overwritten before it is read against the new table. That is an unstated invariant with no test
pinning it. `EdgeTable.ownerEntity(row)` delegates to `IntArray.get`, which has no bounds guard, so
one reordering away it throws.

**Delete is precisely the operation that makes the table shrink**, which is the case where a stale
index goes out of range rather than merely pointing at the wrong solid. That is why this lands first.

## Scope

### In scope

- Replace the absolute-row contact with an identity stable across a rebuild:
  `(ownerEntity, indexWithinBlock)`.
- A small `Contact` value type so callers stop branching on `-1` sentinels spread across parallel int
  arrays.
- Update the one writer (`PhysicsSystem.step`) and the two readers
  (`Particle.getContactSolid()`, `Particle.getContactEdge()`).
- A regression test that pins the invariant rather than leaving it to call ordering.

### Out of scope

- Curve contact (`segmentIndex`, `t`) — the shape chosen here must *accommodate* it, but
  [part-2/08](../part-2/08-curve-table-and-bake.md) adds it.
- Any change to `Player.jump()`'s behaviour. It keeps reading a `Line2` normal; only the plumbing
  underneath changes.
- Reordering `Main.logic()`. The point of this item is that the ordering stops being load-bearing,
  not that it changes.
- Broad phase, `EdgeTable` compaction, contact `t` for edges.

## Definition of done

- `ParticleTable` no longer exposes an absolute `EdgeTable` row as contact state.
- New test in `PhysicsWorldTest` (or a new `ContactIdentityTest`): a particle lands on solid B, an
  unrelated solid A is then given an extra vertex forcing a full rebuild that shifts B's block, and
  `getContactSolid()` still returns **B** and `getContactEdge()` still returns the same edge —
  *without* a `step()` in between.
- New test: a particle is in contact, a solid earlier in the list is destroyed so the table shrinks
  below the old row index, and `getContactSolid()` returns a correct value rather than throwing
  `IndexOutOfBoundsException`.
- Existing tests still pass unchanged, in particular
  `ParticleTest.step_resolvesAgainstNearestIntersection_notFirstIteratedOne` and
  `ParticleTest.eachParticleHasIndependentContactState`.
- `docs/data-model.md`'s description of the contact column is updated.

## Implementation details

### Storage

Replace `IntArray contactEdgeRow` in `ParticleTable` with two parallel `IntArray`s, both `-1` when
airborne:

```java
private final IntArray contactOwnerEntity = new IntArray();
private final IntArray contactIndexInBlock = new IntArray();
```

Keep them in lockstep with `addParticle()`/`clear()` exactly as `contactEdgeRow` was. Accessors:

```java
public int contactOwnerEntity(int row);
public int contactIndexInBlock(int row);
public void setContact(int row, int ownerEntity, int indexInBlock);
public void clearContact(int row);
public boolean hasContact(int row);   // contactOwnerEntity(row) >= 0
```

`indexInBlock` is stable because `rebuildAllEdges` appends a solid's edges in `getShape().getEdges()`
order, which is `Polygon2`'s vertex order — the same order every rebuild.

### Writing (`PhysicsSystem.step`)

The sweep still finds a winning absolute row (`bestEdge`); convert once, on the hit path only:

```java
int ownerEntity = edges.ownerEntity(bestEdge);
EdgeBlockRef block = physicsWorld.world().get(ownerEntity, EdgeBlockRef.class);
particles.setContact(row, ownerEntity, bestEdge - block.start);
```

One map lookup per particle-step on the hit path — not per edge. Do **not** hoist this into the edge
loop.

### Resolution

Put the resolve in `PhysicsWorld` so both readers and any future curve reader share it, and so the
bounds guard exists in exactly one place:

```java
/** Absolute EdgeTable row for a particle's contact, or -1 if airborne or no longer resolvable. */
public int resolveContactEdgeRow(int particleRow) {
    ParticleTable particles = particles();
    int owner = particles.contactOwnerEntity(particleRow);
    if (owner < 0) {
        return -1;
    }
    EdgeBlockRef block = world.get(owner, EdgeBlockRef.class);
    int index = particles.contactIndexInBlock(particleRow);
    if (block == null || index < 0 || index >= block.count) {
        return -1;   // owner destroyed, or its shape shrank under us
    }
    return block.start + index;
}
```

`block == null` covers the destroyed-solid case that [05](05-delete-tool.md) creates, and
`index >= block.count` covers a solid whose vertex count shrank. Both return "airborne", which is the
correct and safe answer — the particle simply falls, and the next `step()` re-establishes contact.

### The `Contact` type

Introduce `bob.platformer.engine.physics.Contact` as a record, returned by a single
`Particle.getContact()`:

```java
public record Contact(Solid solid, Line2 edge) {}
```

Keep `getContactSolid()` and `getContactEdge()` as thin delegates so `Player` and `Solid.logic()` do
not change in this item. The reason to introduce the type now rather than later is that
[part-2/10](../part-2/10-contact-advection.md) needs a contact that yields a *normal* from either an
edge row or a `(curve row, t)` pair, and `Player.jump()` is the caller that has to stop caring which.
Adding the type here means that item is a widening, not a refactor.

### Rejected alternative

Clearing every particle's contact on rebuild is a two-line fix and is *correct*, but it costs the
player a frame of "airborne" — and therefore a lost jump and a lost `moveLeftAlongSolid` — every time
a vertex is placed in the editor. Not acceptable given the editor work this whole part enables.
