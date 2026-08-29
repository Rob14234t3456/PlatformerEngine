# C3-02 — Hold right mouse button to free-look

**Stage:** 3 · **Blocks:** nothing · **Depends on:** [01](01-look-offset.md),
[part-1/05](../part-1/05-snap-to-target.md)

## Context

Binding [the look offset](01-look-offset.md) to the right mouse button plus mouse movement. Two things
make this more than a two-line binding.

**The editor already owns the right mouse button.**
[`EditorMenu.polygonControls()`](../../../../core/src/main/java/bob/platformer/engine/menu/levelEditor/EditorMenu.java)
uses `Input.Buttons.RIGHT` to discard an in-progress polygon. That is a real conflict: a level designer
mid-polygon who right-clicks expects to cancel it, not to pan the camera.

**Free-look must be independent of the teleport mechanic.** `DebuggerMenu.bringPlayerToCursor()`
teleports the player and calls `snapToTarget()`. A player who is looking around and then teleports
should still be looking around — the snap relocates the camera, it does not decide the player is done
surveying.

## Scope

### In scope

- Polling `Input.Buttons.RIGHT` and mouse delta in `CameraInput`, feeding `addLookOffset` /
  `releaseLook`.
- Suppressing free-look while the editor is actively using the right button.
- Converting mouse pixel deltas into world units.

### Out of scope

- Changing `EditorMenu`'s bindings. The editor keeps the right button; the camera yields.
- Cursor capture / hiding the cursor during a look.
- Any change to `snapToTarget` — the point is that it stays untouched.

## Definition of done

- Holding right mouse button and moving the mouse moves the camera; releasing returns it.
- Free-look is suppressed when `Menus.isSelected(editorMenu)` **and** the editor's tool is not `NONE`.
  With the editor open but no tool active, free-look works; with a tool active, the right button is
  the editor's.
- `FreeLookInputTest` pins:
  - Button held plus a mouse delta produces a proportional `addLookOffset`.
  - Button released calls `releaseLook`, once, not every frame.
  - The first frame the button goes down produces **no** offset — the mouse delta on that frame is the
    distance travelled since the last frame with the button up, and applying it would jerk the camera.
  - With the editor selected and a tool active, holding the button produces no offset.
  - With the editor selected and tool `NONE`, it does.
  - A teleport (`snapToTarget`) while looking leaves `lookOffsetTarget` unchanged, and the camera
    settles at the new player position **plus** the preserved offset.

## Implementation details

### Mouse delta and the first frame

libGDX offers `Gdx.input.getDeltaX()` / `getDeltaY()` in screen pixels. Converting pixels to world
units must account for zoom — the same pixel drag should move the camera the same distance *on
screen*, not in world units:

```java
float worldPerPixel = viewport.getWorldWidth() * camera.zoom / Gdx.graphics.getWidth();
camera.addLookOffset(
        Gdx.input.getDeltaX() * worldPerPixel * SENSITIVITY,
        -Gdx.input.getDeltaY() * worldPerPixel * SENSITIVITY);
```

Note the negated `Y`: screen coordinates grow downward, world coordinates grow upward. Without it, the
camera looks down when the player pushes the mouse up.

Skip the frame the button is first pressed, tracked with `isButtonJustPressed`. libGDX's delta is
"since the last frame" regardless of button state, so the first frame carries whatever travel happened
while the button was up — commonly a large jump from wherever the cursor was.

### The editor suppression

```java
private boolean freeLookBlocked() {
    return Menus.isSelected(editorMenu) && editorMenu.getTool() != Tool.NONE;
}
```

This is deliberately narrower than "any menu is open". Free-look is a camera-survey tool and is most
useful *while* looking at a level in the debugger; blocking it whenever a menu is open would make it
unavailable exactly when it is wanted. The conflict is specifically with the editor's active tools, so
that is what is blocked.

`EditorMenu` needs a `getTool()` accessor if it does not already expose one. Adding it is in scope.

When free-look becomes blocked mid-look — the designer selects a tool while holding the button — call
`releaseLook()` so the camera returns rather than freezing at the offset it happened to reach.

### Independence from teleport

There is nothing to implement here, only something not to do: `snapToTarget` must not call
`releaseLook` or touch `lookOffset`. Because the offset is part of the focus point, the snap naturally
places the camera at the new player position *plus* the current offset, which is exactly right — the
player teleports, the camera arrives instantly, and the survey they were doing is preserved. The test
above exists to stop a later change from "tidying" this up.

### Rejected alternative

A toggled free-look mode on a key press rather than a held button. Toggle state is invisible — the
player has no indication the camera is detached, and a forgotten toggle reads as a broken camera. A
held button is self-evidently modal and self-clearing.
