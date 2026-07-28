# P2-11 — Convex-hull AABB broad phase

**Stage:** 3 (optional) · **Depends on:** [08](08-curve-table-and-bake.md)

## Context

The engine currently has **no broad phase at all**: every particle tests every edge, every frame.
`PhysicsSystem.step` loops `for (int edge = 0; edge < edgeCount; edge++)` over the entire table. With
one particle and a handful of solids that is nowhere near the frame's bottleneck, which is why it has
never mattered.

Curves make a cheap broad phase newly *available* rather than newly necessary. The **convex-hull
property** of Bézier curves gives a free conservative bound — the curve lies entirely within the
convex hull of its control points, so the control-point AABB is a valid reject box, cheap and uniform
to evaluate. And the same applies to edges, where the AABB is just the two endpoints.

This is listed as optional and last on purpose. It is a strict improvement with no behavioural change,
which makes it the ideal thing to defer: it can land any time after
[08](08-curve-table-and-bake.md), it can be reverted with no consequence, and it should only be built
if a measurement says the sweep is actually costing something.

## Scope

### In scope

- Per-row AABB, stored or computed, for both `EdgeTable` and `CurveTable`.
- A trajectory-AABB overlap reject at the top of each row loop.
- A measurement establishing whether this is worth keeping.

### Out of scope

- A spatial index — grid, BVH, sweep-and-prune. That is a different item with real structural
  consequences, and nothing currently justifies it.
- Any change to which hits are reported. This is a pure reject-early optimisation; the set of
  accepted hits must be **identical**.
- GPU offload. This helps it (uniform, branch-free reject) but does not do it.

## Definition of done

- A benchmark, run before and after, on a level with a realistic curve count. If the improvement is
  not measurable, **say so and close the item without merging** — that is a legitimate outcome and
  more useful than an unmeasured optimisation.
- Differential test: for random trajectories against a random level, the set of accepted hits with
  the broad phase enabled is exactly equal to the set without it. Make the broad phase toggleable for
  the duration of this test, then decide whether the toggle stays.
- The reject is conservative in the correct direction — a false *accept* is a wasted narrow-phase
  test, a false *reject* is a missed collision. Test the boundary case where the trajectory grazes the
  AABB corner.

## Implementation details

### The bound

For a curve row, the AABB of the control points. This is conservative because of the convex-hull
property: `B(t)` is a convex combination of the control points for `t ∈ [0,1]`, so it lies in their
convex hull, which lies in their AABB. It is *loose* for an S-shaped segment whose control points
swing wide — acceptable, since the point is a cheap reject, not a tight one.

For an edge row it is the AABB of the two endpoints, which is exact.

The AABB helper already exists if [04](04-curve-validator.md) landed — its hull-subdivision
intersection test builds control-point AABBs for the same reason. Reuse it rather than writing a
second one.

### Storing versus computing

Computing four `min`/`max` per row per particle is roughly the cost of the reject it saves at
`P = 1`, so with one particle **compute it inline** and skip the storage. Storing it as four extra
float columns only pays off when `P` is large enough that the same row is tested repeatedly within a
frame — which is exactly the regime that would also justify a real spatial index. Note the crossover
rather than pre-building for it.

### The reject

```java
float tminX = Math.min(x, trajectoryEndX), tmaxX = Math.max(x, trajectoryEndX);
float tminY = Math.min(y, trajectoryEndY), tmaxY = Math.max(y, trajectoryEndY);
// per row:
if (rowMaxX < tminX || rowMinX > tmaxX || rowMaxY < tminY || rowMinY > tmaxY) {
    continue;
}
```

Hoist the trajectory bounds out of the row loop — they are constant for the whole particle-step, the
same way `displacement` already is.

Note the existing `DEFAULT_INTERSECTION_FORWARDS_TOLERANCE` of `.05f` means a hit can be accepted
slightly *outside* the nominal trajectory segment. Inflate the trajectory AABB by that tolerance, or
the broad phase will reject hits the narrow phase would have accepted — turning a tolerance into a
silent behaviour change. This is the single most likely way to get this item wrong.
