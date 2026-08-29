# C4-02 — Horizontal look-ahead

**Stage:** 4 · **Blocks:** nothing · **Depends on:** [01](01-smoothed-velocity.md)

## Context

A camera centred on the player gives them equal sight in both directions, which is exactly wrong for a
platformer — the player is running one way and needs to see what is coming, not what they have already
cleared.

Look-ahead shifts the focus point in the direction of travel, proportionally to speed, so that running
right reveals more of the level to the right. It is the single largest improvement to how a follow
camera feels, and it is cheap: an offset on the focus point, damped, driven by the smoothed velocity
from [01](01-smoothed-velocity.md).

## Scope

### In scope

- A horizontal look-ahead offset, proportional to smoothed horizontal speed, reaching a settled lead
  of `LOOK_AHEAD_DISTANCE` at a full run.
- Damping the offset with `LOOK_AHEAD_STIFFNESS`.
- The three constants this item owns, `private static final float` on `PlayerCamera`:
  `LOOK_AHEAD_DISTANCE = 2f`, `LOOK_AHEAD_SPEED_REFERENCE = Player.MOVE_SPEED`,
  `LOOK_AHEAD_STIFFNESS = 3f`. The
  prefix stays on all three because this class also holds a distance and a reference speed and the
  bare names would be ambiguous. [05](05-anticipatory-fall-pan.md) reuses `LOOK_AHEAD_STIFFNESS` as a
  sibling constant on the same class.

### Out of scope

- Vertical look-ahead. Vertical is governed by bias and the specialised rules in
  [03](03-vertical-rules.md) and [05](05-anticipatory-fall-pan.md); a symmetric vertical look-ahead
  would fight both.
- Suppressing look-ahead in tight spaces or near level edges.

## Definition of done

- The focus point is offset horizontally by an amount that is zero at rest and proportional to speed up
  to `LOOK_AHEAD_SPEED_REFERENCE`, such that the camera *settles* `LOOK_AHEAD_DISTANCE` ahead of a
  player running flat out. The raw offset is larger than that, because it also has to cancel the
  deadzone slack and the standing damping lag — see
  [B-04](../../camera-bugs/04-camera-trails-player.md).
- The offset is damped, not applied directly.
- `LookAheadTest` pins:
  - At rest, the offset settles to zero and the camera matches part-1 behaviour.
  - Running right at `LOOK_AHEAD_SPEED_REFERENCE` settles the camera roughly `LOOK_AHEAD_DISTANCE`
    ahead of the player.
  - Running right at twice that speed settles in the same place, not double — the ratio clamp holds.
  - Running left settles the same distance behind, mirrored.
  - Running at half the reference speed settles at a smaller lead, so the response is still
    speed-dependent rather than an on/off switch.
  - A direction reversal moves the offset across smoothly; sampling every frame across the reversal,
    no single frame moves the camera more than a small threshold. This is the anti-seasickness
    assertion and is the reason the item depends on [01](01-smoothed-velocity.md).
  - Frame-rate independence.

## Implementation details

```java
float speedRatio = MathUtils.clamp(
        smoothedVelocity.x / LOOK_AHEAD_SPEED_REFERENCE, -1f, 1f);
float lagCompensation =
        deadzone.halfWidth + LOOK_AHEAD_SPEED_REFERENCE / FOLLOW_STIFFNESS;
lookAheadTarget = speedRatio * (LOOK_AHEAD_DISTANCE + lagCompensation);
lookAhead = Damping.towards(
        lookAhead, lookAheadTarget, LOOK_AHEAD_STIFFNESS, delta);
```

Two layers of smoothing are at work — the velocity is smoothed, and then the offset derived from it is
damped again. That is not redundant. The velocity smoothing removes noise from the *input*; the offset
damping controls how fast the camera is willing to swing even when the input is clean. Tuning them
separately is what makes it possible to have a camera that responds promptly to a genuine sustained
direction change while ignoring a stutter-step.

Clamping the ratio rather than the resulting distance keeps the mapping linear up to the reference
speed and flat after it. Clamping the distance afterwards is equivalent here but stops being so if the
mapping is ever made non-linear.

### Where it enters the pipeline

Look-ahead is added to the focus point alongside the free-look offset from
[part-3/01](../part-3/01-look-offset.md), before the deadzone:

Focus → + bias → + lookAhead → + lookOffset → deadzone → clamp → damp.

The two offsets compose additively and both are capped, so the worst case is
`LOOK_AHEAD_DISTANCE + lagCompensation + MAX_OFFSET` from the player — well inside what the confiner
will allow. There is no need to co-ordinate them.

Look-ahead interacts with the deadzone in a way worth understanding: at a steady run the offset is
constant, so the deadzone sees a focus point moving at the player's speed and simply follows it. The
deadzone only absorbs the *changes* in look-ahead, which softens the start of a run. That is desirable.

### Rejected alternative

Deriving look-ahead from the player's input direction rather than their velocity. It responds a frame
earlier, but it lies when the player is pushing into a wall or has just left the ground, and it gives
a binary offset that then has to be smoothed anyway — arriving at the same place with worse inputs.
