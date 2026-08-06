# P1-03 — `Solids.destroySolid`

**Stage:** 1 · **Depends on:** [01](01-contact-identity.md), [02](02-solid-lifecycle-pruning.md) ·
**Blocks:** [05](05-delete-tool.md)

## Context

`Solids` has `clearSolids()` (all) and `createSolid()` (one), and nothing in between. Removing a
single solid is the missing plumbing under the delete tool, and it is the first destructive
per-entity operation the physics model has ever had — every existing removal path goes through the
bulk clear, which resets enough state that the per-entity questions never came up.

Keeping this as its own item, separate from the editor UI, is deliberate: it is the piece with the
physics-model consequences, it is testable headlessly with no viewport or input mocking, and the pen
tool will call it too.

## Scope

### In scope

- `Solids.destroySolid(Solid)`.
- Tests covering the edge-table, ECS, and contact consequences.
- Documentation of *why* the implementation is a full rebuild rather than an in-place compaction.

### Out of scope

- Any UI. [05](05-delete-tool.md) owns picking, highlighting, and the click.
- Undo. Genuinely wanted (LE6 names it) but it needs a command/history model that does not exist and
  should not be smuggled in here.
- In-place `EdgeTable` compaction — see below, this is a decision, not a deferral.

## Definition of done

```java
public static void destroySolid(Solid solid) {
    PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
    physicsWorld.forgetSolid(solid.getEntity());           // prune lastSyncedPosition - LE2
    physicsWorld.world().destroyEntity(solid.getEntity()); // drops SolidRef and EdgeBlockRef
    physicsWorld.markTopologyDirty();                      // next syncSolids does a full rebuild
}
```

- `SolidsTest`: after `destroySolid(b)` on a three-solid level, `getSolids()` returns `[a, c]` **in
  that order** — creation order is part of `World`'s contract and level save/load depends on it.
- `PhysicsWorldTest`: after `destroySolid(a)` and a `syncSolids`, the edge table contains exactly
  b's and c's edges, and `world.get(b.getEntity(), EdgeBlockRef.class).start == 0`.
- `PhysicsWorldTest`: a particle resting on `b` before `a` is destroyed still resolves to `b` after
  the rebuild — this is the [01](01-contact-identity.md) fix being exercised by its actual motivating
  case.
- A particle resting on the solid being destroyed reports `getContactSolid() == null` and does not
  throw. It will simply fall, and the next `step()` re-establishes contact.
- Destroying a solid twice, or destroying an unbound solid (`entity == -1`), is a no-op rather than a
  crash.

## Implementation details

### Do not compact `EdgeTable` in place

`markTopologyDirty()` plus the existing `rebuildAllEdges` is already the correct implementation: it
clears the table and re-appends from the now-shorter solid list, recomputing every solid's
`EdgeBlockRef` as it goes. That path is exercised by every single vertex placement in the editor
today, so it is the best-tested code in `PhysicsWorld`.

In-place compaction would mean shifting every later block, patching every `EdgeBlockRef`, and
patching every particle's contact — all of LE1 and LE2 at once, for no benefit at editor-time scale.
Rebuild cost is `O(total edges)` on a level with tens of solids, once, on a click.

Record this reasoning as a comment on `destroySolid`, not just here — the next person to look at
`markTopologyDirty()` will otherwise read it as laziness.

### Guard clause

```java
if (solid == null || solid.getEntity() < 0) {
    return;
}
```

`Solid.UNBOUND_ENTITY` is `-1` and private; either widen it to package-private or compare against
`-1` with a comment. Prefer widening — a magic `-1` in a second file is how the constant stops being
the truth.

### Ordering

`forgetSolid` must run **before** `destroyEntity`, since the entity id is read from the solid and the
solid keeps its id after destruction (nothing unbinds it). Not strictly load-bearing today, but the
inverse order reads as though it might be.

`markTopologyDirty()` must run even if the caller destroys several solids in a loop — it is
idempotent, so no batching special case is needed.
