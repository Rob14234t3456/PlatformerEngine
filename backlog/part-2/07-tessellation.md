# P2-07 — Flatten curves into `EdgeTable`

**Stage:** 2 · **Depends on:** [03](03-curve-solid.md) · **Blocks:** [06](06-curves-csv-io.md),
[08](08-curve-table-and-bake.md)

## Context

This is the item that makes curves **playable with zero new physics code**. A `CurveSolid` is
tessellated into line segments and appended to the existing
[`EdgeTable`](../../core/src/main/java/bob/platformer/engine/physics/EdgeTable.java), where the
existing sweep collides with it like any other edge. Everything authored in
[05](05-pen-tool.md) becomes real geometry immediately, and the entire stage-2 body of work —
authoring, format, validation — can be finished and used before a single line of curve math enters
`PhysicsSystem`.

It is explicitly **not a throwaway**:

- Curves need flattening for **debug draw** regardless — `Solid.drawDebug` renders edges via
  `ShapeRenderer.line`, and there is no Bézier primitive.
- It is the broad phase's fallback.
- It is an excellent **differential test oracle** for [09](09-curve-sweep.md): a fine tessellation
  and the exact solve should agree to within tessellation error, the same way `EdgeMathTest` pins
  `EdgeMath` against `Line2`.

## Scope

### In scope

- Tolerance-driven adaptive subdivision of a cubic into line segments.
- `PhysicsWorld.syncSolids` learning about curve solids: full rebuild and in-place block rewrite,
  mirroring the polygon paths.
- Debug draw for curve solids.

### Out of scope

- `CurveTable`, the bake to quadratics, any exact curve math — [08](08-curve-table-and-bake.md) and
  [09](09-curve-sweep.md).
- Contact `t`. A particle on a tessellated curve is on an *edge*, with edge contact semantics. The
  slide mechanic does not exist yet and will still staircase; that is expected and is the whole
  reason stage 3 exists.
- Broad phase — [11](11-broad-phase.md).

## Definition of done

- `CurveTessellator.flatten(CubicSegment, float tolerance)` returns a polyline whose maximum
  deviation from the true curve is within `tolerance`.
- `PhysicsWorld.syncSolids` writes curve solids' flattened edges into `EdgeTable` alongside polygons,
  recording an `EdgeBlockRef` per curve solid exactly as it does per solid.
- A curve solid tessellated from a loop of corner-point cubics produces **exactly** the same edge rows
  as the equivalent `Solid` — the degenerate-cubic equivalence, asserted at the table level.
- A particle dropped onto a tessellated curve lands on it and does not fall through, at a tolerance
  that produces segments comparable to a per-frame displacement.
- Winding survives tessellation: the flattened polyline of a clockwise loop is clockwise, so
  `PhysicsSystem`'s `determinant > 0` filter accepts hits from the outside. Test with a particle
  falling onto the top of a curve, which is the case that fails if it does not.
- Debug draw renders curve solids.
- Segment count is reported somewhere findable (the [status line](../part-1/09-menu-status-line.md),
  or `DebuggerMenu`) — the tolerance/count trade-off is the thing that will need tuning and is
  invisible otherwise.

## Implementation details

### Subdivision

Adaptive, on a flatness criterion, rather than a fixed count. The standard flatness test for a cubic
is the distance of the control points `p1`, `p2` from the chord `p0 → p3`:

```java
static boolean isFlatEnough(CubicSegment s, float tolerance) {
    float d1 = distanceFromLine(s.p1, s.p0, s.p3);
    float d2 = distanceFromLine(s.p2, s.p0, s.p3);
    return Math.max(d1, d2) <= tolerance;
}
```

If flat enough, emit the chord; otherwise split at `t = 0.5` with de Casteljau and recurse. Cap the
recursion depth (8 is generous — that is 256 segments from one cubic) and emit the chord at the cap
regardless, so a pathological segment cannot produce unbounded output. That cap is a safety net for a
[C3](../../docs/ideas/curve-solids/proposal.md#the-invariants) violation the validator should have
caught, not a tuning parameter.

De Casteljau split at `t`:

```
q0 = lerp(p0,p1,t)   q1 = lerp(p1,p2,t)   q2 = lerp(p2,p3,t)
r0 = lerp(q0,q1,t)   r1 = lerp(q1,q2,t)
s  = lerp(r0,r1,t)
left  = (p0, q0, r0, s)
right = (s, r1, q2, p3)
```

Subdivision points lie *on* the curve with matching tangents, so the split introduces no new corners.

### Tolerance

Physics tolerance and render tolerance are different numbers and should be different constants.
Physics wants segments short enough that the discrete facets are below the player's scale (the player
renders at roughly `.3` world units); rendering wants whatever looks smooth. Start both at `.02f` and
separate them if they diverge — but declare them separately from day one so the divergence is a value
change, not a refactor.

### `syncSolids`

`syncSolids(List<Solid>)` is called from `Main.logic()` as
`physicsWorld.syncSolids(Solids.getInstance().getSolids())`. Rather than widen that signature — which
would put curve solids into a `List<Solid>` and undo [03](03-curve-solid.md)'s sibling decision —
have `PhysicsWorld` read the curve list itself, or add a parallel parameter:

```java
public void syncSolids(List<Solid> solids, List<CurveSolid> curveSolids)
```

Prefer the explicit parameter: `PhysicsWorld` reaching into `Solids` would invert the current
dependency direction (`Solids` depends on `PhysicsWorld`, not the reverse) and create a cycle.

Then `rebuildAllEdges` appends polygons first, then curves, each getting an `EdgeBlockRef`. Order
matters only for determinism, which the tests depend on — pick "polygons then curves" and pin it.

The in-place `rewriteBlock` path is trickier for curves: a moving curve's tessellation could in
principle produce a *different segment count* at a different position, which would break the
fixed-block assumption. It does not, because tessellation depends only on the base shape's flatness
and translation is an isometry — but that is exactly the kind of invariant that is true until someone
adds scaling. Assert `flattened.size() == block.count` in `rewriteBlock` and fall back to
`markTopologyDirty()` if it ever fails, rather than indexing past the end of the list.

### Debug draw

`Solids.draw` iterates `getSolids()`. Add a matching curve pass. Drawing the *tessellated* form
rather than sampling the curve independently is the point — what you see is then literally what
collides, which is the LE5 principle applied to curves.
