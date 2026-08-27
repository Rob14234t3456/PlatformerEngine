# C2-03 — Deadzone scales with zoom

**Stage:** 2 · **Blocks:** nothing · **Depends on:** [01](01-zoom-state.md)

## Context

[`Deadzone`](../part-1/03-deadzone.md) holds half-extents in world units, which is the right storage
choice — but it means that at `zoom = 2.5` the deadzone occupies a much smaller fraction of the
screen than at `zoom = .5`. Zoomed out, the player can wander a long way across the visible screen
before the camera reacts; zoomed in, the camera starts moving almost immediately.

Neither is wrong exactly, but they are inconsistent, and the inconsistency is felt precisely when the
player is using zoom to survey a level — the moment they most want a stable camera.

The fix is to keep the deadzone a fixed fraction of the *visible* area by scaling its world-unit
extents with the live zoom.

## Scope

### In scope

- Recomputing `deadzone.halfWidth` / `halfHeight` from `CameraConstants` and the live zoom each frame.

### Out of scope

- Changing `Deadzone` itself. It stays zoom-unaware; the camera rescales it. That separation is what
  keeps `DeadzoneTest` a pure geometry test.
- Making the scaling non-linear or configurable per level.

## Definition of done

- `PlayerCamera.update` sets the deadzone extents from
  `DEADZONE_HALF_WIDTH * zoom` and `DEADZONE_HALF_HEIGHT * zoom`, using the **live** zoom for this
  frame — i.e. after the zoom damper has run, per the ordering fixed in [01](01-zoom-state.md).
- `PlayerCameraZoomTest` pins:
  - At `zoom == 1` the extents equal the constants exactly, so existing part-1 behaviour is unchanged.
  - At `zoom == 2` the extents are doubled in world units.
  - The deadzone's fraction of the visible viewport width is the same at `MIN_ZOOM` and `MAX_ZOOM`,
    within an epsilon — this is the property the item exists for, and asserting it directly is better
    than asserting the multiplication.
  - A player standing still while the camera zooms out does not cause the camera to move. The deadzone
    grows around the stationary camera; the player was inside it and stays inside it.
  - A player standing at the deadzone edge while the camera zooms **in** does get followed, because
    the shrinking box leaves them outside it.

## Implementation details

```java
float zoom = camera.zoom;
deadzone.halfWidth = CameraConstants.DEADZONE_HALF_WIDTH.getValue() * zoom;
deadzone.halfHeight = CameraConstants.DEADZONE_HALF_HEIGHT.getValue() * zoom;
```

Scale by the camera's `zoom` rather than by `viewport.getWorldWidth()`. `ExtendViewport` grows its
world width on wide windows, so deriving from world width would make the deadzone depend on window
aspect ratio — the same movement would be followed on one monitor and ignored on another. Zoom is the
only factor that should affect it.

The last test above describes real behaviour worth being deliberate about: zooming in can drag the
camera, because the box shrinking past a stationary player is a genuine breach. That is correct and
desirable — zooming in should re-centre on the player. It is only worth noting so it is not
"fixed" later as a bug.

Do this in `update` every frame rather than in a zoom setter. The zoom value is continuously damped,
so the extents must track it continuously; recomputing only on a step would leave the box the wrong
size for the whole duration of the smoothing.

### Rejected alternative

Storing the deadzone as screen fractions and converting to world units at use time. It is the same
arithmetic with the conversion moved, but it makes `Deadzone` depend on the viewport and destroys its
standing as a pure, independently testable geometry type — which is what let it be written in parallel
with everything else in part-1.
