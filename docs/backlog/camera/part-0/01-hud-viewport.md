# C0-01 — Give the HUD its own viewport

**Stage:** 0 · **Blocks:** [part-1/04](../part-1/04-player-camera-wiring.md), and transitively every
item that moves the camera · **Depends on:** nothing

## Context

[`Main.draw()`](../../../../core/src/main/java/bob/platformer/engine/Main.java) renders the menus
through the **world** viewport:

```java
lineShapeRenderer.begin(ShapeRenderer.ShapeType.Line);
Solids.drawWireframe(lineShapeRenderer);
Menus.drawShapes(viewport, lineShapeRenderer, font);   // world camera
lineShapeRenderer.end();

batch.begin();
player.draw(batch);
Menus.drawText(batch, viewport, font);                 // world camera
batch.end();
```

The camera's position is `(6, 4)` forever, so today this is invisible. The moment anything moves it,
every menu slides off with the level; the moment anything zooms it, the font scale — `.0066f`, tuned
so that `layout.width` comes back in world units against `ExtendViewport(12, 8)`, as
[`AbstractMenu.getDisplayWidth`](../../../../core/src/main/java/bob/platformer/engine/menu/AbstractMenu.java)
documents — is wrong.

This lands first because it is not merely a visual defect: `DebuggerMenu` is how the camera's state
gets read during development, so a camera that drags the debug menu off screen is a camera that
cannot be developed against.

`Menus.drawShapes(Viewport, …)` and `Menus.drawText(Batch, Viewport, …)` already take the viewport as
a parameter, so the seam exists. This item is small on purpose.

## Scope

### In scope

- A second `Viewport` field in `Main`, applied and updated alongside the world one.
- Splitting `draw()` so menu rendering happens after `hudViewport.apply()`.
- `resize()` updating both viewports.

### Out of scope

- Any camera object, motion, or `PlayerCamera` class. Nothing moves in this item; it is preparation.
- Menu mouse hit-testing. `AbstractMenu` navigates by `UP`/`DOWN`/`ENTER` and does no hit-testing at
  all, so there is nothing to split. If mouse-driven menus arrive later they unproject through
  `hudViewport`, but that is not this item's problem.
- `DebuggerMenu.bringPlayerToCursor()` and `EditorMenu.cursorWorldPosition()`. Both want **world**
  space and both correctly keep the world viewport. Do not touch them.
- Changing the menu layout, font scale, or world size.

## Definition of done

- `Main` holds two viewports; `Menus.drawShapes`/`drawText` receive the HUD one.
- `resize(w, h)` updates both.
- New test in `MainTest` (or `HudViewportTest`, extending `testsupport.AcceptanceTest`): with the world
  camera's position moved to an arbitrary point and its `zoom` set to something other than `1`, the
  matrix `Menus.drawText` is invoked under is unchanged from the identity-camera case. Asserting on the
  projection matrix passed to a mocked `Batch` is sufficient and does not need a GL context.
- Existing menu tests pass unchanged.
- [docs/menu-system.md](../../../menu-system.md) and [docs/architecture.md](../../../architecture.md)
  updated: the render loop is now five passes, and menus are explicitly HUD-space.

## Implementation details

### Fields and lifecycle

```java
private Viewport viewport;
private Viewport hudViewport;
```

Both are `new ExtendViewport(12, 8)`. Same world size deliberately — the menu layout constants
(`x = .5f`, `ROW_HEIGHT = .2f`, the `.0066f` font scale, the `Math.max(4f, …)` width floor) are all
tuned against a 12×8 window, and giving the HUD a different size would silently invalidate every one
of them.

```java
@Override
public void resize(int width, int height) {
    viewport.update(width, height, true);
    hudViewport.update(width, height, true);
}
```

Both get `centerCamera = true`. For the HUD that is what keeps it static; for the world viewport it is
the existing behaviour, and `PlayerCamera` will overwrite the position the following frame anyway.

### The draw split

A `ShapeRenderer` and a `Batch` cannot interleave — the constraint already documented in
`AbstractMenu` — so the HUD needs its own line pass and its own batch pass rather than joining the
existing ones:

```java
viewport.apply();
// … fill pass, line pass (Solids only now), sprite pass (player only now) …

hudViewport.apply();
lineShapeRenderer.setProjectionMatrix(hudViewport.getCamera().combined);
lineShapeRenderer.begin(ShapeRenderer.ShapeType.Line);
Menus.drawShapes(hudViewport, lineShapeRenderer, font);
lineShapeRenderer.end();

batch.setProjectionMatrix(hudViewport.getCamera().combined);
batch.begin();
Menus.drawText(batch, hudViewport, font);
batch.end();
```

The `setProjectionMatrix` calls must come **before** the corresponding `begin()`. A projection matrix
set mid-pass does not apply to already-queued geometry, and the resulting bug — the HUD drawn in the
wrong space only on frames where something else flushed early — is unpleasant to find.

Note the extra `begin`/`end` pair per renderer per frame. That is two more draw-call flushes, which is
irrelevant at this scale and is the price of correct HUD space.

### Rejected alternative

Keeping one pass and resetting the projection matrix mid-pass, or drawing the HUD by offsetting menu
coordinates by the camera position. The first does not work for the reason above. The second appears
to work until zoom lands, at which point the HUD scales with the world and the font scale breaks —
and it leaves the menus depending on camera state, which is exactly the coupling this item removes.
