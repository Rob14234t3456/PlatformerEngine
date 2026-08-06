# P3-02 — Rotation in the transform and sync path

**Approval:** required · **Depends on:** [01](01-delta-scaled-solid-motion.md),
[part-2/08](../part-2/08-curve-table-and-bake.md) · **Blocks:**
[03](03-rotating-curve-contact.md)

## Context

A `CurveSolid` currently has `position` and `velocity` and nothing else — deliberately, since
[part-2/03](../part-2/03-curve-solid.md) put rotation out of scope pending this approval. Adding
rotation touches two places: the transform that produces world-space geometry, and the sync path that
decides whether a solid's table rows need rewriting.

`PhysicsWorld.syncSolids` has a two-path structure — full rebuild on topology change, in-place block
rewrite when only the position moved — gated by:

```java
private boolean positionChanged(Solid solid) {
    Vector2 last = lastSyncedPosition.get(solid.getEntity());
    return last == null || !last.epsilonEquals(solid.getPosition());
}
```

A rotating solid whose position is unchanged reports `false` and its rows are never rewritten: it
rotates visually (if debug draw uses the live transform) and does not rotate physically. That is the
concrete defect this item exists to prevent.

## Scope

### In scope

- A `rotation` (and `angularVelocity`, and `pivot`) on `CurveSolid`.
- `getWorldLoop()` applying rotation about the pivot, then translation.
- `positionChanged` → `transformChanged`, including rotation.
- Rows rewritten per frame for a rotating solid.

### Out of scope

- The contact resolve in the rotating frame — [03](03-rotating-curve-contact.md). At the end of this
  item a rotating curve is *geometrically* correct and a particle standing on it behaves as though
  the surface were static and teleporting, which is wrong and is 03's job.
- **Scaling.** Explicitly excluded, and this is a decision, not an omission: rigid motion is an
  isometry and preserves every invariant exactly, so a `CurveSolid` validated once at edit time stays
  valid forever. Scaling changes reach and curvature radius linearly, so
  [C5 and C6](../../ideas/curve-solids/proposal.md#the-invariants) would need rechecking against
  the current scale. Rigid-only is a cheap constraint to state and it protects the whole validation
  story.
- Shape animation (moving control points over time). Same reasoning, harder: it invalidates
  everything and puts the `O(n²)` validator on the per-frame path.
- Rotation for polygons. It would work identically and is a reasonable follow-up; keeping this item
  to curves keeps the polygon tests untouched.

## Definition of done

- `CurveSolid` has `rotation` (radians), `angularVelocity`, and `pivot` (in **base-shape** space).
- `getWorldLoop()` returns control points rotated about `pivot` then translated by `position`.
  Rotating each of the four control points is exactly equivalent to rotating the curve, because a
  Bézier is an affine combination of its control points and rotation is affine — worth a comment,
  since it looks like an approximation.
- `PhysicsWorld` tracks last-synced **rotation** alongside last-synced position, and
  `transformChanged` returns true if either differs.
- A curve solid with non-zero `angularVelocity` and zero `velocity` has its `CurveTable` block
  rewritten every frame. Test by asserting the row contents change, not by asserting the method was
  called.
- Row **count** never changes under rotation — rotation cannot change the segment count, so the
  in-place path stays valid. Assert it in `rewriteBlock` and fall back to `markTopologyDirty()` if it
  ever fails, the same guard [part-2/08](../part-2/08-curve-table-and-bake.md) adds for translation.
- `lastSyncedRotation` is pruned by `forgetSolid`, exactly as `lastSyncedPosition` is — the
  [part-1/02](../part-1/02-solid-lifecycle-pruning.md) aliasing bug reproduces identically for any
  second map keyed by entity id. This is the most likely way to reintroduce a bug that has already
  been fixed once.
- A rotating curve solid saved and reloaded ([part-2/06](../part-2/06-curves-csv-io.md)) round-trips
  its **base** loop and its pivot — not its current rotated world points. This is LE10 again, and it
  is why [part-1/11](../part-1/11-save-base-shape.md) had to land first.

## Implementation details

### Cost, stated plainly

`CurveTable` rows hold world-space control points (as `EdgeTable` does), so a rotating solid rewrites
all 8 (or 6) floats per row per frame. That is exactly what `rewriteBlock` already does for a moving
polygon, so the machinery exists; the only new thing is the gate.

### The comparison

`epsilonEquals` on `Vector2` has a default epsilon; for a scalar rotation use an explicit one:

```java
private boolean transformChanged(CurveSolid solid) {
    Vector2 lastPos = lastSyncedPosition.get(solid.getEntity());
    Float lastRot = lastSyncedRotation.get(solid.getEntity());
    return lastPos == null || lastRot == null
        || !lastPos.epsilonEquals(solid.getPosition())
        || Math.abs(lastRot - solid.getRotation()) > ROTATION_EPSILON;
}
```

`ROTATION_EPSILON` on the order of `1e-5` radians. Too large and a slow rotation never triggers a
rewrite — a genuinely nasty failure mode, since the surface would be visibly rotating and physically
static. Add a test with a deliberately slow `angularVelocity` for exactly that reason.

Consider folding the two maps into one `Map<Integer, Transform>` record — fewer places to forget to
prune, which is the failure mode called out above.

### Pivot in base space

Storing the pivot in base-shape space rather than world space means it translates with `position` for
free and does not need re-deriving. It is also what the level format should store. A pivot of
`(0, 0)` in base space is the natural default and matches how the pen tool would author a shape
around the origin.
