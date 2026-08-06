# P2-09 — Trajectory versus curve in `PhysicsSystem`

**Stage:** 3 · **Depends on:** [01](01-trajectory-fraction.md), [02](02-cubic-primitives.md),
[07](07-tessellation.md), [08](08-curve-table-and-bake.md) · **Blocks:**
[10](10-contact-advection.md)

## Context

The exact collision test. Write the segment in monomial form, `B(t) = a·t³ + b·t² + c·t + d`, with

```
a = -P₀ + 3P₁ - 3P₂ + P₃
b =  3P₀ - 6P₁ + 3P₂
c = -3P₀ + 3P₁
d =  P₀
```

The trajectory is the segment `S → E`, `D = E − S`. Its implicit line form is `N·(X − S) = 0` where
`N = perp(D) = (−Dy, Dx)`. Substituting `B(t)` gives a **scalar cubic in t**:

```
(N·a)t³ + (N·b)t² + (N·c)t + N·(d − S) = 0
```

This is the single most important property of the whole proposal: line-versus-cubic-Bézier is a cubic
root-find with a **closed form**. No subdivision, no Newton iteration, no unbounded loop — a fixed
instruction count per primitive, which is what keeps the GPU door open. With quadratic segments it
degrades further, to a plain quadratic.

## Scope

### In scope

- A scalar, allocation-free curve intersection in the `EdgeMath` idiom.
- The sweep loop over `CurveTable` rows, resolving into the same best-hit as `EdgeTable`.
- The **per-root** orientation filter.
- Differential testing against [07](07-tessellation.md)'s tessellation.

### Out of scope

- Contact advection and the slide — [10](10-contact-advection.md). This item produces a *hit*; the
  resolve is still today's snap-and-parallelize, which on a curve advances along the straight tangent
  and therefore flies off convex arcs and sinks into concave ones. That is expected here and is
  exactly what 10 fixes.
- Broad phase — [11](11-broad-phase.md).
- Removing [07](07-tessellation.md)'s tessellation. It is the renderer and this item's oracle, and it
  was never a collision path, so there is nothing here to remove.

## Definition of done

- `CurveMath` (sibling of `EdgeMath`, same package, same conventions): scalar signature, no
  allocation per row, `Vector2` scratch passed in by the caller and reused across the whole row loop.
- For each real root `t* ∈ [0,1]`:
  1. `X = B(t*)`; trajectory fraction `u = ((X − S)·D) / |D|²`. Accept if `u ∈ [−tol, 1+tol]`, using
     the existing `EdgeMath.DEFAULT_INTERSECTION_FORWARDS_TOLERANCE`. This is
     [01](01-trajectory-fraction.md)'s corrected fraction — it must be the *same* scale as the edge
     side or the two primitive types cannot be compared.
  2. Tangent `T = B'(t*) = 3a·t*² + 2b·t* + c`; outward normal `n̂ = normalize(rot90(T))`, matching
     `Line2.getNormal()`'s `rotate90(1)` under the clockwise convention.
  3. **Orientation filter:** accept only if `D·n̂ < 0`.
- Nearest-hit-wins across **both** tables: the smallest `u` over all curve rows and all edge rows
  wins, so a level mixing the two resolves correctly. Test with a particle whose trajectory crosses a
  curve and an edge in the same frame, in each order.
- **The tables partition the world.** A level of polygons and curve solids produces `EdgeTable` rows
  for the polygons only — assert a curve solid contributes zero. This is the assertion that keeps the
  double-collision failure described in [07](07-tessellation.md) and
  [08](08-curve-table-and-bake.md) unreachable, and it is cheap to state now precisely because no
  item ever wired the other arrangement up.
- A curve solid whose segments are all **degenerate** (control points on the chord) collides
  identically to the equivalent `Solid`: same hit point, same normal, same trajectory fraction. This
  is the collision-level half of the equivalence [07](07-tessellation.md) asserts at the polyline
  level, and it doubles as the sign check below.
- Differential test against tessellation: for random valid curves and random trajectories, the exact
  hit point agrees with a fine tessellation's hit point to within tessellation error. This is the
  `EdgeMathTest`-against-`Line2` pattern applied to the thing it is most useful for.
- A trajectory crossing one segment **three times** reports the nearest crossing, and the two
  rejected crossings are rejected for the right reason (orientation, not ordering). Construct this
  case explicitly; it is the case that a naive port gets wrong.
- No `Float.isFinite` violation escapes into `bestPoint` or the particle row. Assert on a
  deliberately degenerate row even though [04](04-curve-validator.md) should prevent it existing.

## Implementation details

### The orientation filter must move inside the root loop

Today the determinant test is a **per-edge early-out hoisted out of the intersection**, because a
straight edge has one normal:

```java
float determinant = EdgeMath.determinant(ex1, ey1, ex2, ey2, x, y, trajectoryEndX, trajectoryEndY);
if (determinant <= 0) {
    continue;
}
```

A cubic's normal varies along the curve, and one trajectory can cross one segment up to **three**
times with different orientations at each crossing (twice for a quadratic). So the filter must run
**per root**, inside the loop. Hoisting it would be silently wrong — and "silently" is the operative
word, since the symptom is a particle passing through one part of one curve.

`D·n̂ < 0` is exactly equivalent to the existing test for a straight edge: with `n = rot90(v) =
(−vy, vx)`, `D·n = −(Dx·vy − Dy·vx) = −determinant`, so `determinant > 0 ⟺ D·n < 0`. Pin that
equivalence with a test against a degenerate (straight) cubic — it is the cheapest possible guard
against getting the sign backwards, which is the one mistake here that produces a level that looks
fine and is uniformly non-collidable.

Note the filter only needs the *sign* of `D·n`, so the `normalize` can be skipped for the test itself
and done once for the winning root.

### Structure of `step`

Keep the two loops separate rather than interleaving:

```java
// existing edge loop, writing bestFraction / bestEdge / bestPoint
// then:
for (int curveRow = 0; curveRow < curves.rowCount(); curveRow++) {
    // solve, iterate roots, update bestFraction / bestCurveRow / bestT / bestPoint
}
```

with `bestEdge` and `bestCurveRow` mutually exclusive — whichever produced the current `bestFraction`
is set and the other is `-1`. Clearing the loser explicitly on each improvement is the part that gets
forgotten.

### Allocation

`PhysicsSystem.step`'s existing comment is explicit that the scratch `Vector2`s are allocated **once
per particle-step and reused across the whole edge loop, not once per edge**. Hold that line. The
root solver from [02](02-cubic-primitives.md) returns roots in a caller-supplied `float[3]`, not a
collection — port it into `CurveMath` in that form.

The monomial coefficients are six floats per row (eight for a cubic); compute them as locals inside
the row loop, not as objects.

### Precision

[02](02-cubic-primitives.md) solves in `double` internally. Keep that in the port. The
ill-conditioned case — two roots nearly coinciding, i.e. the trajectory nearly **tangent** — is the
dominant case whenever a particle slides, not a rare edge case. The structural mitigation is
[10](10-contact-advection.md): a grounded particle does not re-solve the cubic at all, it advances
`t` directly, so the solver only ever runs for particles arriving transversally from free flight,
which is the well-conditioned regime. That is a strong argument for building 10 properly rather than
approximating it with repeated sweeps.

### The sharp-corner TODO

`PhysicsSystem.step`'s existing TODO about particles catching on triangle corners is **not** fixed by
this. Joints between segments are still corners. Curves reduce how often it is hit; they do not remove
it. Leave the TODO where it is.
