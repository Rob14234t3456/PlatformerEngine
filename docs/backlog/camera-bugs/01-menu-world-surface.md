# B-01 — Menus can only draw to the HUD, so editor geometry lands in the wrong place

**Blocks:** nothing · **Depends on:** nothing

## Context

Reported as *"the editor UI does not move with the camera (when placing polygons)"*, then refined by
the reporter to the actual requirement:

> it may be that the editor UI **does** move with the camera — which is the exact issue when drawing
> polygons. Menus should be able to draw to both a camera followed GUI surface, and to the world
> surface itself.

That is the correct reading of the defect. There is a projection mismatch, and it is a design gap
rather than a typo.

`Main` holds two viewports since [part-0/01](../camera/part-0/01-hud-viewport.md): the world
`viewport`, whose camera `PlayerCamera` drives, and a fixed `hudViewport`. `Menus.drawShapes` and
`Menus.drawText` are called from exactly one place — `Main.drawHud(...)` — and always under
`hudViewport.getCamera().combined`.

But `EditorMenu` is constructed with the **world** viewport and unprojects the cursor through it:

```java
return viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()));
```

So the pending vertices, the rubber-band preview, the vertex crosses, the close-the-loop ring and the
delete highlight are all in **world** coordinates, and every one of them is rendered under the **HUD**
projection. The drawn geometry is displaced from the cursor by exactly the world camera's offset from
the HUD camera, which grows the moment the camera leaves its start position and changes with zoom.

The menu chrome — the translucent background rect and the option text in `AbstractMenu` — is genuinely
HUD content and is correct where it is. So a menu is not wholly one thing or the other: it needs both
surfaces.

## Scope

### In scope

- A second pair of draw hooks on `AbstractMenu` for world-space content, alongside the existing
  HUD-space `drawShapes` / `drawText`. Default implementations do nothing, so no existing menu
  changes behaviour by accident.
- The matching fan-out methods on `Menus`.
- Calling the world-space shape pass from `Main`'s existing world line-shape pass, and the world-space
  text pass from the existing world `SpriteBatch` pass. Do not add new `begin()`/`end()` brackets —
  a `ShapeRenderer` and a `Batch` cannot interleave, and `Main` already has one of each per surface.
- Moving `EditorMenu`'s tool geometry (polygon preview, buffered edges, vertex crosses, close ring,
  delete highlight) onto the world hook. Its chrome stays on the HUD hook.
- `DebuggerMenu` and `FilesIOMenu`: check them, and move anything that is in world coordinates. State
  in the report whether either needed a change.

### Out of scope

- Changing which viewport `EditorMenu` unprojects through. World unprojection is correct — the
  rendering surface is what is wrong.
- Reworking `PlayerCamera`. This item does not touch it.
- Any change to `Menus.controls()` or the selection model.
- Camera-zone drawing (that is [part-5/06](../camera/part-5/06-zone-editor-tool.md), unmerged).

## Definition of done

- **A failing test first.** Pin the defect before fixing it: with the world camera moved away from the
  HUD camera's position, the coordinates `EditorMenu` hands the shape renderer must be interpreted
  under the world projection, not the HUD one. The cleanest form is a fake `ShapeRenderer` capture or
  a test that asserts *which* viewport each draw hook is invoked with — assert the routing, not
  pixels. Whatever form you pick, it must go red against current behaviour and green after the fix.
- `AbstractMenu` exposes both surfaces; the base implementation of the world hooks draws nothing.
- `Menus` fans out to both.
- `Main` invokes the world hooks inside the world passes and the HUD hooks inside the HUD passes, with
  no extra renderer brackets and no interleaving of `ShapeRenderer` and `Batch`.
- An in-progress polygon's preview tracks the cursor while the camera is at a non-default position and
  at a non-default zoom.
- Menu chrome stays fixed on screen when the camera moves.
- The whole existing suite passes unmodified.

## Implementation details

`Main.draw()` is currently five passes:

1. world fill shapes (`Solids.drawFill`)
2. world line shapes (`Solids.drawWireframe`, `playerCamera.drawDebug`)
3. world sprite batch (`player.draw`)
4. HUD line shapes (`Menus.drawShapes`)
5. HUD batch (`Menus.drawText`)

Passes 2 and 3 are the ones to hook. That keeps the pass count and the shader-binding order exactly as
they are.

Note that `EditorMenu.drawShapes` deliberately draws its tool geometry *independent* of
`Menus.isSelected(this)` — the tool keeps handling clicks while the menu is closed, so gating the
render on selection would let a click act with nothing on screen. Preserve that when you move it.

### Rejected alternative

Giving `EditorMenu` the HUD viewport to unproject through. It would make the preview line up, but the
vertices would then be committed to `Solids` in HUD coordinates, so every polygon drawn with the camera
away from its start position would be placed in the wrong part of the level — trading a visible bug for
a silent one.
