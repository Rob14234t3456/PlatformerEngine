# C4-05 — Anticipatory pan on a fast fall

**Stage:** 4 · **Blocks:** nothing · **Depends on:** [01](01-smoothed-velocity.md)

## Context

[03](03-vertical-rules.md) deliberately makes the camera ignore vertical motion while airborne, which
is right for jumps and wrong for one important case: a long fall.

A player dropping down a shaft at terminal velocity is heading somewhere they cannot see. The
enlarged airborne deadzone eventually gives way and the camera follows, but it follows from *behind* —
the player is at the bottom edge of the screen for the whole descent, with the landing zone off-screen
until they are nearly in it. That is where blind deaths come from.

The fix is to detect a sustained fast fall and shift the focus point *downward*, so the camera leads
the player into the drop instead of trailing them.

## Scope

### In scope

- Detecting a sustained downward velocity past `FALL_PAN_SPEED_THRESHOLD`, from the smoothed velocity.
- Shifting the focus point down by up to `FALL_PAN_EXTRA_BIAS`, ramped in and out smoothly.
- The two constants this item owns, `private static final float` on `PlayerCamera`:
  `FALL_PAN_SPEED_THRESHOLD = 10f` and `FALL_PAN_EXTRA_BIAS = 1.5f`. The ramp reuses
  `LOOK_AHEAD_STIFFNESS`, already declared on `PlayerCamera` by [02](02-look-ahead.md).

### Out of scope

- Upward anticipation on a rising jump. Jumps are short and self-resolving; panning up on every jump
  reintroduces exactly the bob that [03](03-vertical-rules.md) removes.
- Changing zoom during a fall.

## Definition of done

- Falling faster than `FALL_PAN_SPEED_THRESHOLD` for a sustained period ramps an additional downward
  offset up to `FALL_PAN_EXTRA_BIAS`.
- The offset composes with the vertical bias from [03](03-vertical-rules.md) by subtraction — it
  reduces and then reverses the upward bias — rather than being a separate special case in the focus
  computation.
- The offset is damped in **and** out, so landing does not snap the camera.
- `FallPanTest` pins:
  - An ordinary jump arc, whose peak downward speed is below the threshold, produces no offset at all.
    This is the item's key negative test — the feature must be invisible during normal play.
  - A sustained fall past the threshold ramps the offset to `FALL_PAN_EXTRA_BIAS`.
  - Falling much faster than the threshold does not exceed `FALL_PAN_EXTRA_BIAS`.
  - Landing decays the offset back to zero smoothly, over more than one frame.
  - The offset is purely vertical — horizontal position across a fall is unaffected.
  - Frame-rate independence of both ramps.
  - Interaction with [04](04-landing-settle.md), if present: landing from a panned fall settles once,
    without oscillating between the decaying pan and the settle stiffness.

## Implementation details

```java
float fallSpeed = -smoothedVelocity.y;
float fallRatio = MathUtils.clamp(
        (fallSpeed - FALL_PAN_SPEED_THRESHOLD)
                / FALL_PAN_SPEED_THRESHOLD,
        0f, 1f);
fallPan = Damping.towards(
        fallPan,
        fallRatio * FALL_PAN_EXTRA_BIAS,
        LOOK_AHEAD_STIFFNESS,
        delta);
```

Reading from `smoothedVelocity` rather than `Player.getVy()` is what makes the negative test above
pass reliably. Raw vertical velocity briefly exceeds the threshold at the tail of many ordinary jumps;
the smoothed value only crosses it when the fall is genuinely sustained, which is exactly the
distinction this feature needs. This is why the item depends on [01](01-smoothed-velocity.md) rather
than reading the player directly.

Ramping from the threshold to twice the threshold, rather than switching on at the threshold, avoids a
visible pop for a player hovering right at the boundary — a common state on medium drops.

### Composing with the bias

```java
focus.y = Player.getY() + verticalBias() - fallPan;
```

Subtracting from the existing bias, rather than adding an independent term, means a strong fall pan
can carry the focus point below the player, which is the intent — during a fast fall the player should
be near the *top* of the screen. It also means there is exactly one expression governing the focus
point's `y`, which keeps [part-5/02](../part-5/02-vertical-bias-property.md)'s cascade the only place
bias is decided.

### Rejected alternative

Zooming out during a fast fall instead of panning. It reveals the landing zone too, and it is a common
technique, but it fights the player's own zoom control from part-2 and would need the
override/uphold arbitration that [part-5/05](../part-5/05-zone-overrides.md) builds for zones. Panning
needs none of that.
