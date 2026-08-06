# P2-03 — `CurveSolid` authoring object

**Stage:** 2 · **Depends on:** [02](02-cubic-primitives.md) ·
**Blocks:** [04](04-curve-validator.md), [05](05-pen-tool.md), [06](06-curves-csv-io.md),
[07](07-tessellation.md)

## Context

`CurveSolid` is the authoring-side sibling of
[`Solid`](../../../core/src/main/java/bob/platformer/engine/objects/solids/Solid.java): an object
registered in `Solids`, bound to an ECS entity, holding a `position`/`velocity` and a base shape, with
the same `shapeDirty` invalidation protocol. The base shape is a **closed piecewise cubic Bézier
loop** — a cyclic sequence of segments where `P₃(i) == P₀(i+1)` and the last segment closes back onto
the first.

It is a **sibling, not a subclass**. `Solid` is defined by having a `Polygon2` and by being flattened
into `EdgeTable`; a curve is baked into a different table and swept by different math. Subclassing
would mean every `EdgeTable` consumer has to ask "but is it really a polygon?" — and `Solids`,
`PhysicsWorld.syncSolids`, `LevelSaver`, and `PhysicsSystem` are all `EdgeTable` consumers.

That decision has an immediate consequence this item has to face: `Solids.getSolids()` returns
`List<Solid>` and `PhysicsWorld.syncSolids` takes `List<Solid>`. Curves need their own registration
path through the same `Solids` facade without widening those signatures into something meaningless.

## Scope

### In scope

- `CurveSolid` and its registration in `Solids` (`createCurveSolid`, `getCurveSolids`,
  `destroyCurveSolid`).
- A `CurveSolidRef` ECS component alongside `SolidRef`.
- The `shapeDirty` protocol, mirroring `Solid`'s exactly.
- G⁰ enforcement at the authoring API level: adding a segment whose `p0` does not match the previous
  segment's `p3` is a programming error, not a validation warning.

### Out of scope

- Validation of the *geometric* invariants (simplicity, regularity, reach, curvature) —
  [04](04-curve-validator.md). This item stores a `valid`/`validityChecked` pair and leaves the
  computation to that item.
- `CurveTable`, baking, any physics — [08](08-curve-table-and-bake.md) and
  [09](09-curve-sweep.md). Rendering is [07](07-tessellation.md).
- Rotation or a pivot. [part-3](../part-3/) is approval-open; do not add a `rotation` field now.

## Definition of done

```java
public class CurveSolid {
    private final Vector2 position;
    private final Vector2 velocity;
    private final List<CubicSegment> baseLoop;   // not exposed live - see Solid.getBaseVertices()
    private final float friction;
    private int entity = UNBOUND_ENTITY;
    private boolean shapeDirty = true;
    private boolean validityChecked = false;
    private boolean valid = false;

    public void addSegment(CubicSegment segment);
    public List<CubicSegment> getLoop();          // unmodifiable view
    public List<CubicSegment> getWorldLoop();     // transformed by position
    public boolean isClosed();
}
```

- `addSegment` throws `IllegalArgumentException` if the loop is non-empty and the new segment's `p0`
  is not within epsilon of the previous segment's `p3`.
- `addSegment` sets `shapeDirty = true` and `validityChecked = false`.
- `getLoop()` returns an unmodifiable view — the same reasoning as `Solid.getBaseVertices()`, which
  documents that handing out the live collection lets a caller change the segment count behind
  `shapeDirty` and desynchronise the derived table rows.
- `isClosed()` is true iff there are ≥2 segments and the last segment's `p3` matches the first's `p0`.
- `Solids.createCurveSolid()` registers with the ECS world and marks topology dirty, mirroring
  `registerSolid`.
- `Solids.getCurveSolids()` returns them in creation order, like `getSolids()`.
- `SolidsTest`: creating a mix of solids and curve solids leaves `getSolids()` returning **only** the
  polygons — this is the assertion that pins the sibling decision.
- `CurveSolidTest` covers the G⁰ rejection, the dirty protocol, and `getWorldLoop()` applying position.

## Implementation details

### Registration

`Solids.registerSolid` is `private static` and takes a `Solid`. Extract the entity-creation half:

```java
private static int registerEntity(Object component) {
    PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
    int entity = physicsWorld.world().createEntity();
    physicsWorld.world().set(entity, component);
    physicsWorld.markTopologyDirty();
    return entity;
}
```

`World.set` keys the store by `component.getClass()`, so `SolidRef` and `CurveSolidRef` land in
separate stores and `entitiesWith(SolidRef.class)` is unaffected — which is exactly what makes the
sibling model cheap here.

### `getWorldLoop` and allocation

`Solid.getShape()` returns `baseShape.cpy().transform(position)` — a fresh copy every call. That was
identified as a per-frame cost (#9) and is why the flattened `EdgeTable` exists at all. `CurveSolid`
inherits the same shape: `getWorldLoop()` allocates, and is therefore an **edit-time and sync-time**
method only. Say so in the javadoc and do not call it from anything that runs per frame — the whole
point of [08](08-curve-table-and-bake.md) is that the sweep reads table rows.

### Friction

Mirror `Solid`: `private static final float DEFAULT_FRICTION = .005f`, `final`, no setter. Curves make
friction more interesting (it is the mechanism by which a
[rotating](../part-3/03-rotating-curve-contact.md) surface transfers momentum) but per-solid friction
authoring is a separate feature that polygons do not have either.

### Validity flags

Store them, do not compute them:

```java
/** Cached result of the last validate() call. Invalidated by any shape change - see P2-04. */
private boolean validityChecked = false;
private boolean valid = false;
```

The reason they live here rather than in the validator is the
[`shapeDirty` invalidation protocol](../../ideas/curve-solids/proposal.md#where-validation-runs):
validation is edit-time and load-time, never per-frame, and its result is cached on the solid and
invalidated by the same edit that would change the answer. Wiring the flag now means
[04](04-curve-validator.md) is purely the algorithm.
