# C5-06 — Editor tool for authoring camera zones

**Stage:** 5 · **Blocks:** nothing ·
**Depends on:** [04](04-camera-zone-entities.md), [05](05-zone-overrides.md),
[part-2/01](../part-2/01-zoom-state.md)

## Context

After [05](05-zone-overrides.md), camera zones work — but the only way to create one is to hand-write
coordinates into a level file, reload, and see whether the rectangle landed where it was meant to. For
a feature whose entire purpose is tuning how a level *feels*, that loop is too slow to use.

This item adds a zone tool to the existing editor: drag a rectangle, set its values, save.

It is last in part-5 because it depends on everything else being correct — a tool that authors
zones is only useful once zones do something.

## Scope

### In scope

- A new `Tool` in `EditorMenu` for drawing camera zones by dragging a rectangle.
- Rendering existing zones as outlines while the tool is active, so they can be seen and re-selected.
- Editing a selected zone's `verticalBias`, `zoom`, and `zoomControl`.
- Deleting a zone.
- Writing zones back into the level's properties file — the first *write* path for that file,
  [01](01-level-properties-format.md) having only implemented reading.

### Out of scope

- Dragging or resizing an existing zone. Delete and redraw is acceptable for a first version and keeps
  the item small.
- Undo. The editor has none today and this item does not introduce it.

## Definition of done

- Selecting the tool and dragging creates a zone entity with the dragged bounds, normalised so that
  dragging in any direction yields positive width and height.
- Zones render as outlines only while the zone tool is active — they must not clutter normal play or
  the solids tools.
- Zone outlines draw in the `ShapeRenderer` pass, not the `SpriteBatch` pass. The two bind different
  shaders and cannot interleave; adding a draw call to the wrong pass is the classic way to get either
  nothing on screen or a corrupted frame.
- Saving writes the zones into the properties file in a form [01](01-level-properties-format.md)'s
  loader reads back identically. Round-tripping is the core assertion.
- Free-look ([part-3/02](../part-3/02-rmb-binding.md)) is suppressed while this tool is active — the
  binding it already defines does this, since the zone tool is a non-`NONE` tool with the editor
  selected. Verify rather than re-implement.
- `ZoneEditorTest` pins: a drag producing the expected rectangle; a reversed drag normalising
  correctly; a zero-area drag being discarded rather than creating a degenerate zone; save-then-load
  round-tripping all fields including `zoomControl`; deleting a zone removing the entity; a level with
  no zones saving without writing an empty file where none existed.
- `docs/menu-system.md` documents the tool and its controls.

## Implementation details

Follow the existing tool structure in `EditorMenu` rather than inventing a parallel one. The solids
tools already establish drag-to-create; the zone tool is the same interaction against a different
component type.

Normalise on completion, not during the drag:

```java
float x = Math.min(dragStart.x, dragEnd.x);
float y = Math.min(dragStart.y, dragEnd.y);
float width = Math.abs(dragEnd.x - dragStart.x);
float height = Math.abs(dragEnd.y - dragStart.y);
```

Discard the result below a minimum area. A single misplaced click otherwise creates an invisible
zero-size zone that is impossible to select and impossible to delete — a genuinely unpleasant bug to
hit while level-building.

Convert screen coordinates with `viewport.unproject(...)`, not by hand. With the camera now zooming and
panning, hand-rolled conversion will be wrong at any zoom other than `1f`.

### The write path

[01](01-level-properties-format.md) deliberately did not write. Two rules matter here: a level with no
zones and no other properties must not gain a properties file it did not have, and writing must
preserve any properties the editor does not know about rather than dropping them on the floor. Read,
modify, write — do not serialise a fresh object from scratch.

### Rejected alternative

A separate zone-editing mode outside the level editor. It would avoid touching `EditorMenu`, but zones
only make sense positioned against the level's solids, so any separate mode would have to re-render the
level anyway — reimplementing the editor to avoid extending it.
