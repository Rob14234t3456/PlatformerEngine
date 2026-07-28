# P2-08 — `CurveTable` and the bake seam

**Stage:** 3 · **Depends on:** [04](04-curve-validator.md), [07](07-tessellation.md),
[part-1/01](../part-1/01-contact-identity.md) · **Blocks:** [09](09-curve-sweep.md),
[10](10-contact-advection.md), [11](11-broad-phase.md)

## Context

The gate into stage 3. Everything before this runs curves through `EdgeTable` as tessellated lines;
from here the sweep reads curve rows directly.

This item **decides the one question the proposal deliberately left open**: whether `CurveTable`
stores cubics or baked quadratics. Authoring stays cubic either way — that decision is settled and
irreversible-by-design, because
[the bake seam](../../docs/ideas/curve-solids/proposal.md#the-bake-seam-authoring-degree--table-degree)
decouples the two. The engine already demonstrates the pattern: `Solid` authors a `Polygon2` and
`syncSolids` bakes it into `EdgeTable` rows; nothing on the hot path ever sees the authored form.

The recommendation is **quadratics**, on the strength of the
[degree table](../../docs/ideas/curve-solids/proposal.md#circle-versus-curve-the-degree-question):
the operative degree is not circle-vs-curve intersection but **closest point on the curve**, which is
a cubic (Cardano — the same solver the sweep already needs) for a quadratic segment and a quintic
(Abel–Ruffini, no closed form, unbounded iteration) for a cubic one. Quadratics also delete the
intra-segment simplicity and inflection checks entirely and remove the discriminant branch from the
root solver.

## Scope

### In scope

- The degree decision, made explicitly and recorded, with the measurement that justifies it.
- `CurveTable`: a `FloatTable` of fixed-stride rows, mirroring `EdgeTable`.
- `CurveBlockRef` alongside `EdgeBlockRef`.
- The bake in `PhysicsWorld.syncSolids` (full rebuild + in-place block rewrite).
- `ParticleTable` gaining curve contact state.

### Out of scope

- The sweep itself — [09](09-curve-sweep.md). At the end of this item the table is populated and
  unread; `EdgeTable` tessellation from [07](07-tessellation.md) is still what collides.
- Contact advection — [10](10-contact-advection.md).
- Removing the tessellation. It stays permanently for debug draw and as [09](09-curve-sweep.md)'s
  differential oracle.

## Definition of done

### The decision

- A measurement, recorded in the item's commit message or a short note under
  `docs/ideas/curve-solids/`: **how many quadratics a typical authored curve actually needs** at the
  tolerance the game requires. Subdividing a cubic into `n` quadratic pieces scales the cubic term by
  `1/n³` per piece, so error falls as `O(n⁻³)` — doubling the split count cuts error roughly
  eightfold. The proposal's estimate is **two to four quadratics per authored cubic** at level scale,
  against 8–32 line segments for comparable smoothness. Check the exact single-quadratic error bound
  against the reference literature rather than taking it from the proposal.
- The proposal's [remaining open questions](../../docs/ideas/curve-solids/proposal.md#remaining-open-questions)
  section is updated to record the answer.

### The table

| Column | 0–7 | 8 |
|---|---|---|
| Meaning | `P0x P0y P1x P1y P2x P2y P3x P3y` | `FRICTION` |

Stride 7 if the bake targets quadratics (six control floats plus friction).

- World-space coordinates, already transformed by the owning solid's position — same contract as
  `EdgeTable`, so the sweep never calls `getWorldLoop()`.
- Parallel `int` arrays: `ownerEntity` (as `EdgeTable` has) **and `nextRow`** — the row of the next
  segment around the loop. `nextRow` is what makes the slide work in
  [10](10-contact-advection.md); without it, rolling off the end of a segment has nowhere to go.
- Allocated through the same
  [`FloatBufferAllocator`](../../core/src/main/java/bob/platformer/engine/physics/store/FloatBufferAllocator.java)
  seam, so `DIRECT_NATIVE` uploads it identically.
- `CurveTableTest` mirroring whatever `EdgeTable` has: row round-trip, `clear()`, `nextRow` forming
  a cycle over a closed loop.
- `PhysicsWorldTest`: a curve solid's rows are contiguous, its `CurveBlockRef` matches, `nextRow`
  cycles within the block and does not point outside it, and a second curve solid's block does not
  overlap the first's.
- Moving a curve solid rewrites its block in place without changing row count.

### Particle contact state

- `ParticleTable` gains curve contact, expressed in the
  [part-1/01](../part-1/01-contact-identity.md) form — `(ownerEntity, segmentIndex, t)`, **not** a
  raw row index — plus a `COL_CONTACT_T` float column for the curve parameter.
- `Contact` (introduced by [part-1/01](../part-1/01-contact-identity.md)) widens to yield a normal
  from either an edge row or a `(curve row, t)` pair. `Player.jump()` reads that normal and stops
  caring which kind of surface it is standing on — this is what turns the `-1`-sentinel branching in
  two parallel int arrays into one abstraction, and it is the same refactor
  [part-1/01](../part-1/01-contact-identity.md) set up.
- A particle cannot be in contact with an edge and a curve simultaneously; assert it.

## Implementation details

### Baking

If the decision is quadratics, cubic→quadratic subdivision is standard and well-understood — it is
what font rasterisers do to render PostScript cubics through a TrueType quadratic pipeline. Split the
cubic at fixed parameter intervals and fit each piece with the quadratic whose control point is the
intersection of the piece's end tangents.

Costs, stated plainly so they are not a surprise later:

- One authored segment is no longer one table row, so `nextRow` chains are longer and the contact
  parameter `t` is in **baked-segment space**, not authored space. Mechanically fine; it is an extra
  indirection when debugging, and the pen tool's amber segment indices no longer map 1:1 to rows.
- Subdivision points lie on the curve with matching tangents, so `G¹` is preserved — the bake
  introduces no new corners.
- The bake runs in `syncSolids`, on the topology-change path, not the per-frame path.
- The baked geometry needs no re-validation: a quadratic can neither self-intersect nor inflect (see
  [04](04-curve-validator.md)), and the bake preserves position and tangents.

### `nextRow` and the closed-loop requirement

`nextRow` is why the loop must be closed and `G⁰` continuous: if consecutive segments' endpoints do
not coincide, rolling from one to the next **teleports** the particle. `G¹` (collinear handles across
the joint) is desirable but not required — a tangent discontinuity is just a corner, which the engine
already handles for polygons.

Write `nextRow` during the rebuild, where the block's `[start, start + count)` extent is known:
`nextRow[start + i] = start + ((i + 1) % count)`. Assert the cycle closes.

### Two tables, one sweep

`EdgeTable` and `CurveTable` coexist permanently. A level can mix polygons and curves freely, and
[09](09-curve-sweep.md) resolves hits from both into one shared "best hit". Nothing here should make
either table conditional on the other being empty.
