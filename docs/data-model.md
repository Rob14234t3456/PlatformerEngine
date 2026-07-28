# Data Model

The physics core (`bob.platformer.engine.physics`, `bob.platformer.engine.physics.store`,
`bob.platformer.engine.ecs`) stores every particle's and every solid-edge's data in flat,
interleaved `FloatBuffer`-backed tables rather than as fields scattered across a graph of objects.
`Solid` (the authoring/gameplay object used by the level editor, CSV I/O, and moving platforms) and
`Particle`/`Player` (ECS entities) hold only row/entity **handles** into that data - the physics
sweep itself never touches a `Solid`, a `Polygon2`, or a `Sprite`.

## Storage: `FloatTable`

[`FloatTable`](../core/src/main/java/bob/platformer/engine/physics/store/FloatTable.java) is a
row-major table of fixed-width float rows: one row index is one entity's slice of data, addressed as
`row * stride + column` via `FloatBuffer`'s **absolute** `get(int)`/`put(int, float)`. It never calls
`position()`/`flip()`, so it carries no cursor state. Rows are appended with `addRow()` (the table
grows by doubling, copying old contents across); nothing is ever removed mid-table - `clear()` just
resets the row count to zero, ready to be repopulated from scratch.

Storage flavour is chosen via [`FloatBufferAllocator`](../core/src/main/java/bob/platformer/engine/physics/store/FloatBufferAllocator.java),
a one-method interface with two implementations: `HEAP` (`FloatBuffer.allocate`, the default -
everything here is consumed on the CPU) and `DIRECT_NATIVE` (off-heap, native-order), kept available
as a seam for later GPU upload without touching any calling code.

## The two tables

| Table | Stride | Columns | One row is |
|---|---|---|---|
| [`ParticleTable`](../core/src/main/java/bob/platformer/engine/physics/ParticleTable.java) | 5 | `X, Y, VX, VY, RADIUS` | one particle |
| [`EdgeTable`](../core/src/main/java/bob/platformer/engine/physics/EdgeTable.java) | 5 | `X1, Y1, X2, Y2, FRICTION` | one (already world-space) solid edge |

`ParticleTable` also keeps two parallel `int[]` columns, `contactOwnerEntity` and
`contactIndexInBlock` (both `-1` = airborne), rather than an absolute `EdgeTable` row. This is
per-*row* state, replacing the old `static Solid onSolid` shared by every particle that would ever
exist (code-review-report.md #5).

An absolute row is unstable across a rebuild: `PhysicsWorld.rebuildAllEdges` clears and re-appends
every solid's edges from scratch on any topology change, so a row recorded before a rebuild can point
at the wrong solid afterward, or - if the table shrank - past its end entirely. `(ownerEntity,
indexInBlock)` survives this because `indexInBlock` is a solid's own edge order, which
`rebuildAllEdges` preserves every time. `PhysicsWorld.resolveContactEdgeRow` is the single place that
turns this pair back into an absolute row: it looks up the owner's `EdgeBlockRef` and returns `-1`
(airborne) if the owner was destroyed or its block shrank past the recorded index, rather than
throwing. `EdgeTable` keeps a parallel `int[] ownerEntity` so a hit edge resolves back to the `Solid`
that owns it.

`RADIUS` is always `0` and not yet read by the sweep (which still collides against a single point,
matching the engine's existing behaviour) - it's the reserved hook for a future circle-based
collision model.

**Both position and velocity are buffer-only truth.** `getX()`/`getY()`/`setPosition()`/`translate()`
and `getVx()`/`getVy()`/`setVelocity()`/`addVelocity()` all read and write the row directly; there is
no shadow copy on the `Particle` object to drift out of sync.

Velocity was briefly an exception: `Particle.velocity` was kept as a plain public `Vector2` field
(because `Player`'s move/jump logic reads and writes it between steps) and synchronised into the row
by a per-particle `physicsStep()`, which pushed the field in before stepping and pulled the result back out
after. That round trip only holds while stepping goes *through* a `Particle` - and it doesn't:
`Main.logic()` steps every row at once via `PhysicsWorld.step(delta)`, which never touches a
`Particle` object at all. The result was that everything `Player.controls()` wrote was silently
discarded each frame, so **all player input stopped working** while gravity and collision - which
live entirely in the row - carried on looking perfectly correct. Collapsing velocity into the row
removes the second copy, and with it any way to write to the wrong one.

## The join: a minimal ECS

[`World`](../core/src/main/java/bob/platformer/engine/ecs/World.java) is the join point between the
authoring/gameplay objects and their rows: entities are plain `int` ids, and each component type
(`ParticleRef`, `EdgeBlockRef`, `SolidRef`) has its own sparse store keyed by entity id. There are no
systems in the ECS sense here beyond `PhysicsSystem` itself - components are plain data, and `World`
exists only to give row handles a queryable home:

- **`Particle`/`Player`** creates an entity in its constructor and attaches a
  [`ParticleRef`](../core/src/main/java/bob/platformer/engine/ecs/ParticleRef.java)`{ row }` pointing
  at its `ParticleTable` row.
- **`Solid`** is registered by `Solids.createSolid()`/`createOscillatingSquare()`, which create an
  entity and attach a [`SolidRef`](../core/src/main/java/bob/platformer/engine/ecs/SolidRef.java)`{ solid }`
  pointing back at the authoring object. Once its edges are flattened (below), the same entity also
  carries an [`EdgeBlockRef`](../core/src/main/java/bob/platformer/engine/ecs/EdgeBlockRef.java)`{ start, count }` -
  its contiguous block of rows in `EdgeTable`.

`World.entitiesWith(type)` walks entities in **creation order** (a separate `IntArray`, not the
component stores themselves, whose iteration order is unspecified) - `Solids.getSolids()` depends on
this to keep save/load and editor indexing (`solids.get(0)`, `solids.get(1)`, ...) stable.

## Flattening solids: `PhysicsWorld.syncSolids`

[`PhysicsWorld`](../core/src/main/java/bob/platformer/engine/physics/PhysicsWorld.java) owns the
`World`, `ParticleTable`, and `EdgeTable`, and is where `Solid` polygons get turned into `EdgeTable`
rows. `Main.logic()` calls `syncSolids(Solids.getSolids())` once per frame, before stepping physics:

- **Topology changed** - any solid's vertex count changed since the last sync (`Solid.addVertex`
  marks it `shapeDirty`), or a solid was created/removed (`Solids.createSolid`/`destroySolid`/
  `clearSolids` mark `PhysicsWorld` topology-dirty) - triggers a **full rebuild**: `EdgeTable` is cleared, then every
  solid's edges are appended in list order via `Solid.getShape().getEdges()`, recording each solid's
  `[start, start+count)` block as its `EdgeBlockRef`.
- **Otherwise**, only solids whose position actually moved since the last sync (checked against a
  remembered `Vector2` per entity) have their existing block **rewritten in place** - no row is added
  or removed, so no other solid's block needs to shift.

Either way, this keeps `PhysicsSystem`'s per-frame sweep from ever calling `Solid.getShape()` (which
used to deep-copy the whole polygon, per solid, **twice** per frame - once for collision, once for
debug draw - see code-review-report.md #9) - the sweep only reads `EdgeTable` rows.

**Destroying one solid is a full rebuild, deliberately.** `Solids.destroySolid` prunes the solid's
remembered position, destroys its entity (taking its `SolidRef` and `EdgeBlockRef` with it), and just
marks topology dirty - it does not compact `EdgeTable` in place. Compaction would mean shifting every
later block, patching every `EdgeBlockRef`, and patching every particle's contact; the rebuild is
`O(total edges)`, once, on an editor click, and is the path every vertex placement already exercises.
The window between the destroy and that rebuild is the one state where an `EdgeTable` row's
`ownerEntity` has no `EdgeBlockRef`: `PhysicsSystem` skips such a row instead of resolving it, so a
`step()` before the next `syncSolids` neither throws nor collides with a solid that no longer exists.

**The edge rows are a derived cache, so the invalidation protocol has to be airtight.** `Solid`
therefore does *not* expose its `Polygon2`: the only way to change the shape is `addVertex`, which
sets `shapeDirty`, and reads go through `getBaseVertices()`, an unmodifiable view. A generated
`getBaseShape()` used to hand out the live polygon, so a caller could add or remove vertices without
tripping the flag - leaving the physics model silently stale, or, if the shape shrank, making
`rewriteBlock`'s `i < block.count` loop index past the end of the freshly-computed edge list. Note
that the `Vector2`s in that view are still live instances; this closes the change-the-edge-count
hole, not the mutate-a-vertex-in-place one.

```mermaid
flowchart LR
    Solid -->|getShape&#40;&#41;.getEdges&#40;&#41;, on topology change or move| EdgeTable
    EdgeTable -->|scanned every frame| PhysicsSystem
    ParticleTable -->|scanned every frame| PhysicsSystem
    PhysicsSystem -->|writes new x, y, vx, vy, contact owner/index| ParticleTable
```

## The sweep itself: `EdgeMath` + `PhysicsSystem`

[`EdgeMath`](../core/src/main/java/bob/platformer/engine/physics/EdgeMath.java) is a scalar,
allocation-free transliteration of `util.geometry.Line2`'s segment-intersection math (same formulas,
same tolerance, same exact-zero determinant check) - `EdgeMathTest` runs both implementations against
the same inputs (fixed cases plus a seeded random sweep) to pin that they agree.
[`PhysicsSystem`](../core/src/main/java/bob/platformer/engine/physics/PhysicsSystem.java) is the loop
that replaced the old per-particle step body: for each particle row, integrate gravity/air
resistance, then scan every edge row via `EdgeMath`, keeping the nearest correctly-oriented hit. See
[physics-and-collision.md](physics-and-collision.md) for the full algorithm and its sequence diagram.

`Line2`/`Polygon2` themselves are unchanged and still do all the real work everywhere *outside* the
hot sweep loop: the level editor, CSV save/load, debug draw, and `Player.jump()`'s use of the contact
edge's normal.
