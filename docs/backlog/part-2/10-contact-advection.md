# P2-10 — Parameter-space contact advection and detachment

**Stage:** 3 · **Depends on:** [09](09-curve-sweep.md)

## Context

**This is the item that actually produces the feature.** Everything before it is geometry and
plumbing; the gameplay goal — a surface the player can *ride*, where velocity is continuously rotated
by the surface tangent, speed is preserved modulo friction, and leaving at the right moment converts
horizontal speed into height — lives here.

Today's resolve is: snap to the hit point, `parallelize` the frame's displacement onto the edge
direction, scale by `(1 − friction)`, then advance `x += vx·delta`. On a straight edge that keeps the
particle on the surface. **On a curve it does not** — it advances along the straight tangent line, so
the particle flies off a convex arc and sinks into a concave one, every frame. Re-running the sweep
catches the concave case as another collision, but the result is chattering, not sliding.

The fix is to resolve **in the curve's own parameter space** while in contact.

## Scope

### In scope

- Contact advection: advance `t` by arc length instead of advancing position by velocity.
- Roll-over across segment joins via `nextRow`.
- The detachment condition.
- `Float.isFinite` guards on the resolve outputs.
- A grounded/airborne split in `PhysicsSystem.step`.

### Out of scope

- Moving curve solids — [part-3](../part-3/), approval open. Build this for a **static** surface; the
  relative-frame generalisation is that part's job and is a clean widening of this formulation, not a
  rewrite.
- Exact arc-length reparameterisation. First-order is the deliverable; see below for when to upgrade.
- Sub-stepping.

## Definition of done

### Advection

Given contact at `(row, t)` and tangential speed `s = v·T̂`:

```
Δt = s · Δτ / |B'(t)|        (arc length ds = |B'(t)| dt)
t' = t + Δt                  (roll into nextRow / prevRow when t' leaves [0,1])
position ← B(t')
velocity ← T̂(t') · (|v| · (1 - friction))
```

- A particle placed on a curve with a tangential velocity stays **exactly on the surface** — assert
  the distance from the curve stays below a tight tolerance over hundreds of steps, not just one.
  Drift is the failure mode and it only shows up over time.
- Velocity is rotated to follow the tangent as `t` advances. This *is* the momentum-redirection
  mechanic, falling out of the representation rather than being bolted on. Assert that a particle
  entering a valley at speed `v` exits the other side at approximately `v` (modulo friction) with a
  mirrored direction — the energy-conservation test.
- `t'` leaving `[0, 1]` rolls into `nextRow` (or the previous row for negative motion) **carrying the
  remainder**, not clamping. Test a particle traversing a full closed loop and returning to its
  starting segment.
- A particle sliding across a `G⁰`-but-not-`G¹` joint (a deliberate corner) does not teleport and
  does not lose contact.

### Detachment

On a convex arc the particle should leave when the surface can no longer supply the centripetal
acceleration. The surface only pushes outward, so contact requires `N ≥ 0`:

```
detach when   v² / r  >  -(g · n̂)        where r = 1/κ(t) is the radius of curvature
```

- With `GRAVITY = -12` and a particle at the top of a hill (`n̂ ≈ (0,1)`), that is `v² / r > 12`.
  Test both sides: fast over a tight crest launches; slow over a broad one stays glued.
- On detachment the particle enters free flight with its current velocity — no impulse, no snap.
- `κ(t) = |B'×B''| / |B'|³` is a few flops from values already in hand (and reduces to
  `const/|B'(t)|³` for a quadratic), so this runs every frame while grounded and costs nothing.
- A concave arc never detaches by this condition — assert it, because a sign error here produces a
  particle that leaves the inside of a halfpipe, which is the most visible possible bug.

### Guards

- Every write to particle position and velocity passes `Float.isFinite`. If a NaN would be written,
  clear the contact and leave the particle where it was. The reason this is worth doing even with a
  perfect validator: `fraction < bestFraction` is **false** for NaN, so a NaN candidate is silently
  discarded; and if a NaN reaches position or velocity, every subsequent comparison also fails and
  the particle stops colliding with anything, **permanently, with no error**. Curves make NaN much
  easier to produce than straight edges do — degenerate root solves, zero tangents, division by
  `|B'|`.

## Implementation details

### Where it goes in `step`

```mermaid
flowchart TD
    A[integrate gravity + air resistance] --> B{in contact?}
    B -->|no| C[sweep trajectory vs EdgeTable + CurveTable]
    C --> D{hit?}
    D -->|no| E[free flight: advance by velocity]
    D -->|yes| F[snap to hit, set contact row + t]
    B -->|yes| G[advance t in parameter space by arc length]
    G --> H{detach condition<br/>v squared over r exceeds g dot n?}
    H -->|yes| E
    H -->|no| I{t left segment range?}
    I -->|yes| J[roll into nextRow, carry remainder]
    I -->|no| K[write position from B of t, velocity along tangent]
    J --> K
    F --> K
```

This introduces the first **branch on particle state** in `step`. Grounded lanes (advect `t`) and
airborne lanes (full sweep) do different work. With one particle that is irrelevant; the natural
split if it ever matters is to keep contact advection on the CPU and offload only the broad sweep,
which is where all the `P × E` work is anyway.

### Edge contact is unchanged

A particle in contact with an *edge* keeps today's resolve. Do not unify the two paths in this item —
the edge path is pinned by existing tests
(`ParticleTest.stepLandsOnAFlatSolidAndSnapsToTheIntersectionPoint` and friends) and changing it here
would make a regression in the curve work indistinguishable from a regression in the polygon work.
Unifying is a reasonable follow-up once both are stable, and is what
[part-3/01](../part-3/01-delta-scaled-solid-motion.md) would want anyway.

### `Player` interaction

`Player.moveLeftAlongSolid`/`moveRightAlongSolid` do
`getContactEdge().getNormal().rotate90(1)` to get a surface direction, and `jump()` does
`getContactEdge().getNormal().nor().scl(JUMP_SPEED)`. Both go through the widened `Contact`
abstraction from [08](08-curve-table-and-bake.md), which yields a normal from either an edge row or a
`(curve row, t)` pair. Verify jumping off a curve produces a normal-aligned impulse at the actual
contact parameter, not at a segment endpoint.

### First-order, and when to upgrade

`Δt = s·Δτ/|B'(t)|` is a first-order arc-length reparameterisation, so it accumulates drift
proportional to how much `|B'|` varies across the step. [C6](04-curve-validator.md)'s `r_min` is what
bounds that. If drift shows up in the long-traverse test:

- With **quadratic** segments the arc length `s(t)` is closed-form, so the first-order step upgrades
  to an exact one for the price of a small root-find on a monotone function, which removes the
  accumulated drift entirely. Another entry on the quadratic side of
  [08](08-curve-table-and-bake.md)'s ledger, and a reason to make that measurement before assuming
  first-order is good enough.
- With cubics, arc length needs numerical quadrature and the honest upgrade is a smaller substep.

Do not build the exact version speculatively. Write the drift test first and let it decide.
