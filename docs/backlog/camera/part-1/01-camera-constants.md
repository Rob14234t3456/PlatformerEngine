# C1-01 — `CameraConstants`

**Stage:** 0 · **Blocks:** [04](04-player-camera-wiring.md), [part-5/03](../part-5/03-confiner.md) ·
**Depends on:** nothing

## Context

Every tunable in this feature — stiffnesses, deadzone size, zoom limits, look-ahead distance, the
default vertical bias, the confiner size — needs one home. The codebase already has the pattern:
[`PhysicsConstants`](../../../../core/src/main/java/bob/platformer/engine/physics/PhysicsConstants.java)
is a Lombok `@Getter @AllArgsConstructor` enum of named floats, read as
`PhysicsConstants.GRAVITY.getValue()`.

Doing this first, as its own item, is what lets the rest of part-1 through part-5 be written in
parallel: an agent implementing damping does not have to negotiate with the agent implementing zoom
over where the numbers live or what they are called.

The values here are starting points, not commitments. They are expected to move during
[06](06-debug-readout.md) tuning.

## Scope

### In scope

- A new `CameraConstants` enum in `bob.platformer.engine.camera`.
- The full set of names below, including ones no code reads yet.

### Out of scope

- Any camera behaviour. Nothing consumes this enum in this item.
- Runtime mutability. These are compile-time constants; per-level and per-zone overrides arrive in
  [part-5](../part-5/) and layer on top rather than mutating these.
- Reading values from a config file.

## Definition of done

- `CameraConstants` exists with every constant listed below.
- `CameraConstantsTest` asserts the invariants that are not obvious from reading the numbers:
  `MIN_ZOOM < DEFAULT_ZOOM < MAX_ZOOM`, `ZOOM_STEP > 1`, every stiffness `> 0`, deadzone half-extents
  `> 0` and smaller than half the 12×8 world so the deadzone cannot exceed the screen at
  `DEFAULT_ZOOM`, and `CONFINER_WIDTH`/`CONFINER_HEIGHT` at least the world size at `MAX_ZOOM`.
- New package `bob.platformer.engine.camera` is documented in
  [architecture.md](../../../architecture.md)'s module map.

## Implementation details

```java
package bob.platformer.engine.camera;

@Getter
@AllArgsConstructor
public enum CameraConstants {
    FOLLOW_STIFFNESS(6f),
    ZOOM_STIFFNESS(8f),
    LOOK_STIFFNESS(10f),
    LOOK_AHEAD_STIFFNESS(3f),

    DEADZONE_HALF_WIDTH(1.2f),
    DEADZONE_HALF_HEIGHT(.9f),

    DEFAULT_ZOOM(1f),
    MIN_ZOOM(.5f),
    MAX_ZOOM(2.5f),
    ZOOM_STEP(1.25f),

    VERTICAL_BIAS(.75f),

    LOOK_AHEAD_DISTANCE(2f),
    LOOK_AHEAD_SPEED_REFERENCE(8f),
    VELOCITY_SMOOTHING(4f),

    FREE_LOOK_MAX_OFFSET(4f),
    FREE_LOOK_SENSITIVITY(1f),

    LANDING_SETTLE_STIFFNESS(12f),
    FALL_PAN_SPEED_THRESHOLD(10f),
    FALL_PAN_EXTRA_BIAS(1.5f),

    CONFINER_WIDTH(40f),
    CONFINER_HEIGHT(24f);

    private final float value;
}
```

Notes on the ones that are not self-explanatory:

- **Stiffnesses are per-second rates**, consumed only as `1 - exp(-stiffness * delta)`. Higher is
  snappier. They are not lerp fractions and must never be used as one — see
  [02](02-damping-utility.md).
- **`ZOOM_STEP` is multiplicative.** `1.25` gives eight discrete steps across the `.5 … 2.5` range,
  and multiplicative stepping means a step out and a step back in returns exactly to where it started,
  which additive stepping does not.
- **`VERTICAL_BIAS` is positive-is-up**, in world units, and is only the default; part-5 makes it a
  per-level and per-zone property.
- **`LOOK_AHEAD_SPEED_REFERENCE`** is the horizontal speed at which look-ahead reaches
  `LOOK_AHEAD_DISTANCE`; above it, look-ahead is clamped rather than growing.
- **The confiner defaults** are generous on purpose: a level with no authored bounds should feel
  unconstrained, not boxed in. They exist so the camera cannot run away to infinity if a level is
  malformed.

### Rejected alternative

A mutable `CameraSettings` value object injected into `PlayerCamera`. It is the more flexible design
and it is what this would become if the constants ever needed to differ per camera instance — but
there is exactly one camera, and matching `PhysicsConstants` keeps the two tuning surfaces of the
engine looking alike. Per-level variation is handled by the override cascade in part-5, which is a
better fit than mutating globals anyway.
