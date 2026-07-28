# P1-04 — Tool modes in `EditorMenu`

**Stage:** 0 · **Blocks:** [05](05-delete-tool.md), [06](06-rubber-band-preview.md),
[07](07-winding-indicator.md), [08](08-discard-in-progress-solid.md)

## Context

[`EditorMenu`](../../../core/src/main/java/bob/platformer/engine/menu/levelEditor/EditorMenu.java) has a
single `boolean placeSolidMode` and one `MenuOption` that flips it. Left click appends a vertex,
right click drops the in-progress reference. That is the whole editor.

Part 1 adds a delete tool and Part 2 adds a pen tool, and both are *modal* — the same left click means
something different depending on which is active. A second and third boolean would give four states,
two of which are meaningless. This item replaces the boolean with an explicit mode before anything
else needs to branch on it, so that delete and pen are each a small addition rather than each being
half a refactor.

The menu framework itself already supports what is needed (`Menus` swaps between menus, `AbstractMenu`
renders a pointer and runs an action on `ENTER`) — this is about `EditorMenu`'s own state, not about
the menu system.

## Scope

### In scope

- An `EditorTool` enum: `NONE`, `POLYGON`, `DELETE`. (`PEN` is added by
  [part-2/05](../part-2/05-pen-tool.md); do not add a dead constant now.)
- A single cycling `MenuOption` showing the active tool, replacing the boolean toggle.
- A `controls()` that dispatches to a per-tool handler.
- Whatever per-tool state exists (`currentSolid` for polygon) moved so that switching tools cannot
  leave it dangling.

### Out of scope

- Delete behaviour, pen behaviour, previews, winding — each is its own item.
- Mouse-driven menu row selection. The mockup has it; the engine's `AbstractMenu` is keyboard-driven
  (`UP`/`DOWN`/`ENTER`) and changing that is a menu-system decision, not an editor one.
- Rebinding keys or adding number-key shortcuts.

## Definition of done

- `EditorMenu` has no `boolean placeSolidMode`.
- The menu row reads `Tool: None` / `Tool: Polygon` / `Tool: Delete` and cycles on `ENTER`.
- Switching *away* from a tool discards its in-progress state (see below).
- `EditorMenuTest` updated: the existing
  `placeSolidsToggleOptionDefaultsToOffAndFlipsOnClick` and
  `leftClickInPlaceModeAddsAVertexAtTheUnprojectedWorldPosition` are rewritten against the enum, and
  a new test asserts the cycle wraps `NONE → POLYGON → DELETE → NONE`.
- New test: with `Tool: None`, a left click does nothing at all —
  `Solids.getInstance().getSolids()` stays empty.
- `docs/menu-system.md` updated.

## Implementation details

```java
public enum EditorTool {
    NONE("None"),
    POLYGON("Polygon"),
    DELETE("Delete");
    // displayName, plus next() using values()[(ordinal() + 1) % values().length]
}
```

Put it in `bob.platformer.engine.menu.levelEditor` next to `EditorMenu` — it is editor UI vocabulary,
not engine vocabulary, and nothing outside the editor should be branching on it.

```java
private EditorTool tool = EditorTool.NONE;

public EditorMenu(Viewport viewport) {
    super(Input.Keys.F2);
    this.viewport = viewport;
    addOption(new MenuOption(() -> "Tool: " + tool.displayName(), this::cycleTool));
}

private void cycleTool() {
    setTool(tool.next());
}

private void setTool(EditorTool next) {
    discardInProgress();   // see below
    tool = next;
}

@Override
public void controls() {
    super.controls();
    switch (tool) {
        case POLYGON -> polygonControls();
        case DELETE  -> deleteControls();   // added by P1-05; no-op stub until then
        case NONE    -> { }
    }
}
```

### Discarding on switch

`currentSolid` must not survive a tool switch — otherwise placing two vertices, switching to delete
and back, then placing a third silently continues the *old* polygon, which is invisible in the UI and
impossible to reason about. `discardInProgress()` is the same hook
[08](08-discard-in-progress-solid.md) needs for right-click, so define it here as a single method
even though its body is one line today:

```java
private void discardInProgress() {
    currentSolid = null;
}
```

[08](08-discard-in-progress-solid.md) fills in the part that actually removes the degenerate solid.

### Cursor position

`polygonControls()` and `deleteControls()` both need the world cursor. Hoist the existing
`viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()))` into one
`private Vector2 cursorWorldPosition()`. Note it allocates a `Vector2` per call — fine at UI rates,
and `unproject` mutates its argument in place so the allocation is not avoidable without a scratch
field. Do not add a scratch field; the tests mock `unproject` to return a shared instance and a
scratch field would make that mocking misleading.
