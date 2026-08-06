# P2-01 — Make the trajectory fraction a real time of impact

**Stage:** 2 (prerequisite) · **Blocks:** [09](09-curve-sweep.md)

## Context

[`PhysicsSystem.step`](../../../core/src/main/java/bob/platformer/engine/physics/PhysicsSystem.java)
picks the winning edge by:

```java
float fraction = displacement.isZero() ? 0
    : candidatePoint.dot(displacement) / displacement.len2();
```

The true fraction of this frame's displacement at which the particle reaches `X` is
`((X − S) · D) / |D|²`, where `S` is the trajectory origin. The origin term is omitted.

Because the omitted term `(S · D)/|D|²` is **the same constant for every candidate within one
particle-step**, the *ordering* is preserved and today's nearest-hit-wins is correct. This is not a
live bug. But the value is not a time of impact, and the curve design needs a real one:

- to compare hits **across successive resolve iterations** within a frame (the current code resolves
  once and does not iterate; sub-stepping is on the path for fast-moving particles near
  high-curvature geometry);
- to mix curve hits with edge hits on a **common scale** in [09](09-curve-sweep.md), where the curve
  side computes `u` from a root parameter `t` and has no way to reproduce the same arbitrary offset;
- for the `[-tol, 1+tol]` acceptance test in [09](09-curve-sweep.md) to mean what it says.

Landing it on its own, before any curve code, keeps a behaviour-neutral numerical change out of a
change that introduces new behaviour.

## Scope

### In scope

- Correct the fraction to `((X − S) · D) / |D|²`.
- A test that pins the fraction as a genuine `[0, 1]` time of impact.

### Out of scope

- Sub-stepping or iterated resolve. This makes it *possible*, it does not do it.
- Changing which edge wins in any existing scenario — behaviour must be identical.
- The `determinant != 0` exact zero-comparison (#18), deliberately preserved by `EdgeMath`.

## Definition of done

- `fraction` is computed relative to the trajectory origin `(x, y)`.
- Every existing test in `ParticleTest`, `PhysicsWorldTest`, and `EdgeMathTest` passes **unchanged** —
  this is the main assurance that the change is behaviour-neutral, so do not adjust them.
- New `ParticleTest` case: a particle at a known position with a known velocity lands on a solid it
  reaches at a known fraction of its displacement, and the recorded fraction matches to within
  float tolerance. Expose the winning fraction for the assertion rather than inferring it — either
  return it from a small extracted method or assert on the resulting position, which is what the
  fraction determines. Prefer asserting on the extracted method: the resulting position is already
  covered by `stepLandsOnAFlatSolidAndSnapsToTheIntersectionPoint`, so it would not fail if the
  fraction were wrong by a constant.
- The `displacement.isZero()` guard is kept — a zero-length trajectory still divides by zero
  otherwise.

## Implementation details

```java
float fraction = displacement.isZero() ? 0
    : ((candidatePoint.x - x) * displacement.x + (candidatePoint.y - y) * displacement.y)
        / displacement.len2();
```

Written out scalar rather than as `candidatePoint.cpy().sub(x, y).dot(displacement)` — the hot loop
runs this per candidate hit, and the existing code is explicit about not allocating per edge (the
scratch `Vector2`s are allocated once per particle-step and reused). Do not introduce a `cpy()` here.

`x` and `y` are the *pre-integration* position locals, which are exactly `S`. They are still in scope
at that point in the method and are not reassigned until after the loop — verify that when editing,
since the reassignment `x = bestPoint.x` happens in the `bestEdge >= 0` block below.

### Why the current code is not wrong today

Worth a comment, because "fixing" this looks like a no-op and someone will revert it. With
`f(X) = (X · D)/|D|²` and `f*(X) = ((X − S) · D)/|D|²`, we have `f(X) = f*(X) + (S · D)/|D|²`, and `S`
and `D` are fixed for the duration of the edge loop. So `argmin f = argmin f*` — the winner is the
same. Only the *value* changes, and only by a constant, which is precisely why nothing observable
moves and why the curve work cannot use it as-is.
