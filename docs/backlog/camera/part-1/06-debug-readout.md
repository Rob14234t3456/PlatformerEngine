# C1-06 — Camera debug readout and deadzone overlay

**Stage:** 1 · **Blocks:** nothing · **Depends on:** [04](04-player-camera-wiring.md)

## Context

Every remaining item in this backlog is tuning work as much as it is coding work, and none of it can
be tuned by reading numbers out of a test. Stiffnesses, deadzone extents, look-ahead distance, the
vertical bias and the zoom curve are all judged by eye — and judged much faster with the box drawn on
screen and the numbers on the HUD.

This item has no dependants on paper, which makes it easy to skip. It should not be skipped; it is the
instrument every later agent uses to know whether their constants are sane. It is cheap because
[`DebuggerMenu`](../../../../core/src/main/java/bob/platformer/engine/menu/debugger/DebuggerMenu.java)
already has a row pattern for read-only values (`MenuOption` with `this::doNothing`) and
`Menus.drawShapes` already gets a `ShapeRenderer`.

## Scope

### In scope

- Read-only `DebuggerMenu` rows for camera position, zoom, focus point and the active follow mode.
- A toggle row turning a world-space deadzone overlay on and off.
- The overlay itself, drawn in the world line pass.

### Out of scope

- Editing constants at runtime from the menu. Tempting, but it means every `CameraConstants` value
  becomes mutable state, which is a much larger change than this item.
- Drawing the confiner or camera zones. Those come with
  [part-5/03](../part-5/03-confiner.md) and [part-5/06](../part-5/06-zone-editor-tool.md), which own
  their own visualisation.
- A separate camera debug menu. Rows go on the existing `DebuggerMenu`.

## Definition of done

- `DebuggerMenu` shows camera `x`, `y`, `zoom`, the focus point, and whether free-look is active
  (a placeholder `false` until [part-3](../part-3/) lands).
- A `Deadzone overlay: on/off` row toggles a boolean, defaulting to **off**.
- With the overlay on, the deadzone rectangle is drawn in world space, centred on the camera, in the
  existing world line pass — not the HUD pass, since it is a world-space box.
- `DebuggerMenuTest` pins that the rows render the camera's current values, and that toggling the
  overlay flips the flag. Assert on the row text and the flag; do not attempt to assert on GL output.
- Numeric rows are formatted to two decimals. Raw `float` `toString` produces rows that change width
  every frame and are unreadable in motion.

## Implementation details

### Rows

Follow the existing read-only pattern:

```java
addOption(new MenuOption(
        () -> String.format("Camera: %.2f, %.2f", camera.getX(), camera.getY()),
        this::doNothing));
```

`DebuggerMenu` already receives the world `Viewport`, so it can reach the camera through it — but
prefer passing the `PlayerCamera` in, so the readout can show the *focus* and *target* points, which
the `Camera` does not know about. That means `Main` passes `playerCamera` to the `DebuggerMenu`
constructor.

### The overlay

The deadzone is a world-space rectangle centred on the camera:

```java
shapeRenderer.rect(
        camera.getX() - deadzone.halfWidth,
        camera.getY() - deadzone.halfHeight,
        deadzone.halfWidth * 2f,
        deadzone.halfHeight * 2f);
```

It must be drawn in the **world** line pass — after `viewport.apply()` and before the HUD split
introduced in [part-0/01](../part-0/01-hud-viewport.md). Drawing it in the HUD pass would put a box of
world-unit dimensions into HUD space, where it would appear to be the right size only at zoom 1.

The cleanest seam is for `PlayerCamera` to expose a `drawDebug(ShapeRenderer)` that no-ops when the
flag is off, called from `Main.draw()` next to `Solids.drawWireframe`. That keeps the camera's
internals private and gives [part-2](../part-2/) through [part-4](../part-4/) an obvious place to add
their own gizmos — the look-ahead target, the free-look offset, the zone the camera is inside.

### Rejected alternative

Logging camera state to stdout each frame. It is faster to write and useless for tuning: the
relationship between the deadzone box, the player and the camera is spatial, and reading it as
coordinates in a console while trying to play the game is not a workable loop.
