# P1-05 — Delete tool

**Stage:** 1 · **Fixes:** LE6 · **Depends on:** [03](03-destroy-solid.md),
[04](04-editor-tool-modes.md), [09](09-menu-status-line.md) ·
**Blocks:** [part-2/05](../part-2/05-pen-tool.md)

## Context

There is no way to remove a solid once placed. A misplaced vertex, or a polygon abandoned mid-draw
(LE3), is permanent for the session — which makes authoring anything non-trivial a matter of getting
it right first time. That is already the largest practical limit on the editor, and it is a hard
blocker for curve authoring, where getting a shape wrong on the first attempt is the normal case.

The specified design: pick the solid whose **mean vertex point** is nearest the cursor, show it
clearly, remove it on click.

The pick-and-highlight machinery here is reused by the pen tool (which needs to highlight the anchor
under the cursor to offer the close-the-loop affordance), so this item establishes the pattern.

## Scope

### In scope

- Nearest-centroid picking, recomputed every frame while the tool is active.
- A maximum pick distance of `2f` world units — see
  [Maximum pick distance](#maximum-pick-distance).
- Red highlight rendering: target edges, cursor-to-centroid line, centroid cross.
- Left click destroys the target via `Solids.destroySolid`.
- Status-line feedback when there is nothing to delete, or nothing within pick range.

### Out of scope

- Undo. Delete is irreversible in this item. Worth stating in the status line.
- Confirmation prompts. The highlight *is* the confirmation — it shows exactly what will go before
  the click lands.
- Multi-select, box-select, click-through to a solid that is not nearest.
- Deleting individual vertices. That is vertex editing, a separate unstarted feature.

## Definition of done

- With `Tool: Delete` active, the nearest solid is outlined in red and connected to the cursor by a
  red line, updating every frame as the cursor moves.
- Left click removes exactly that solid; the level is otherwise unchanged and the remaining solids
  keep their relative order.
- With no solids in the level, nothing is highlighted, a click is a no-op, and the status line reads
  something like `nothing to delete`.
- With every solid farther than `2f` from the cursor, nothing is highlighted, a click is a no-op, and
  the status line reads something like `nothing near the cursor - nothing deleted`.
- A successful delete sets the status line to something like `deleted - no undo`.
- A particle resting on the deleted solid does not throw and simply becomes airborne
  ([01](01-contact-identity.md) + [03](03-destroy-solid.md) already guarantee this; assert it here
  because this is the first caller that produces the situation).
- Tests in `EditorMenuTest`, driven the way the existing ones are — mock `Viewport.unproject` to
  return a fixed world position, mock `Gdx.input.isButtonJustPressed`:
  - three solids at known positions, cursor nearest to the middle one → that one is the pick;
  - clicking removes it and leaves the other two;
  - the pick is by **vertex mean**, not bounding-box centre or first vertex — use a solid whose
    vertex distribution makes those differ, so the test would fail if someone "simplified" it;
  - a solid just inside `2f` is picked and deletable; a solid just outside it is not, even when it is
    the nearest solid once the in-range one is gone;
  - clicking with an empty level does not throw.
- `docs/menu-system.md` gains the delete tool.

## Implementation details

### Picking

```
centroid(solid) = mean of solid.getShape().getVertices()
target          = argmin over solids of |centroid − cursor|
```

`getShape()` is position-transformed, which is what is wanted — the pick must track a moving
`OscillatingSquare`. Note `getShape()` copies the polygon on every call, so compute the centroid once
per solid per frame and keep the result; do not call it again for the highlight draw.

This is the **vertex mean**, not the area centroid. They differ for a polygon with unevenly
distributed vertices — a long edge subdivided into many short ones pulls the vertex mean towards it.
The vertex mean is cheaper, is what was specified, and is arguably more predictable for a hand-drawn
polygon since it tracks where the author actually clicked. Put that in a comment; it looks like a bug
otherwise.

Skip solids with zero vertices (`getShape().getVertices().isEmpty()`) — the mean is `0/0`, and until
[08](08-discard-in-progress-solid.md) lands, degenerate solids exist in real levels.

### Where the pick lives

`controls()` runs before `draw()` in the frame, and `Solids.draw` is what renders solids. So compute
the target in `deleteControls()`, store it in a field, and have the menu's own draw read it. Do
**not** recompute in draw — the two would disagree on the frame the mouse moves, and the click would
delete something other than what was highlighted.

Clear the field when the tool is switched away, or the highlight lingers.

### Rendering

`AbstractMenu.draw` currently only draws when the menu is selected, and takes a `ShapeRenderer`
already inside `begin(ShapeType.Line)` from `Main.draw()`. The highlight should draw whenever the
delete tool is active — overriding `draw` in `EditorMenu` is sufficient for that.

This does **not** mean gating on menu selection: `Menus.controls()` calls `controls()` on every
registered menu regardless of which one is selected, so `deleteControls()` (and the click it handles)
runs even while the editor menu is closed. If the highlight were gated on selection, a click could
delete something with nothing shown on screen. Draw it whenever `tool == DELETE`, independent of
`Menus.isSelected(this)`, so the highlight always matches what a click will do. Set the colour, draw,
and set it back:

```java
shapeRenderer.setColor(Color.RED);
targetShape.getEdges().forEach(line -> shapeRenderer.line(line.vector1, line.vector2));
shapeRenderer.line(cursor, centroid);
shapeRenderer.line(centroid.x - CROSS, centroid.y, centroid.x + CROSS, centroid.y);
shapeRenderer.line(centroid.x, centroid.y - CROSS, centroid.x, centroid.y + CROSS);
shapeRenderer.setColor(Color.WHITE);
```

`CROSS` on the order of `.08f` in world units (the viewport is `ExtendViewport(12, 8)`, so that is a
visible but small mark). The white solids are drawn by `Solids.draw` *before* menus in `Main.draw`,
so the red overdraws them — no z-fighting concern with `ShapeType.Line`.

### Maximum pick distance

Bounded at `MAX_PICK_DISTANCE = 2f` world units, compared as squared distance
(`centroid.dst2(cursor) > MAX_PICK_DISTANCE * MAX_PICK_DISTANCE`) so no per-frame `sqrt` is needed.

This item originally specified `10f`, derived from screen coverage: the viewport is
`ExtendViewport(12, 8)`, half the diagonal of that minimum world size is `sqrt(6² + 4²) ≈ 7.21`, and
`10f` covers everything visible plus a margin. That was settled the other way in practice. `10f` is
most of the visible world, so nearly every click lands on *something* and the bound stops doing the
job it exists for. `2f` makes the pick a proximity requirement instead: you click near the solid you
mean, and a stray click in empty space is a no-op with a status message rather than a delete several
units away. See
[the proposal's Decisions section](../../ideas/curve-solids/proposal.md#a-maximum-pick-distance-for-the-delete-tool)
for the full rationale.

Past the bound: no target, no highlight, no cursor line, and a click is a no-op that sets the status
line rather than deleting the nearest-but-distant solid.

### Sequence

```mermaid
sequenceDiagram
    participant U as User
    participant E as EditorMenu
    participant S as Solids
    participant W as PhysicsWorld
    U->>E: move cursor, delete tool active
    E->>S: getSolids&#40;&#41;
    E->>E: nearest centroid
    alt nearest within MAX_PICK_DISTANCE
        E->>E: draw red highlight + line
        U->>E: left click
        E->>S: destroySolid&#40;target&#41;
        S->>W: forgetSolid, destroyEntity, markTopologyDirty
        Note over W: next syncSolids does a full rebuild:<br/>EdgeBlockRefs recomputed,<br/>contact re-resolved per P1-01
        E->>E: setStatus&#40;"deleted - no undo"&#41;
    else nearest beyond MAX_PICK_DISTANCE, or no solids
        Note over E: no highlight, no line
        U->>E: left click
        E->>E: setStatus&#40;"nothing near the cursor..."&#41;
    end
```
