# P2-02 — `CubicSegment` and the cubic root solver

**Stage:** 2 · **Blocks:** [03](03-curve-solid.md), [09](09-curve-sweep.md)

## Context

Everything downstream needs the same handful of primitives: evaluate a cubic Bézier at `t`, take its
derivative and second derivative, get curvature, and — the piece with all the numerical risk — solve
a scalar cubic in closed form.

Building it first, as pure geometry with no engine dependencies, means it can be tested exhaustively
against analytic answers and property-based invariants before any of it is load-bearing. That matters
disproportionately here, because [C3](../../docs/ideas/curve-solids/proposal.md#the-invariants)
carries a nasty runtime hazard: a NaN reaching the sweep is silently discarded (`fraction <
bestFraction` is `false` for NaN), and a NaN reaching a particle's position or velocity makes every
subsequent comparison fail — the particle stops colliding with anything, permanently, with no error.

This lives alongside `Line2`/`Polygon2` in `util.geometry`, not in `bob.platformer.engine.physics`.
The physics package's `EdgeMath` is the allocation-free scalar port for the hot path; the same split
applies here, and [09](09-curve-sweep.md) adds the scalar port.

## Scope

### In scope

- `util.geometry.CubicSegment`: control points, `at(t)`, `derivativeAt(t)`, `secondDerivativeAt(t)`,
  `curvatureAt(t)`, `normalAt(t)`, monomial coefficients.
- `util.geometry.CubicSolver`: real roots of `at³ + bt² + ct + d = 0`, with the degenerate
  leading-coefficient ladder (cubic → quadratic → linear → constant).
- Exhaustive tests.

### Out of scope

- The allocation-free port — [09](09-curve-sweep.md) does that once the call shape is known, the same
  way `EdgeMath` followed `Line2`.
- Quadratic segments. If [08](08-curve-table-and-bake.md) decides on a quadratic table, the quadratic
  type is added then. Do not speculatively build both.
- Arc length, subdivision, self-intersection classification — [04](04-curve-validator.md) and
  [07](07-tessellation.md).

## Definition of done

- `CubicSegment.at(0)` returns `p0` and `at(1)` returns `p3` **exactly**, for arbitrary control
  points. This is not automatic — the naive monomial evaluation does not give it — see below.
- `derivativeAt(0) == 3(p1 − p0)` and `derivativeAt(1) == 3(p3 − p2)` to float tolerance.
- `normalAt(t)` matches `Line2.getNormal()`'s convention (`rotate90(1).nor()`) so the outward normal
  under clockwise winding is consistent between edges and curves. Pin this with a test that builds a
  degenerate cubic (`p1 = p0`, `p2 = p3`) and asserts its normal equals the corresponding `Line2`'s —
  this is the single most important compatibility assertion in the item.
- `curvatureAt(t)` returns `0` for a straight (degenerate) cubic and `1/r` for a cubic approximating
  a circular arc of radius `r`, to a stated tolerance.
- `CubicSolver` correctness, each its own test:
  - three distinct real roots (discriminant > 0 case);
  - one real root plus a complex pair;
  - a double root;
  - a triple root;
  - `a == 0` → quadratic; `a == b == 0` → linear; all zero → no roots (or all reals — return empty and
    document it).
- Property test: for random control points and random `t₀ ∈ [0,1]`, forming the line through
  `B(t₀)` in a random direction and solving for intersections recovers `t₀` among the roots to
  within `1e-4`. This is the test that actually exercises the solver the way
  [09](09-curve-sweep.md) will.
- **No method returns NaN for finite inputs.** Assert it explicitly, including for zero-length
  derivatives — `normalAt` at a cusp must return a documented sentinel or throw, not `(NaN, NaN)`.

## Implementation details

### Evaluation

Use **de Casteljau** for `at(t)`, not the monomial form:

```java
public Vector2 at(float t) {
    float s = 1 - t;
    float b0 = s * s * s;
    float b1 = 3 * s * s * t;
    float b2 = 3 * s * t * t;
    float b3 = t * t * t;
    return new Vector2(
        b0 * p0.x + b1 * p1.x + b2 * p2.x + b3 * p3.x,
        b0 * p0.y + b1 * p1.y + b2 * p2.y + b3 * p3.y);
}
```

The Bernstein basis is numerically better conditioned than the monomial form and gives exact
endpoints at `t = 0` and `t = 1` (all but one basis function is exactly zero). The monomial form
`a t³ + b t² + c t + d` accumulates cancellation and returns `p3` only approximately at `t = 1`,
which then shows up as a visible seam between segments at a joint.

Keep the monomial coefficients available anyway — [09](09-curve-sweep.md) needs them for the root
solve:

```
a = -p0 + 3p1 - 3p2 + p3
b =  3p0 - 6p1 + 3p2
c = -3p0 + 3p1
d =  p0
```

Expose them as a method returning four `Vector2`s or as six floats; do not cache them on the segment
unless the segment is immutable, since a stale coefficient cache behind a mutated control point is
exactly the `shapeDirty` class of bug `Solid` already documents.

### Derivatives

```
B'(t)  = 3(1-t)²(p1-p0) + 6(1-t)t(p2-p1) + 3t²(p3-p2)
B''(t) = 6(1-t)(p2 - 2p1 + p0) + 6t(p3 - 2p2 + p1)
```

Bernstein form again, same reason.

### Curvature

```
κ(t) = |B'(t) × B''(t)| / |B'(t)|³
```

with `×` the 2D scalar cross `ax*by - ay*bx`. Guard `|B'|` against zero explicitly and return `0`
(documented) rather than dividing — a cusp is a
[C3](../../docs/ideas/curve-solids/proposal.md#the-invariants) violation that the validator is
supposed to have caught, and the geometry layer should not be the thing that crashes when it did not.

Signed curvature (dropping the `| |` on the numerator) is worth exposing separately —
[04](04-curve-validator.md) uses the sign to detect inflections.

### The solver

Cardano. Structure it as an explicit ladder, in this order, since each degenerate case is real:

1. `|a| < ε` → quadratic (`b`, `c`, `d`); recurse down on `|b| < ε` → linear; `|c| < ε` → no roots.
2. Depress: `t = u − b/(3a)` gives `u³ + pu + q = 0`.
3. Discriminant `Δ = (q/2)² + (p/3)³`.
   - `Δ > 0` → one real root, hyperbolic/Cardano form.
   - `Δ = 0` → double or triple root.
   - `Δ < 0` → three real roots, trigonometric form (`acos`/`cos`).
4. Undepress each root by `− b/(3a)`.

Return a `float[]` plus a count, or a small record — **not** a `List<Float>`. This code is on the path
to being ported into the allocation-free `EdgeMath` sibling and boxing every root now sets the wrong
precedent.

Choose `ε` relative to the other coefficients (`ε = 1e-7 * max(|a|,|b|,|c|,|d|)`), not absolute. An
absolute epsilon misclassifies at world scales other than the one it was tuned at, and this engine's
world units are small (the viewport is `ExtendViewport(12, 8)`).

### Precision

Do the solve in `double` internally and return `float`. The inputs are `float` and the consumers are
`float`, but the intermediate `Δ` involves cubing, and the ill-conditioned case — two roots nearly
coinciding, i.e. the trajectory nearly **tangent** to the curve — is not a rare edge case here; it is
the dominant case whenever a particle is sliding. `double` intermediates cost nothing on the CPU. The
GPU story is different and is discussed in
[what costs](../../docs/ideas/curve-solids/proposal.md#what-costs); the structural mitigation there is
[10](10-contact-advection.md), which means a grounded particle never re-solves the cubic at all.
