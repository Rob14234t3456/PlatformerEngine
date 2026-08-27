# C4-03 — Vertical follow rules

**Stage:** 4 · **Blocks:** [04](04-landing-settle.md), [part-5/02](../part-5/02-vertical-bias-property.md) ·
**Depends on:** [part-1/04](../part-1/04-player-camera-wiring.md)

## Context

Vertical camera motion in a platformer is not symmetric with horizontal, because jumping is not
symmetric with running. A player jumps constantly, and a camera that follows every jump faithfully
bobs up and down for the entire game. But a player who *falls* off a ledge genuinely needs to see
what is below them.

The standard resolution is to treat vertical motion differently depending on whether the player is
grounded. Airborne vertical movement is largely ignored — the camera holds its height while the player
arcs through a jump — and vertical movement is tracked when the player is on the ground, where it
represents real progress through the level rather than a jump arc.

This item introduces the grounded/airborne split and the vertical bias that
[part-5/02](../part-5/02-vertical-bias-property.md) later makes per-level.

## Scope

### In scope

- A taller effective deadzone while airborne, so ordinary jumps do not move the camera vertically.
- Applying `VERTICAL_BIAS` to the focus point, so the player sits slightly below centre and more of
  the level above is visible.
- Using `Player.isGrounded()` — which already includes `GROUND_MEMORY_SECONDS` coyote time — as the
  grounded test.

### Out of scope

- The settle-on-landing behaviour — [04](04-landing-settle.md).
- Fast-fall panning — [05](05-anticipatory-fall-pan.md).
- Making the bias configurable per level or per zone — that is part-5's cascade, which lands on top of
  the constant introduced here.

## Definition of done

- While `Player.isGrounded()` is false, the vertical deadzone half-height is multiplied by an
  airborne factor so that a normal jump stays inside it.
- `VERTICAL_BIAS` shifts the focus point **up** by that many world units, placing the player below
  the screen centre.
- Reading the bias goes through a single accessor, not the enum directly, so
  [part-5/02](../part-5/02-vertical-bias-property.md) has one place to override.
- `VerticalFollowTest` pins:
  - A grounded player walking up a staircase of solids is followed vertically.
  - A player jumping straight up and landing in place leaves the camera's `y` unchanged, within an
    epsilon, across the whole arc. This is the item's central assertion.
  - A player falling far enough to leave even the enlarged airborne deadzone **is** followed — the
    airborne box is taller, not infinite.
  - With the bias applied, a settled camera sits `VERTICAL_BIAS` above the player, so the player
    appears below centre.
  - The bias does not affect horizontal behaviour at all.
  - Landing restores the grounded deadzone height.

## Implementation details

### The airborne deadzone

```java
float verticalScale = Player.isGrounded() ? 1f : AIRBORNE_DEADZONE_SCALE;
deadzone.halfHeight = CameraConstants.DEADZONE_HALF_HEIGHT.getValue() * zoom * verticalScale;
```

This composes with [part-2/03](../part-2/03-deadzone-scales-with-zoom.md)'s zoom scaling by
multiplication, so the two items do not conflict — whichever lands second just adds its factor. If
both are present, apply zoom first and the airborne scale second, as written above.

`AIRBORNE_DEADZONE_SCALE` belongs in `CameraConstants` and is added by this item. Size it against the
player's actual jump height rather than picking a round number: it needs to be tall enough that the
apex of a full jump stays inside the box. Derive that from `PhysicsConstants` at tuning time and write
the resulting value in, rather than computing it at runtime — the camera should not depend on the
physics tuning constants.

Note that the *enlarged* box means the camera holds still during a jump but does not fight a fall:
a fall exceeding the box height is followed normally, which is exactly the asymmetry wanted.

### Coyote time is a feature here

`Player.isGrounded()` stays true for `GROUND_MEMORY_SECONDS` after leaving the ground. For the camera
this is a bonus rather than an inaccuracy — it means running off a small ledge does not instantly
switch the camera into airborne mode and re-freeze its vertical tracking mid-stride.

### The bias accessor

```java
protected float verticalBias() {
    return CameraConstants.VERTICAL_BIAS.getValue();
}
```

A method rather than an inline read, because [part-5/02](../part-5/02-vertical-bias-property.md)
replaces its body with the level-property cascade and
[part-5/05](../part-5/05-zone-overrides.md) extends it with the zone override. Having the seam here
means neither of those items has to touch the focus computation.

Positive bias moves the camera **up**, showing more above the player. That is the right default for a
platformer where the threat is usually a jump target rather than a pit — and it is exactly the default
the user asked to be able to change per level, which part-5 delivers.

### Rejected alternative

Snapping the camera's `y` to the last grounded height and holding it there until landing. It removes
jump bob completely, but it produces a hard discontinuity when the player lands somewhere new, and it
breaks down entirely on levels with long airborne sections.
