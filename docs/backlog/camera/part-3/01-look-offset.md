# C3-01 — Free-look offset state

**Stage:** 3 · **Blocks:** [02](02-rmb-binding.md) · **Depends on:**
[part-2/01](../part-2/01-zoom-state.md)

## Context

Free-look lets the player push the camera away from the player character to survey the level ahead —
the classic "look before you leap" affordance for a platformer with off-screen hazards.

The important design decision is that free-look is **an offset on the follow target, not a mode that
suspends following**. A mode that detaches the camera has to answer awkward questions: what happens if
the player dies while looking, what if they walk, what if a zone transition fires. An offset has no
such questions — the camera keeps following the player the whole time, just aimed somewhere else,
and letting go of the offset returns it by the same damping every other camera motion uses.

This item is the state and the maths, with no input attached, so it can be tested exhaustively before
being bound to a mouse button whose behaviour is awkward to simulate.

## Scope

### In scope

- A `lookOffset` `Vector2` on `PlayerCamera`, applied to the focus point.
- The free-look constants, `private static final float` on `PlayerCamera` (nothing outside reads
  them): `MAX_OFFSET = 4f`, `SENSITIVITY = 1f`, `LOOK_STIFFNESS = 10f`.
- `addLookOffset(dx, dy)` with a radial cap, and `releaseLook()`.
- Damping the offset toward its target in both directions.

### Out of scope

- Mouse input and the button binding — [02](02-rmb-binding.md).
- Free-look affecting zoom.
- Free-look moving the deadzone. The offset shifts the focus point; the deadzone stays centred on the
  camera and behaves exactly as before.

## Definition of done

- `PlayerCamera` holds `lookOffset` and `lookOffsetTarget`, both damped with `LOOK_STIFFNESS`.
- The offset is added to the focus point **before** the deadzone solve, so a look is a deliberate
  breach of the deadzone rather than something the deadzone can swallow.
- The offset magnitude is clamped to `MAX_OFFSET` **radially**, not per-axis.
- `snapToTarget()` does **not** clear the offset — see [02](02-rmb-binding.md) for why.
- `FreeLookTest` pins:
  - With a zero offset the camera behaves identically to part-1. Assert this against the same
    scenario `PlayerCameraTest` uses; free-look must be free when unused.
  - `addLookOffset` far past the cap clamps the magnitude to `MAX_OFFSET` and **preserves
    the direction** — a diagonal push must not be clamped into a square corner.
  - The camera converges to roughly the player position plus bias plus the offset.
  - `releaseLook()` followed by enough simulated time returns the camera to the un-offset position.
  - The return is damped, not instant: one short step after release leaves the camera partway.
  - Frame-rate independence of the return.
  - No allocation in the offset path.

## Implementation details

### Radial clamping

```java
public void addLookOffset(float dx, float dy) {
    lookOffsetTarget.add(dx, dy).limit(MAX_OFFSET);
}
```

`Vector2.limit` scales the vector down to the maximum length while preserving direction, and does
nothing if it is already shorter. Per-axis clamping would let a diagonal look reach
`sqrt(2) * MAX_OFFSET` from the player and would make the reachable region a square, so the maximum
look distance would depend on direction. Radial is both simpler and correct.

### Damping both ways

The offset is damped toward `lookOffsetTarget` every frame:

```java
Damping.towards(lookOffset, lookOffsetTarget, LOOK_STIFFNESS, delta);
```

`releaseLook()` is just `lookOffsetTarget.setZero()`. That is the whole return-to-player behaviour —
no separate release path, no state flag, no special casing. It is the reason the offset is stored as
target-plus-current rather than as a single value driven directly by the mouse.

### Where it enters the pipeline

Focus → **+ bias** → **+ lookOffset** → deadzone → clamp → damp. Adding the offset before the deadzone
means the deadzone does not cancel small looks. Adding it after the bounds clamp would let free-look
push the camera outside the level, which [part-5/03](../part-5/03-confiner.md) is there to prevent —
so it must go before.

Because the offset participates in the focus point, it is also subject to the confiner. Looking toward
a level edge therefore stops at the edge rather than revealing empty space, which is the desired
behaviour and comes for free from this ordering.

### Rejected alternative

A free-look *mode* that stops following the player and moves the camera directly, restoring on
release. Beyond the edge cases listed above, it makes the camera's position no longer a function of
the player's, which breaks the "clamp the target, then damp" ordering that keeps the whole pipeline
jitter-free at bounds.
