# Part 3 — Moving curve solids

> **Approval open.** Nothing in this folder is committed to. It is written out for evaluation, per
> the [proposal](../../docs/ideas/curve-solids/proposal.md#part-3--moving-curve-solids-approval-open).
> A static-only `CurveSolid` is a complete feature, and nothing in
> [part-1](../part-1/) or [part-2](../part-2/) depends on any of this.

**Do not start items 02–04 without a decision.** Item [01](01-delta-scaled-solid-motion.md) is the
exception: it is a standalone bug fix for **polygons** that stands entirely on its own merits, and it
should be picked up regardless of what happens to the rest of this part.

| # | Item | Needs approval | Depends on |
|---|---|---|---|
| [01](01-delta-scaled-solid-motion.md) | Delta-scale solid motion, remove the `Player` reach-in | **No** — standalone bug fix | — |
| [02](02-transform-changed-sync.md) | Rotation in the transform + sync path | Yes | 01, [part-2/08](../part-2/08-curve-table-and-bake.md) |
| [03](03-rotating-curve-contact.md) | Surface-frame contact resolve | Yes | 02, [part-2/10](../part-2/10-contact-advection.md) |
| [04](04-moving-solid-stability.md) | Relative-motion invariants and sub-stepping | Yes | 03 |

## The argument, in short

**Translation is free for curves.** A curve contact is `(row, t)`, and `t` is a parameter in the
curve's *own* frame, not a world position. Translating a `CurveSolid` therefore requires nothing at
all: re-evaluate `B(t)` against the moved control points and the particle is exactly where it should
be, still exactly on the surface. No translate-the-player hack, no accumulated drift, correct for any
number of particles. That is strictly better than the polygon case, where contact is a world-space
point on a world-space edge and carrying the particle means explicitly adding the platform's
displacement.

**Rotation is where the design question is**, and where the mechanic gets genuinely fun, because a
rotating surface can *do work on* the particle.

**Validation costs nothing extra.** Rigid motion — translation plus rotation — is an isometry, so it
preserves **every** invariant in
[the table](../../docs/ideas/curve-solids/proposal.md#the-invariants) exactly: distances, reach,
curvature, winding, simplicity. A `CurveSolid` validated once at edit time stays valid forever under
rigid motion, and the validator never runs at runtime.

That is the strong argument for **restricting moving curve solids to rigid motion only**. Scaling
changes reach and curvature radius linearly, so C5 and C6 would need rechecking against the current
scale; shape animation (moving control points over time) invalidates everything and puts the `O(n²)`
validator on the per-frame path — precisely the thing that
[forecloses GPU offload](../../docs/ideas/curve-solids/proposal.md#where-validation-runs). Rigid-only
is a cheap constraint to state and it protects the whole validation story.
