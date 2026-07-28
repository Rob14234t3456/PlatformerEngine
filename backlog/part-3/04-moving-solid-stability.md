# P3-04 — Relative-motion invariants and sub-stepping

**Approval:** required · **Depends on:** [03](03-rotating-curve-contact.md)

## Context

[C5](../../docs/ideas/curve-solids/proposal.md#the-invariants) — reach `≥ δ`, no two boundary points
closer than `δ` except along the curve — is validated at edit time against a `δ` chosen to exceed the
maximum per-frame **particle** displacement. That is sufficient for a static curve.

For a moving one it is not. The invariant has to be restated in **relative** terms: `δ` must exceed
particle displacement **plus surface displacement at the contact point**. A fast-spinning tight loop
can sweep past a particle within one frame even if the particle is barely moving — the particle
tunnels through the surface, or gets snapped alternately onto the two facing walls, and neither
produces an error.

The validator cannot catch this, because it runs at edit time and `ω` is a runtime property. So the
enforcement has to be somewhere else, which is what this item decides.

## Scope

### In scope

- Restating C5 in relative terms and deciding where it is enforced.
- A bound on `|ω| · r_max`, or sub-stepping for moving solids, or both.
- Diagnostics when the bound is exceeded.

### Out of scope

- General continuous collision detection. The engine's whole model is a swept trajectory against
  static geometry within a frame; making the *geometry* swept too is a much larger change, and the
  cheaper mitigations below are worth exhausting first.
- Changing `δ` or `r_min`'s edit-time values.

## Definition of done

Pick **one** of the two mitigations as primary, implement it, and document why:

### Option A — bound `|ω| · r_max`

Cap angular velocity so that the fastest-moving point of the surface cannot move more than `δ` in one
frame:

```
|ω| · r_max · Δτ  ≤  δ − maxParticleDisplacement
```

with `r_max` the greatest distance from the pivot to any control point — available from the same
control-point AABB [part-2/11](../part-2/11-broad-phase.md) uses.

- Cheap, checkable at edit time given a target frame rate, and predictable.
- Cost: it is a hard ceiling on how fast a big wheel can spin, and the ceiling gets lower as the wheel
  gets bigger — which is the opposite of what a level designer expects.

### Option B — sub-step moving solids

Advance a moving solid's transform and re-run affected particles' contact in `n` smaller steps within
one frame, with `n` derived from the same inequality.

- No design ceiling; a fast wheel just costs more.
- Cost: `n` is data-dependent, which is the unbounded-loop shape the design has otherwise avoided for
  [GPU reasons](../../docs/ideas/curve-solids/proposal.md#effect-on-gpu-offload-prospects). Cap `n`
  and fall back to clamping.

**Recommendation: A first, B only if A proves too restrictive in practice.** A is enforceable at edit
time, which keeps the runtime free of a data-dependent loop and keeps the failure visible to the
person who can fix it.

### Regardless of which

- A test that reproduces the tunnelling: a tight loop spinning fast enough to sweep past a nearly
  stationary particle in one frame. It must fail before the mitigation and pass after. Without this
  test the item is unfalsifiable.
- The bound is reported to the author — the [status line](../part-1/09-menu-status-line.md) at edit
  time if A, a logged warning at runtime if B's cap is hit.
- A particle in contact with a moving solid never ends up on the **wrong side** of it. Assert on the
  sign of `(particle − B(t)) · n̂` over a long run; a single-frame assertion misses the alternating
  snap.
- `docs/physics-and-collision.md` records the relative-motion form of C5 and the chosen enforcement.

## Implementation details

### The inequality

`maxParticleDisplacement` is not currently bounded anywhere — nothing caps particle speed. With
`GRAVITY = -12` and `AIR_RESISTANCE = 1`, terminal velocity is `12` world units per second, so at
60 Hz that is `.2` per frame; `Player.JUMP_SPEED` is `9` and `MOVE_SPEED` is `10`, so a diagonal jump
is comparable. Using terminal velocity as the bound is defensible and should be written down as such
— `.2` at 60 Hz, but **frame rate is not guaranteed**, and a frame spike is exactly when tunnelling
happens.

That argues for deriving the bound from a worst-case `Δτ` (say 1/30 s, or whatever the engine will
clamp to) rather than the nominal one. Consider clamping `Gdx.graphics.getDeltaTime()` in
`Main.logic()` as a separate, much simpler mitigation that helps every frame-rate-dependent behaviour
in the engine at once — it is arguably a better first move than either option above, and it is not
curve-specific.

### `r_max`

Greatest distance from the world pivot to any control point in the solid's `CurveTable` block.
Constant under rigid motion, so compute it once when the loop is committed and cache it on the
`CurveSolid` behind the same `shapeDirty` flag everything else uses.

### Diagnostics over silence

The through-line of this whole proposal is that invalid geometry fails *silently* — the orientation
filter inverts, the NaN is discarded by a comparison, the particle stops colliding with no error.
Tunnelling is the same class of failure. Whatever is built here, make sure the failure is
**loud**: an author who spins a wheel too fast should be told, not left to discover that the player
occasionally falls through it.
