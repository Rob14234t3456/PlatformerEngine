# C2-01 — Zoom state and smoothing

**Stage:** 2 · **Blocks:** [02](02-keyboard-zoom.md), [03](03-deadzone-scales-with-zoom.md),
[part-3/01](../part-3/01-look-offset.md), [part-5/05](../part-5/05-zone-overrides.md) ·
**Depends on:** [part-1/04](../part-1/04-player-camera-wiring.md)

## Context

Zoom needs the same treatment as position: a *target* the game sets, and a *current* value that eases
toward it, so that a discrete zoom step reads as a smooth push rather than a jump.

Separating the state machine from the input that drives it is what makes this part parallelisable —
[02](02-keyboard-zoom.md) and [04](04-mouse-wheel-zoom.md) become thin bindings onto an already-tested
core, and [part-5/05](../part-5/05-zone-overrides.md) becomes a second writer to the same target with
no new smoothing logic of its own.

## Scope

### In scope

- `zoomTarget` state on `PlayerCamera`, clamped to `[MIN_ZOOM, MAX_ZOOM]`.
- The zoom constants, declared `private static final float` on `PlayerCamera` (they are read only
  here): `DEFAULT_ZOOM = 1f`, `MIN_ZOOM = .5f`, `MAX_ZOOM = 2.5f`, `ZOOM_STEP = 1.25f`,
  `ZOOM_STIFFNESS = 8f`.
- Multiplicative stepping (`stepZoom(int steps)`) and direct setting (`setZoomTarget(float)`).
- Per-frame smoothing of the live `camera.zoom` toward the target, written into the existing update
  pipeline.

### Out of scope

- Any input binding. Nothing calls `stepZoom` in this item; that is [02](02-keyboard-zoom.md).
- Rescaling the deadzone — [03](03-deadzone-scales-with-zoom.md).
- Zoom-to-fit, and zone-driven zoom — [part-5/05](../part-5/05-zone-overrides.md).

## Definition of done

- `PlayerCamera` exposes `stepZoom(int)`, `setZoomTarget(float)`, `getZoom()`, `getZoomTarget()`.
- `update(delta)` damps `((OrthographicCamera) camera).zoom` toward the target using
  `ZOOM_STIFFNESS`, before the position pipeline runs.
- `snapToTarget()` also snaps zoom, with no easing.
- `PlayerCameraZoomTest` pins:
  - `stepZoom(+1)` then `stepZoom(-1)` returns the target to **exactly** its starting value. This is
    the property multiplicative stepping exists for and it must be an exact float equality assertion,
    not an epsilon one — see the note below.
  - Stepping repeatedly out clamps at `MAX_ZOOM` and stepping repeatedly in clamps at `MIN_ZOOM`, with
    no drift past the bound and no accumulated error once it returns from the clamp.
  - `setZoomTarget` outside the range clamps.
  - Zoom converges toward the target over simulated time and does not overshoot.
  - Frame-rate independence: 60 steps of `1/60f` versus 240 of `1/240f` land within `1e-4`.
  - Zoom smoothing runs even when the player is not moving.

## Implementation details

### Stepping

```java
public void stepZoom(int steps) {
    float factor = (float) Math.pow(ZOOM_STEP, steps);
    setZoomTarget(zoomTarget * factor);
}

public void setZoomTarget(float value) {
    zoomTarget = MathUtils.clamp(
            value, MIN_ZOOM, MAX_ZOOM);
}
```

Multiplicative rather than additive stepping matters for two reasons. Perceptually, zoom is
logarithmic — a fixed additive step is a large change when zoomed in and an imperceptible one when
zoomed out. Mechanically, `z * s / s == z` holds far more reliably in float than `z + s - s == z`
accumulates cleanly, which is what makes the round-trip test above a fair assertion.

The exact-equality round-trip test is worth defending: `Math.pow(s, 1)` and `Math.pow(s, -1)` are not
exact reciprocals in general, so if the test fails, the fix is to make small steps use direct
multiplication and division by `ZOOM_STEP` rather than to weaken the assertion into an epsilon
comparison. A zoom that drifts a little on every in-out pair ends up visibly wrong after a minute of
play.

### Where smoothing goes in the pipeline

Zoom is damped **first**, before the focus and deadzone work:

```java
OrthographicCamera camera = (OrthographicCamera) viewport.getCamera();
camera.zoom = Damping.towards(camera.zoom, zoomTarget, ZOOM_STIFFNESS, delta);
```

Before, not after, because [03](03-deadzone-scales-with-zoom.md) derives the deadzone extents from the
live zoom, and [part-5/03](../part-5/03-confiner.md) derives the bounds clamp from the visible
half-extents, which depend on zoom. Both want this frame's zoom, not last frame's.

The cast to `OrthographicCamera` is safe — `ExtendViewport` constructs one — but do it once in the
constructor and hold the typed reference rather than casting every frame.

### Rejected alternative

Storing zoom as a continuous float that input drives directly, with no discrete steps. It gives
smoother wheel behaviour but makes keyboard zoom awkward (how long is a keypress?) and gives no
canonical set of zoom levels for zones to snap to. Discrete target plus continuous smoothing gets both.
