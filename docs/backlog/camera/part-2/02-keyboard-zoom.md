# C2-02 — Keyboard zoom binding

**Stage:** 2 · **Blocks:** [04](04-mouse-wheel-zoom.md) · **Depends on:** [01](01-zoom-state.md)

## Context

The first input binding for zoom is deliberately the keyboard, not the wheel. Everything in this
engine reads input by polling `Gdx.input` from `Main.input()`; there is no `InputProcessor` anywhere.
Mouse wheel is the one input libGDX does **not** expose through polling — `scrolled()` only arrives as
an event — so wiring the wheel means introducing an `InputAdapter` and an `InputMultiplexer`, which is
an architectural change to how this game reads input.

Splitting that off ([04](04-mouse-wheel-zoom.md)) means the zoom *feel* — step size, stiffness, limits
— can be tuned and shipped without that change, and the input-plumbing change lands separately with
nothing else riding on it.

## Scope

### In scope

- `+`/`-` (and the numpad equivalents) stepping the zoom target, polled from `Main.input()`.
- Edge detection so holding the key steps once, not once per frame.
- A reset-to-default binding.

### Out of scope

- Mouse wheel — [04](04-mouse-wheel-zoom.md).
- Zoom toward the cursor rather than the camera centre.
- A rebindable key map. The engine hardcodes keys everywhere (`Input.Keys.F2` in `EditorMenu`, the
  arrow keys in `AbstractMenu`); match that.

## Definition of done

- `Input.Keys.EQUALS` / `Input.Keys.NUMPAD_ADD` zoom in (target decreases toward `MIN_ZOOM`),
  `Input.Keys.MINUS` / `Input.Keys.NUMPAD_SUBTRACT` zoom out, `Input.Keys.NUM_0` resets to
  `DEFAULT_ZOOM`.
- Steps fire on key-down only.
- Zoom input is ignored while a menu is selected, so typing in the editor does not move the camera.
- `CameraInputTest` (extending `testsupport.AcceptanceTest`, which already mocks `Gdx.input`) pins:
  - One frame with the zoom-in key down produces exactly one step.
  - Ten consecutive frames with it held down still produce exactly one step.
  - Releasing and pressing again produces a second step.
  - The zoom-out key steps the other way, and in/out from the same state returns to the start.
  - Reset sets the target to `DEFAULT_ZOOM` regardless of current value.
  - With a menu selected, none of the keys do anything.

## Implementation details

### Edge detection

`Gdx.input.isKeyJustPressed` exists and is the right call — it is exactly this edge detection, done
by libGDX, and it is what `AbstractMenu` already uses for its navigation keys. Do not hand-roll a
`wasDown` boolean; matching the existing idiom matters more than avoiding the dependency, and a
hand-rolled version has to be reset carefully around pauses.

```java
public void input() {
    if (Menus.isAnySelected()) {
        return;
    }
    if (Gdx.input.isKeyJustPressed(Input.Keys.EQUALS)
            || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_ADD)) {
        camera.stepZoom(-1);
    }
    …
}
```

Note the sign: **zooming in means a smaller `zoom` value** on an `OrthographicCamera`, because `zoom`
is a scale on the visible world extent. `stepZoom(-1)` is therefore zoom *in*. This inversion is the
single likeliest bug in this item; the "in/out from the same state returns to the start" test does not
catch a sign error, so assert the direction explicitly — after zooming in, `getZoomTarget()` must be
**less** than it was.

`Menus.isAnySelected()` may need adding if `Menus` only exposes `isSelected(AbstractMenu)`. Adding it
is in scope and is a one-line query over the registry.

Where this method lives: prefer a `CameraInput` class in `bob.platformer.engine.camera` called from
`Main.input()`, rather than putting key codes on `PlayerCamera`. It keeps `PlayerCamera` free of
`Gdx.input` — which is what lets `PlayerCameraTest` run without touching input at all — and it gives
[part-3/02](../part-3/02-rmb-binding.md) an obvious home.

### Rejected alternative

Continuous zoom while the key is held, rated per second. It reads well for a wheel-less setup, but it
puts the camera at a zoom level between the canonical steps, which then fights any zone that wants to
set a specific zoom, and it makes "reset" the only way back to a round number.
