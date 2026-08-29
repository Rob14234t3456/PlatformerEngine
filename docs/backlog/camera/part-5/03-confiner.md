# C5-03 — Confiner: clamp the camera to level bounds

**Stage:** 5 · **Blocks:** nothing ·
**Depends on:** [part-1/04](../part-1/04-player-camera-wiring.md)

## Context

Nothing currently stops the camera from showing the void beyond the level. Walk the player to the left
edge of a level and the camera happily follows, filling half the screen with empty background.

A confiner is a rectangle the camera's *view* must stay inside. The camera follows the player normally
until doing so would push the view past the rectangle's edge, at which point that axis stops.

[part-1/04](../part-1/04-player-camera-wiring.md) deliberately left `clampToBounds(target)` in the
pipeline as a no-op. This item gives it a body, which is why the item is small despite being a visible
feature.

The user's requirement: the confiner rectangle's size is global configuration with sensible defaults.
`CONFINER_WIDTH = 40f` and `CONFINER_HEIGHT = 24f` are `private static final float` on the confiner
class this item introduces — there is no shared constants class, and nothing outside the confiner
needs to read them.

## Scope

### In scope

- Implementing `clampToBounds` against a rectangle sized from the confiner's own constants.
- The two constants this item owns, `private static final float` on the confiner class, read nowhere
  else: `CONFINER_WIDTH = 40f` and `CONFINER_HEIGHT = 24f`.
- Correctly accounting for the current zoom and the viewport's world size when computing the clamp.
- The degenerate case where the visible area is *larger* than the confiner on an axis.

### Out of scope

- Per-level confiner bounds. The user asked for global config; a level-specific override can be added
  later as another `LevelProperties` field following [02](02-vertical-bias-property.md)'s pattern.
- Deriving the confiner automatically from the extent of the level's solids.

## Definition of done

- The camera's visible rectangle never extends past the confiner on either axis, at any zoom.
- Clamping happens **before** the position damping, per the pipeline established in
  [part-1/04](../part-1/04-player-camera-wiring.md). Clamping the already-damped position instead
  produces a camera that visibly judders against the boundary as the damper pushes and the clamp
  shoves back each frame.
- When the visible area exceeds the confiner on an axis, the camera **centres** on the confiner for
  that axis rather than clamping to one edge or oscillating between them.
- `ConfinerTest` pins:
  - Walking the player past the left edge stops the camera at the edge while the player keeps moving.
  - The same at the right, top, and bottom edges.
  - At `MAX_ZOOM`, the clamp is tighter than at `MIN_ZOOM` — the visible half-extent participates.
  - Zooming out until the view exceeds the confiner width centres the camera horizontally, while the
    vertical axis still clamps normally. Axes are independent.
  - No juddering: with the player held stationary against a boundary, the camera position is bit-stable
    across many frames.
  - Free-look ([part-3/01](../part-3/01-look-offset.md)) toward a level edge stops at the edge rather
    than escaping the confiner.

## Implementation details

```java
float halfWidth = viewport.getWorldWidth() * camera.zoom * .5f;
float halfHeight = viewport.getWorldHeight() * camera.zoom * .5f;
float minX = confiner.x + halfWidth;
float maxX = confiner.x + confiner.width - halfWidth;

target.x = minX > maxX
        ? confiner.x + confiner.width * .5f
        : MathUtils.clamp(target.x, minX, maxX);
```

The `minX > maxX` guard is the degenerate case and is not optional — `MathUtils.clamp` with inverted
bounds returns the wrong edge silently, giving a camera pinned to one side of an over-zoomed level.
Handle each axis with its own guard; a view can easily exceed the confiner horizontally while still
fitting vertically.

Zoom must be read *after* [part-2/01](../part-2/01-zoom-state.md)'s damping step, which is why zoom is
damped first in the pipeline. Using last frame's zoom here lets the view creep one frame's worth past
the boundary during a zoom-out, which is visible as a flicker of void.

### Where the rectangle comes from

Origin at the world origin, extents from `CONFINER_WIDTH` and `CONFINER_HEIGHT`. Store it as a
`Rectangle` field on `PlayerCamera` built once, not a fresh one per frame.

If the confiner ever becomes per-level, the only change is where that `Rectangle` is populated — the
clamp code above is unaffected. Keep the population in a single method to preserve that.

### Rejected alternative

Clamping the *player's* focus point rather than the camera's view rectangle. It is simpler, but it
does not account for the visible half-extent, so the camera still shows the void whenever the player
is within half a screen of the edge — which is most of the time near a boundary.
