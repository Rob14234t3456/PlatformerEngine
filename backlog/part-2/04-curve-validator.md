# P2-04 — Curve invariant validator (C1–C6)

**Stage:** 2 · **Depends on:** [03](03-curve-solid.md),
[part-1/07](../part-1/07-winding-indicator.md) · **Blocks:** [05](05-pen-tool.md),
[06](06-curves-csv-io.md), [08](08-curve-table-and-bake.md)

## Context

The engine never performs a point-in-region test — it only ever asks "did this trajectory cross the
boundary, and which way does the boundary face there". So the interior of a curve loop matters only
insofar as it makes a **consistent outward normal field on the boundary** well-defined.

That reframing identifies the actual failure mode. On a self-intersecting loop the outward normal
field is inconsistent and the orientation filter **inverts**: on a figure-eight the two lobes carry
opposite induced winding, so one lobe's "outward" normal points into the other. `D·n̂ < 0` then
rejects real entries into one lobe (the particle falls straight through) and accepts exits from the
other (the particle is trapped inside, snapped back in every frame). Neither is recoverable at
runtime, neither produces a NaN or an exception, and both read as "the physics is buggy" rather than
"this level's geometry is invalid".

Topology alone is not enough for a `float` engine on discrete timesteps, hence the metric invariants
C5 and C6. The
[full table](../../docs/ideas/curve-solids/proposal.md#the-invariants) is the spec for this item.

## Scope

### In scope

- A `CurveValidator` producing a `ValidityReport` — pass/fail plus per-segment diagnostics.
- C1 (closed, G⁰), C2 (simple), C3 (regular), C4 (winding), C5 (reach ≥ δ), C6 (curvature radius ≥
  r_min).
- Caching the result on `CurveSolid` via the `validityChecked`/`valid` flags.
- Per-segment cheap checks separable from the expensive pairwise pass, so
  [05](05-pen-tool.md) can run the cheap ones on every mouse-move.

### Out of scope

- Repairing invalid geometry. Except winding, which is **auto-reversed** exactly as
  [part-1/07](../part-1/07-winding-indicator.md) does for polygons — unambiguous for a simple loop,
  and friendlier than refusing.
- Running any of this per frame. Ever. See
  [where validation runs](../../docs/ideas/curve-solids/proposal.md#where-validation-runs): the
  pairwise test is `O(n²)`, irregular and recursive, and keeping it off the per-frame path is what
  keeps GPU offload open.
- Deciding δ and r_min's values empirically. Pick defensible defaults, expose them as constants, and
  tune later.

## Definition of done

- `ValidityReport` carries a boolean, a human-readable message suitable for the
  [status line](../part-1/09-menu-status-line.md), and the index of the offending segment (or a pair
  of indices for C2/C5) so [05](05-pen-tool.md) can tint it amber.
- Each invariant has its own test with a hand-constructed failing case:
  - **C1** — a loop whose last segment's `p3` misses the first's `p0`.
  - **C2 inter-segment** — a figure-eight built from four segments.
  - **C2 intra-segment** — a single cubic in the *loop* class of the loop/cusp/serpentine
    trichotomy, which self-intersects on its own.
  - **C3** — a cubic with `p1 = p2 = p0`, giving `B'(0) = 0`.
  - **C4** — a counter-clockwise loop, asserted to be auto-reversed and then to pass.
  - **C5** — a U-shape whose two arms pass within `δ/2`.
  - **C6** — a tight hairpin whose minimum curvature radius is below `r_min`.
- A valid loop (a rounded rectangle, a circle approximated by four cubics) passes all six.
- `CurveSolid.validate()` computes at most once per shape change — assert the cache with a spy or a
  call counter.

## Implementation details

### Cheap vs expensive

Split explicitly, because the pen tool's live feedback depends on it:

```java
/** Per-segment, O(n). Safe to run on every mouse-move while dragging. */
public static ValidityReport validateSegments(List<CubicSegment> loop);

/** Pairwise, O(n squared). Run once on close, on load, and on any structural edit. */
public static ValidityReport validate(List<CubicSegment> loop);
```

C1, C3, C6 and the intra-segment half of C2 are per-segment. C2 inter-segment, C4 and C5 need the
whole loop.

### C2 — simplicity

**Intra-segment.** A single cubic can self-intersect or cusp on its own. Both fall out of the
loop/cusp/serpentine classification by the discriminant of the canonical form — a closed-form test on
the control points, cheap enough to run per segment per edit. Implement it as such rather than by
sampling; a sampled test misses a small loop between samples, and "misses small loops" is the exact
failure this invariant exists to prevent.

**Inter-segment.** Pairwise curve/curve intersection, skipping adjacent pairs (which share an
endpoint by C1 and would otherwise always report a hit). Use hull-subdivision (Bézier clipping): if
the control-point convex hulls do not overlap, no intersection; otherwise subdivide and recurse to a
depth bound.

The convex-hull property that makes this work is the same one that gives
[11](11-broad-phase.md) a free reject box. Build the AABB-of-control-points helper here and reuse it
there.

**If [08](08-curve-table-and-bake.md) bakes to quadratics, this collapses substantially.** Two facts:
`B''` is constant for a quadratic, so `B' × B''` is constant and the signed curvature never changes
sign — a quadratic segment is always convex and can never contain an inflection; and a non-degenerate
quadratic is an affine image of a parabola arc, and affine maps preserve simplicity, so it can never
self-intersect. Those delete the intra-segment half of C2 and the whole trichotomy. Write the cubic
version anyway — authoring stays cubic and the validator runs on the authored form — but note it,
because it also means the *baked* geometry needs no re-validation.

### C5 — reach

Minimum distance between non-adjacent segments. Reuse the hull-subdivision machinery from C2 with a
distance threshold instead of an overlap test — a near-miss at `δ` is the same computation as a hit
at `0`.

`δ` must exceed the maximum per-frame displacement. With `GRAVITY = -12` and a viewport of
`ExtendViewport(12, 8)`, terminal-ish speeds are a few world units per second, so at 60 Hz a frame's
displacement is on the order of `.2` world units. Set `DEFAULT_MIN_REACH = .5f` and document the
derivation; a value picked without one gets "tuned" to zero by the first person it inconveniences.

Note [part-3](../part-3/) would restate this in **relative** terms — particle displacement plus
surface displacement at the contact point — if moving curve solids are approved.

### C6 — curvature radius

`max κ(t)` over each segment. For a cubic this needs a numerical maximisation of
`|B'×B''| / |B'|³`; sampling at a fixed density plus a local refinement is adequate and is what the
tolerance is for. (For a quadratic it reduces to minimising `|B'(t)|²`, which is closed form.)

`r_min` bounds per-step tangent rotation, so it is derived from the same displacement bound as `δ`:
if a particle moves `s` per frame along an arc of radius `r`, the tangent rotates by `s/r` radians.
Capping that at ~15° per frame with `s ≈ .2` gives `r_min ≈ .75`. Document it the same way.

### Where it runs

- **[Pen tool](05-pen-tool.md):** `validateSegments` on every mouse-move, `validate` on close.
- **[Loader](06-curves-csv-io.md):** `validate` on load, rejecting the level with a diagnostic
  rather than admitting geometry that will misbehave silently.
- **Hot loop:** never. Assumes validity, checks nothing.

Add `Float.isFinite` guards on the resolve outputs in [10](10-contact-advection.md) regardless of how
good this validator is — the NaN failure mode is silent and permanent, and defence in depth is cheap
against a bug with no symptom.
