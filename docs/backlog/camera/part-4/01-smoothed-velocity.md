# C4-01 — Smoothed player velocity

**Stage:** 4 · **Blocks:** [02](02-look-ahead.md), [05](05-anticipatory-fall-pan.md) ·
**Depends on:** [part-1/04](../part-1/04-player-camera-wiring.md)

## Context

Look-ahead aims the camera in the direction the player is travelling. The obvious input is
`Player.getVx()` — and the obvious input is wrong. Raw velocity in this engine is noisy on exactly the
frames that matter: it flips sign the instant the player changes direction, it collapses to zero on a
one-frame collision with a wall, and it is stepped by `PhysicsWorld` at a rate the camera does not
control.

Feeding that straight into look-ahead makes the camera snap back and forth during ordinary
direction-changing platforming — the classic "seasick camera".

The fix is a smoothed velocity signal that the camera owns. It is small, it is pure, and two separate
part-4 items need it, so it is worth extracting first.

## Scope

### In scope

- A `smoothedVelocity` `Vector2` on `PlayerCamera`, damped toward the player's live velocity.
- `private static final float VELOCITY_SMOOTHING = 4f` on `PlayerCamera` — read only here.
- Updating it once per frame at the top of `update(delta)`.
- An accessor so [05](05-anticipatory-fall-pan.md) can read the smoothed vertical component.

### Out of scope

- Anything that consumes it. This item leaves the camera's behaviour **unchanged** — the value is
  computed and stored, and nothing reads it yet. That is deliberate: it lands with no visible risk and
  unblocks two items that can then proceed in parallel.
- Smoothing the player's actual physics velocity. `Player` is untouched.

## Definition of done

- `PlayerCamera.update` damps `smoothedVelocity` toward `(Player.getVx(), Player.getVy())` using
  `VELOCITY_SMOOTHING`.
- Camera position output is byte-for-byte identical to before this item — assert this by running the
  existing `PlayerCameraTest` unchanged.
- `SmoothedVelocityTest` pins:
  - Constant player velocity converges the smoothed value to it.
  - A sign flip in the raw velocity moves the smoothed value through zero gradually rather than
    jumping — the specific behaviour the item exists for. Assert that one frame after a flip from
    `+8` to `-8`, the smoothed value is still positive.
  - A one-frame spike to zero (a wall hit) barely moves the smoothed value.
  - Frame-rate independence.
  - With no player instance, the smoothed velocity is left alone rather than being driven toward zero
    by a phantom read.

## Implementation details

```java
if (Player.hasInstance()) {
    rawVelocity.set(Player.getVx(), Player.getVy());
    Damping.towards(
            smoothedVelocity, rawVelocity,
            VELOCITY_SMOOTHING, delta);
}
```

`rawVelocity` is a reused field, not a fresh `Vector2` — this runs every frame.

`VELOCITY_SMOOTHING` is deliberately low (`4f`) relative to `FOLLOW_STIFFNESS` (`6f`). The smoothed
velocity must be *lazier* than the camera follow, or the look-ahead it drives would react faster than
the camera can move and the two would fight. If look-ahead ends up feeling sluggish during tuning, the
first knob to reach for is `LOOK_AHEAD_STIFFNESS`, not this one.

Place this at the very top of `update`, before the focus computation, so consumers within the same
frame see this frame's value.

The "no player instance" rule matters more than it looks: the camera survives level loads and player
death, and decaying the smoothed velocity to zero during those gaps would produce a lurch on respawn
as look-ahead rebuilt from nothing.

### Rejected alternative

A fixed-size ring buffer averaging the last N frames of velocity. It gives a similar signal but its
behaviour depends on frame rate (N frames is a different duration at 60 vs 240 fps), it allocates, and
it cannot reuse `Damping`.
