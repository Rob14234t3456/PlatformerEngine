# C2-04 — Mouse wheel zoom, and the engine's first `InputProcessor`

**Stage:** 2 · **Blocks:** nothing · **Depends on:** [02](02-keyboard-zoom.md)

## Context

The engine reads all input by polling `Gdx.input` once per frame from `Main.input()`. That works for
keys and mouse buttons, whose state persists across a frame. It does not work for the scroll wheel: a
wheel tick is an instantaneous event with no state to poll, and libGDX only surfaces it as
`InputProcessor.scrolled(float amountX, float amountY)`.

So this item is really two things: mouse wheel zoom, and the introduction of an event-driven input
path alongside the polled one. The second is the reason it is separate from
[02](02-keyboard-zoom.md) — it changes an engine-wide assumption, and it should land alone, after the
zoom behaviour it drives is already tested and tuned.

## Scope

### In scope

- A `CameraInputProcessor extends InputAdapter` overriding `scrolled`.
- An `InputMultiplexer` set as `Gdx.input.setInputProcessor` in `Main.create()`.
- Accumulating wheel deltas and applying them in `input()`.

### Out of scope

- Migrating any existing polled input to the processor. `Menus`, `EditorMenu` and `Player` keep
  polling. A mixed model is fine and the alternative is a large, risky, unrelated refactor.
- Zoom-toward-cursor.
- Horizontal scroll (`amountX`). Ignore it.

## Definition of done

- Scrolling the wheel up zooms in and down zooms out, matching the keyboard directions from
  [02](02-keyboard-zoom.md) — verify the sign against the running game, not by reading the docs.
- An `InputMultiplexer` is installed in `create()`, with the camera processor added to it, so later
  processors can be added without displacing this one.
- Wheel input is ignored while a menu is selected, matching the keyboard rule.
- `CameraInputTest` pins:
  - `scrolled(0, -1)` produces exactly one zoom step, in the same direction as the zoom-in key.
  - Several `scrolled` calls within one frame accumulate and produce that many steps.
  - A frame with no scroll events produces no steps, and the accumulator resets — a wheel tick must
    not keep applying on subsequent frames.
  - With a menu selected, `scrolled` produces no steps.
- [architecture.md](../../../architecture.md) notes that input is now polled **and** event-driven, and
  that new event-driven input goes on the multiplexer.

## Implementation details

### Deferring the event to the frame

`scrolled` is called from libGDX's event pump, which is not the game loop. Applying the zoom step
directly from the callback means camera state mutates at an arbitrary point relative to `logic()` and
`draw()`. Accumulate instead, and drain in `input()`:

```java
public class CameraInputProcessor extends InputAdapter {

    private float pendingScroll;

    @Override
    public boolean scrolled(float amountX, float amountY) {
        pendingScroll += amountY;
        return true;
    }

    public int drainScrollSteps() {
        int steps = Math.round(pendingScroll);
        pendingScroll -= steps;
        return steps;
    }
}
```

Subtracting the consumed steps rather than zeroing the accumulator preserves fractional scroll from
high-resolution trackpads, which deliver values well below `1` per event. Zeroing would discard them
and make trackpad zoom feel dead.

`scrolled` returning `true` marks the event handled. That is correct here since nothing else wants it,
but it is the reason the multiplexer order will matter if a second processor is ever added.

### The multiplexer

```java
InputMultiplexer multiplexer = new InputMultiplexer();
multiplexer.addProcessor(cameraInputProcessor);
Gdx.input.setInputProcessor(multiplexer);
```

Install the multiplexer even though there is one processor in it. `setInputProcessor` takes a single
processor, so the next feature that needs events would otherwise silently replace this one — a
failure mode that is invisible until someone notices zoom stopped working.

Guard against a null `Gdx.input` in tests, or install the processor from `create()` only; the mocked
`Gdx.input` in `testsupport.AcceptanceTest` should have `setInputProcessor` stubbed rather than the
production code defending against it.

### Rejected alternative

Polling `Gdx.input.getDeltaY()` or similar. There is no polled wheel API in libGDX; anything that
looks like one is mouse *movement*, not scroll. There is no way to do this without a processor.
