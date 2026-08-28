# C4-04 — Settle on landing

**Stage:** 4 · **Blocks:** nothing · **Depends on:** [03](03-vertical-rules.md)

## Context

[03](03-vertical-rules.md) holds the camera's height steady through a jump by enlarging the vertical
deadzone while airborne. That works, but it leaves a rough edge: at the moment the player lands on a
platform at a *different* height from where they took off, the deadzone shrinks back to its grounded
size, and the accumulated vertical discrepancy is suddenly outside the box.

The camera then drifts to the new height at `FOLLOW_STIFFNESS`, which is tuned for horizontal
following and is too slow here. The result is a long, floaty vertical slide after every height change
— the camera arriving several seconds after the player did.

The fix is to briefly raise the vertical stiffness on landing, so the camera resolves the height
change promptly and then returns to normal.

## Scope

### In scope

- Detecting the landing edge — the frame `Player.isGrounded()` goes from false to true.
- Applying `LANDING_SETTLE_STIFFNESS` to the vertical axis for a short decaying window after landing.
- The constants this item owns, `private static final float` on `PlayerCamera`:
  `LANDING_SETTLE_STIFFNESS = 12f` and `SETTLE_DECAY` (the decay rate of the post-landing window).

### Out of scope

- Any horizontal effect. Landing must not change horizontal following.
- Screen shake or impact effects. Explicitly dropped from this design.
- Special handling for landing at the *same* height, which needs none — there is no discrepancy to
  resolve, so a higher stiffness on an already-satisfied target does nothing.

## Definition of done

- `PlayerCamera` tracks `wasGrounded` and detects the rising edge.
- For a short window after landing, the vertical damping uses `LANDING_SETTLE_STIFFNESS` instead of
  `FOLLOW_STIFFNESS`; the window decays rather than ending abruptly.
- Horizontal damping is untouched throughout.
- `LandingSettleTest` pins:
  - Landing on a platform well below the take-off height brings the camera to the new height
    substantially faster than `FOLLOW_STIFFNESS` alone would. Assert against a computed reference, not
    a magic number — simulate the same scenario with the settle disabled and require the settled run
    to be closer at the same elapsed time.
  - Landing at the same height produces no visible vertical motion.
  - Horizontal camera position over a landing is identical with and without this feature.
  - The stiffness returns to `FOLLOW_STIFFNESS` once the window elapses.
  - Repeated rapid landings do not stack the effect into an ever-stiffer camera.
  - Frame-rate independence: the window is measured in seconds, not frames.

## Implementation details

### The two-axis damping split

Up to this point the position damp has been a single `Vector2` call. This item splits it:

```java
float verticalStiffness = MathUtils.lerp(
        FOLLOW_STIFFNESS,
        LANDING_SETTLE_STIFFNESS,
        settleWeight);

next.x = Damping.towards(position.x, target.x, FOLLOW_STIFFNESS, delta);
next.y = Damping.towards(position.y, target.y, verticalStiffness, delta);
```

Interpolating the stiffness by a decaying `settleWeight` rather than switching between two values
matters: a hard switch back to `FOLLOW_STIFFNESS` mid-motion is a visible change in camera speed. A
decaying weight makes the transition invisible.

```java
boolean grounded = Player.isGrounded();
if (grounded && !wasGrounded) {
    settleWeight = 1f;
}
wasGrounded = grounded;
settleWeight = Damping.towards(settleWeight, 0f, SETTLE_DECAY, delta);
```

Setting `settleWeight = 1f` rather than accumulating is what makes repeated landings safe — the effect
is idempotent per landing, which is the "no stacking" test above.

Both `LANDING_SETTLE_STIFFNESS` and `SETTLE_DECAY` are `private static final float` on `PlayerCamera`, introduced by this item — nothing outside the class reads them, and there is no shared constants class to hold them.

### Coyote time and the landing edge

`Player.isGrounded()` includes `GROUND_MEMORY_SECONDS` of coyote time, which means it does **not** go
false the instant the player leaves a platform. It does still go true exactly on landing, so the
rising edge is accurate. What coyote time does affect is short hops: a hop briefer than
`GROUND_MEMORY_SECONDS` never sets `wasGrounded` false, so it produces no settle event at all. That is
correct — such a hop cannot have produced a height discrepancy worth resolving.

### Rejected alternative

Snapping the camera's `y` to the target on landing. It is instant and correct in the sense of arriving
at the right place, but a hard vertical jump on every landing is far more jarring than a slow drift,
and it is the exact discontinuity the damping pipeline exists to avoid.
