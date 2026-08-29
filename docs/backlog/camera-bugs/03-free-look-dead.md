# B-03 — Free look does not work at all

**Blocks:** nothing · **Depends on:** [B-02](02-confiner-pins-camera.md)

## Context

Reported flatly: *"free look does not work at all"*.

[B-02](02-confiner-pins-camera.md) explains most of this. At the shipped start position the camera is
pinned by the confiner clamp, and free look is applied to the focus point *before* that clamp, so a
capped four-unit offset against a roughly six-unit clamp violation changes nothing on screen. Vertical
free look is squeezed the same way: the focus sits near y = 5.75 with a legal range of [4, 20], so
looking down has under two units of travel before it stops dead.

This item exists because that explanation must be **verified, not assumed**. Two things could still be
independently broken, and both would look identical to the reporter:

1. Free look is applied to the focus point, then the deadzone runs. `Deadzone.HALF_WIDTH` is 1.2 and
   `HALF_HEIGHT` is 0.9, so the first 1.2 units of horizontal offset and the first 0.9 vertical are
   absorbed and produce no camera motion at all. `SENSITIVITY` is 1 and `worldPerPixel` is about
   0.011 at 1280px wide, so roughly 110px of mouse travel buys nothing. That may read as "dead".
2. Something in the input path. `CameraInput.freeLook()` is polled and runs before the
   `Menus.isAnySelected()` early return, so an open menu does not block it, and `freeLookBlocked()`
   only fires for an `EditorMenu` with an active tool. `firstFrame` deliberately discards the first
   frame's delta. Each of these is plausible individually; confirm which, if any, actually bites.

Do not start from the assumption that B-02 fixed it. Start by measuring what free look does after B-02
has landed, and only then decide what remains.

## Scope

### In scope

- Establishing what free look actually does once the confiner is real: rebase onto B-02, then
  characterise the horizontal and vertical offset actually reaching `camera.position` for a given
  mouse delta.
- Fixing whatever remains broken. The likely candidates, in the order they are worth checking:
  the deadzone swallowing the offset, `SENSITIVITY` being too low to be perceptible, and the
  `firstFrame` guard.
- If the deadzone is the problem: free look should bypass the deadzone rather than have the deadzone
  widened, since the deadzone exists to absorb *player* jitter and a deliberate mouse drag is not
  jitter. Justify whichever route you take.

### Out of scope

- Changing the free-look binding (right mouse button stays).
- Cursor capture, or letting the offset exceed `MAX_OFFSET`.
- Look-ahead and fall pan. Three different things offset the focus point and they are easy to confuse:
  look-ahead is horizontal and velocity-driven, fall pan is vertical and subtracted inside
  `computeFocus`, free look is the mouse-driven `lookOffset`. This item owns only the third.

## Definition of done

- **A failing test first**, written against the post-B-02 code, that pins the residual defect. If free
  look is genuinely correct once B-02 lands, then say so plainly in the report, deliver the
  characterisation test as a regression pin, and change no production code — that is a legitimate
  outcome for this item, and it is much better than inventing a fix for a bug that no longer exists.
- A right-drag of a realistic mouse distance moves the camera by a visible, asserted amount, in the
  direction of the drag, on both axes.
- Releasing the button returns the camera to the follow position.
- The offset is still capped at `MAX_OFFSET` radially.
- Screen Y grows downward and world Y grows upward — `getDeltaY()` is negated. Confirm that is still
  right; an inverted vertical axis would also be reported as "does not work".
- The existing free-look tests pass unmodified, or their changes are listed and justified.
- The whole existing suite passes unmodified.

## Implementation details

`CameraInput.freeLook()` computes the offset as:

```java
float worldPerPixel = viewport.getWorldWidth() * camera.getZoom() / viewport.getScreenWidth();
camera.addLookOffset(
        Gdx.input.getDeltaX() * worldPerPixel * PlayerCamera.SENSITIVITY,
        -Gdx.input.getDeltaY() * worldPerPixel * PlayerCamera.SENSITIVITY);
```

and `PlayerCamera.update()` then damps `lookOffset` toward `lookOffsetTarget` at `LOOK_STIFFNESS` and
adds it to the focus, *before* `deadzone.solve(...)` and `clampToBounds(...)`. Read that ordering
carefully — it is where the offset is most likely being eaten.

Existing free-look tests reach private fields by reflection. Do not widen visibility to avoid that;
the standing rule is that production visibility is never relaxed for a test's convenience.

### Rejected alternative

Raising `SENSITIVITY` until the symptom goes away. If the deadzone or the clamp is eating the offset,
a higher sensitivity makes free look violent the moment the real cause is fixed. Find the cause first.
