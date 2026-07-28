# P3-03 — Surface-frame contact resolve

**Approval:** required · **Depends on:** [02](02-transform-changed-sync.md),
[part-2/10](../part-2/10-contact-advection.md) · **Blocks:**
[04](04-moving-solid-stability.md)

## Context

This is where a moving curve stops being a moving picture and starts doing work on the particle.

**Translation is already free.** A curve contact is `(row, t)`, and `t` is a parameter in the curve's
*own* frame, not a world position. So translating a `CurveSolid` requires nothing at all:
re-evaluate `B(t)` against the moved control points and the particle is exactly where it should be,
still exactly on the surface. No translate-the-player hack, no accumulated drift, correct for any
number of particles for free. That falls out of
[part-2/10](../part-2/10-contact-advection.md) with no extra code, and it is strictly better than the
polygon case, where contact is a world-space point on a world-space edge and carrying the particle
means explicitly adding the platform's displacement.

**Rotation is the interesting case** — a spinning wheel, a rotating halfpipe — because the surface
has a velocity that *varies along it*:

```
v_surface(t) = v_translation + ω × (B(t) − pivot)
```

## Scope

### In scope

- The relative-frame formulation, applied to contact advection.
- Detachment carrying the surface velocity.
- Friction as the momentum-transfer mechanism.

### Out of scope

- Stability under fast rotation — [04](04-moving-solid-stability.md). Build the correct formulation
  first; bound it second.
- Applying the same formulation to polygon edges. It would work — an edge's contact point has a
  surface velocity too, and this is the clean fix for the
  [01](01-delta-scaled-solid-motion.md) carry — but doing both at once makes a curve regression
  indistinguishable from a polygon regression. Follow-up.
- Reaction forces on the solid. The particle has no mass and the solid is kinematic; a particle never
  slows a wheel down.

## Definition of done

The formulation — do **all** contact work in the surface's frame:

```
v_rel = v_particle − v_surface(t)            relative velocity at the contact point
        ... advect t, apply friction, test detachment, all on v_rel ...
v_particle ← v_rel' + v_surface(t')          back to the world frame
```

- Static, translating, and rotating curves are **one code path**, with the static case falling out as
  `v_surface = 0`. Assert that: the existing static tests from
  [part-2/10](../part-2/10-contact-advection.md) must pass unchanged through the new code, with no
  special-casing on `ω == 0`.
- A particle resting on a **translating** curve is carried exactly, with no drift over hundreds of
  frames, and with no code that translates the particle explicitly.
- A particle resting on a **rotating** curve is carried around with it, and its world velocity
  matches `v_surface` at its contact parameter when it is not sliding relative to the surface.
- **Detachment carries the surface velocity.** Leaving a spinning surface flings you off it — that is
  the behaviour you want, and it falls out of the frame change for free rather than needing a special
  case. Test that a particle detaching from a fast wheel leaves with roughly the wheel's tangential
  speed at that point.
- The detach condition is evaluated on `v_rel`, not `v_particle`. A particle moving *with* a rotating
  surface has `v_rel ≈ 0` and must not detach regardless of how fast the surface is moving; getting
  this backwards makes a spinning wheel unstandable.
- Friction acts on `v_rel`. Test a particle dropped onto a spinning wheel: it should be accelerated up
  to the wheel's surface speed over several frames, at a rate set by friction. With
  `DEFAULT_FRICTION = .005f` that will be slow — which is the point of the next paragraph.

## Implementation details

### Friction becomes load-bearing

On a static surface, friction is a small speed loss. On a rotating one it is **the mechanism by which
the surface transfers momentum**, so its value stops being cosmetic and starts determining whether
the wheel grips or slips. That is a gameplay-tuning surface, not a bug, but it is new — and
`DEFAULT_FRICTION = .005f` was chosen when friction only ever subtracted.

This item should therefore also make friction **per-solid authorable**, or at minimum expose a second
constant for curve solids. It is currently `private static final` on `Solid` with no setter, and
`CurveSolid` mirrors that. Without it, every rotating surface in the game grips identically and
almost not at all.

### `ω × r` in 2D

The cross product of a scalar `ω` with a 2D vector `r`:

```java
// omega x r  =  (-omega * r.y, omega * r.x)
float vsx = velocity.x - angularVelocity * (px - pivotWorldY_relative_y);
```

Write it out with a comment; the sign is the thing that gets flipped, and a flipped sign gives a
wheel that carries you backwards — visually plausible enough to survive review.

The pivot must be in **world** space here (base pivot transformed by rotation and position), while
[02](02-transform-changed-sync.md) stores it in base space. Convert once per solid per frame, not per
contact.

### Where `v_surface` is evaluated

At `B(t)` — the particle's actual contact point — **not** at the solid's origin or the pivot. That is
the entire content of "the surface velocity varies from point to point", and evaluating it anywhere
else reduces rotation to a strange kind of translation.

Note it must be evaluated at `t` for the incoming conversion and at `t'` for the outgoing one, as
written in the formulation above. Using `t` for both is a subtle error that shows up as a slow
tangential drift on a rotating surface — the same class of bug as the first-order advection drift, and
easy to misattribute to it.

### It also fixes the polygon hack

The same formulation applies to an edge contact, which is what makes it the principled replacement
for `Solid.logic()`'s reach into `Player`. [01](01-delta-scaled-solid-motion.md) deliberately writes
`surfaceVelocityAt(...)` as a method returning `v_translation` so that this item widens a body rather
than restructuring callers. Widen it here; migrate the polygon path in a follow-up.
