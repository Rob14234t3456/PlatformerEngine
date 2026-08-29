# C1-03 — `Deadzone`

**Stage:** 0 · **Blocks:** [04](04-player-camera-wiring.md),
[part-2/03](../part-2/03-deadzone-scales-with-zoom.md) · **Depends on:** nothing

## Context

The camera should not react to small player movement. A player bobbing on a moving platform, or
walking a couple of tiles and back, should leave the camera still; the camera only starts following
once the player has pushed past a box centred on the camera.

The behaviour that matters is subtle and worth pinning in a value type of its own: when the player
leaves the box, the camera's target is **the point that puts the player exactly back on the box edge**
— not the player's position. Targeting the player directly would snap the deadzone shut the moment it
was breached, making the box do nothing.

This is pure geometry with no libGDX dependency beyond `Vector2`, so it is fully testable and has no
dependencies.

## Scope

### In scope

- A `Deadzone` class in `bob.platformer.engine.camera` holding mutable half-extents.
- `contains(...)` and the target-solving method.
- The default half-extent constants this class owns: `public static final float HALF_WIDTH = 1.2f`
  and `public static final float HALF_HEIGHT = .9f`. They are `public` because
  [part-2/03](../part-2/03-deadzone-scales-with-zoom.md) reads them to rescale the box with zoom.

### Out of scope

- A live per-frame link between these constants and the instance fields. `HALF_WIDTH` / `HALF_HEIGHT`
  are just the starting values the caller seeds the box with; that keeps this class trivially
  testable and lets [part-2/03](../part-2/03-deadzone-scales-with-zoom.md) rescale it without this
  class knowing zoom exists.
- Drawing the deadzone. That is the debug overlay in [06](06-debug-readout.md).
- Non-rectangular deadzones.

## Definition of done

- `Deadzone` exists with `float halfWidth, halfHeight`, `contains(Vector2 cameraPosition, float x,
  float y)`, and `solve(Vector2 cameraPosition, float targetX, float targetY, Vector2 out)`.
- `DeadzoneTest` pins:
  - A focus point at the camera centre leaves the camera position unchanged.
  - A focus point anywhere strictly inside the box leaves it unchanged.
  - A focus point exactly on the boundary leaves it unchanged (boundary is inside).
  - A focus point breaching the **right** edge by `d` moves the target right by exactly `d`, and
    leaves `y` untouched. Same for left, top, bottom.
  - A diagonal breach moves both axes independently and by the correct amount on each — the axes must
    not be coupled, and a corner breach must not move the camera diagonally further than the two
    component breaches.
  - Half-extents of zero make the camera track the focus point exactly.
  - `solve` writes into `out` and allocates nothing.

## Implementation details

Deadzone extents are in **world units**, not screen fractions. Screen fractions would mean the
deadzone silently changes size in world terms whenever zoom changes, so a zoomed-out camera would
ignore movement the player experiences as large. Part-2 does rescale the extents with zoom, but it
does so deliberately and by its own rule, not as a side effect of the coordinate system.

```java
public Vector2 solve(Vector2 cameraPosition, float targetX, float targetY, Vector2 out) {
    out.set(cameraPosition);
    float dx = targetX - cameraPosition.x;
    if (dx > halfWidth) {
        out.x += dx - halfWidth;
    } else if (dx < -halfWidth) {
        out.x += dx + halfWidth;
    }
    float dy = targetY - cameraPosition.y;
    if (dy > halfHeight) {
        out.y += dy - halfHeight;
    } else if (dy < -halfHeight) {
        out.y += dy + halfHeight;
    }
    return out;
}
```

Each axis is solved independently, which is what makes a corner breach behave. `contains` is the same
comparison expressed as `Math.abs(dx) <= halfWidth && Math.abs(dy) <= halfHeight`; implement one in
terms of the other or keep them separate, but keep the boundary inclusive in both so they agree.

The output of `solve` is a *target*, fed to the damper by
[04](04-player-camera-wiring.md) — it is never written to the camera directly. That ordering is what
makes the deadzone feel like a soft box rather than a hard rail: the camera eases toward the solved
edge position instead of being pinned to it.

### Rejected alternative

A single `Rectangle` from libGDX with `contains`/`overlaps`. `Rectangle` is min-corner-plus-size and
would need re-centring on the camera every frame, and it offers nothing for the breach-distance
solve, which is the only interesting part. A dedicated type keeps the half-extent representation the
zoom rescaling in part-2 wants.
