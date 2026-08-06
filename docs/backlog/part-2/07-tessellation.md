# P2-07 — Tessellate curves for rendering

**Stage:** 2 · **Depends on:** [03](03-curve-solid.md) · **Blocks:** [09](09-curve-sweep.md)

## Context

Curves have to become line segments somewhere: there is no Bézier primitive in `ShapeRenderer`, and
none in GL. This item is that conversion, and **only** that conversion — a `CurveSolid` is flattened
into a polyline for **rendering**, cached under the existing `shapeDirty` protocol.

It deliberately does **not** write those segments into
[`EdgeTable`](../../../core/src/main/java/bob/platformer/engine/physics/EdgeTable.java).

An earlier revision of this item did, on the reasoning that it would make curves playable with zero
new physics code, ahead of [08](08-curve-table-and-bake.md) and [09](09-curve-sweep.md). That was
dropped, because those rows have to be removed again the moment the exact sweep lands, and getting
the removal wrong fails silently:

> With a curve solid in **both** tables, every curve is tested twice and the nearest hit wins. On a
> convex arc the true curve bulges toward the particle and the exact math wins, correctly. On a
> concave arc the chord spans the dip and is reached first, so the particle rests up to one
> tolerance *above* the real surface, on an invisible faceted floor. 09's differential test does not
> catch it — that compares `CurveMath` against a fine tessellation in isolation, and both halves
> pass while the assembled system is wrong.

Not building the collision path means never having to dismantle it correctly. It also means
[08](08-curve-table-and-bake.md) no longer lands populated-but-unread: its rows go live at 09, with
no window in which two representations of the same surface are both collidable.

Nothing this item is *for* is lost by that. Flattening is still needed for debug draw, still needed
as [09](09-curve-sweep.md)'s differential oracle, and still what [11](11-broad-phase.md) would fall
back on. All three want `CurveTessellator.flatten`; none of them want edge rows.

## Scope

### In scope

- Tolerance-driven adaptive subdivision of a cubic into line segments.
- `CubicSegment.split(t)`, which the subdivision needs and
  [02](02-cubic-primitives.md) did not add.
- A per-solid flattened cache, in **base-shape** space, invalidated by `shapeDirty`.
- Debug draw for curve solids.

### Out of scope

- Any physics. Curve solids are not collidable at the end of this item, and `PhysicsWorld.syncSolids`
  is untouched — no curve rows in `EdgeTable`, no `EdgeBlockRef` for a curve solid. Collision arrives
  in [08](08-curve-table-and-bake.md) and [09](09-curve-sweep.md), against the exact curve.
- `CurveTable`, baking — [08](08-curve-table-and-bake.md).
- Filled rendering of the world. This item produces the polyline and draws it with
  `ShapeRenderer.line`, matching how polygons render today. Triangulating that polyline into a
  textured mesh is the production renderer's job and a separate item.

## Definition of done

- `CurveTessellator.flatten(CubicSegment, float tolerance)` returns a polyline whose maximum
  deviation from the true curve is within `tolerance`.
- `CubicSegment.split(float t)` returns the two sub-segments, each exactly on the original curve.
- `CurveSolid` caches its flattened base-space polyline, recomputed only when `shapeDirty` is set.
  Assert the cache is not rebuilt on a position change — translation is an isometry, so the
  tessellation is identical and only the transform moves.
- Debug draw renders curve solids, at their world position, from that cache.
- A loop of corner-point (degenerate) cubics flattens to exactly the corner points — the same
  polyline the equivalent `Solid` would draw. This is the cheap version of the equivalence check;
  the collision-level version now lives in [09](09-curve-sweep.md), against a straight cubic.
- Winding survives tessellation: the flattened polyline of a clockwise loop is clockwise. The
  consequence has moved — it is now [08](08-curve-table-and-bake.md)'s bake that has to preserve it
  for `PhysicsSystem` to accept hits from the outside — but flattening is where it is cheapest to
  assert, and a renderer that silently reverses winding would mislead every later diagnosis.
- Segment count is reported somewhere findable (the [status line](../part-1/09-menu-status-line.md),
  or `DebuggerMenu`) — the tolerance/count trade-off is the thing that will need tuning and is
  invisible otherwise.

## Implementation details

### Subdivision

Adaptive, on a flatness criterion, rather than a fixed count. Uniform sampling of `t` is the obvious
alternative and is wrong: `t` is not arc length, so a segment with a tight turn and a long flat tail
gets points bunched along the flat and spread across the turn — visible faceting exactly where the
curve bends, and no principled value for the sample count.

The standard flatness test for a cubic is the distance of the control points `p1`, `p2` from the
chord `p0 → p3`:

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
[C3](../../ideas/curve-solids/proposal.md#the-invariants) violation the validator should have
caught, not a tuning parameter.

De Casteljau split at `t`:

```
q0 = lerp(p0,p1,t)   q1 = lerp(p1,p2,t)   q2 = lerp(p2,p3,t)
r0 = lerp(q0,q1,t)   r1 = lerp(q1,q2,t)
s  = lerp(r0,r1,t)
left  = (p0, q0, r0, s)
right = (s, r1, q2, p3)
```

Pure lerps — no evaluation of the cubic polynomial, so `CubicSegment.at` is not on this path.
Subdivision points lie *on* the curve with matching tangents, so the split introduces no new corners.

### Tolerance

One constant now: `RENDER_TOLERANCE`, whatever looks smooth. The earlier split into a separate
physics tolerance is gone with the physics path — tessellation is no longer what collides, so there
is no second consumer with a different requirement.

[09](09-curve-sweep.md)'s differential oracle passes its own, much finer, value explicitly. Keep
`flatten`'s tolerance a parameter rather than reading the constant internally, so the test can do
that without a seam.

### Caching, and why base space

Cache the polyline in **base-shape** space, not world space, and apply `position` at draw time.

This is the opposite of `EdgeTable`'s contract, which stores world-space rows precisely so the sweep
never transforms (see the `EdgeTable` javadoc and #9). Both are right for their consumer: the sweep
reads rows far more often than they change, so it wants the transform pre-applied; the renderer can
push a transform down the graphics pipeline for free, and wants geometry that survives the solid
moving.

The payoff is that translation costs nothing — and [part-3](../part-3/)'s rotation costs nothing
either, since it is also an isometry and the tessellation depends only on the base shape's flatness.
A moving or rotating curve solid never re-tessellates.

### Debug draw

`Solids.draw` currently walks `EdgeTable` rows and draws each as a line, which covers every polygon
in the world in one allocation-free loop. Curve solids are not in that table and never will be, so
add a second pass over `Solids.getCurveSolids()` drawing each cached polyline.

Because there was never a curve-shaped `EdgeTable` row, this pass is written once and does not
change when [09](09-curve-sweep.md) lands — the case where curves silently vanish from the debug
view, having been dropped from `EdgeTable` without a replacement renderer, cannot arise.

Draw the *tessellated* form rather than sampling the curve independently at draw time: what you see
is then literally what the cache holds, which is the LE5 principle applied to curves.
[08](08-curve-table-and-bake.md) carries that one step further, once a baked form exists.
