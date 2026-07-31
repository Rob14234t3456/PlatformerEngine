# P1-08 — Right-click actually discards, and commit becomes explicit

**Stage:** 0 · **Fixes:** LE3 · **Depends on:** [04](04-editor-tool-modes.md)

**Implementation note — the commit gesture deviates from the DoD below.** The commit key ended up being
"click the first buffered vertex, within `CLOSE_RADIUS` (`.2f` world units), with ≥2 vertices already
buffered" rather than right-click/`ENTER`. Reasons: `AbstractMenu.CONTROL_SELECT` is already `ENTER`
and cycles the tool via `super.controls()`, which runs before `EditorMenu`'s own handler, so an `ENTER`
commit would be silently shadowed whenever the F2 menu is open; and `Menus.controls()` already consumes
`ESCAPE` to close the menu before any menu's own `controls()` runs, with no deselect hook to hang a
discard on. Close-the-loop avoids both key collisions and matches
[the pen tool's](../part-2/05-pen-tool.md) commit gesture from the
[mockup](../../ideas/curve-solids/editor-mockup.html), so the polygon and pen tools end up sharing one
authoring gesture rather than diverging. Right-click still discards, unchanged from the DoD.

## Context

```java
if (Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)) {
    // discard the in-progress (possibly still empty) solid rather than
    // registering another empty placeholder solid
    currentSolid = null;
}
```

The comment describes discarding; the code drops a reference. `addVertexAtCursor` already registered
the solid with `Solids` on the **first** click, so right-clicking after one or two vertices leaves a
degenerate solid in the level permanently — and, before [05](05-delete-tool.md), with no way to
remove it.

Those degenerates get saved. `LevelSaver` filters on `getEdges().isEmpty()`, which is true only for a
**zero**-vertex solid. A one-vertex `Polygon2` yields one zero-length edge (`(i + 1) % 1 == 0`) and
serialises as a single point; a two-vertex solid yields two opposite degenerate edges that the sweep
will happily collide with from one side.

The underlying design problem is that there is no notion of *commit*. A solid becomes part of the
level on the first click and is never subsequently confirmed, so "discard" has nothing to discard
from. [Part 2's pen tool](../part-2/05-pen-tool.md) fixes this by construction — nothing is registered
until the loop closes — and this item brings the polygon tool to the same model, which is also what
[07](07-winding-indicator.md) needs a commit point for.

## Scope

### In scope

- Buffer the in-progress polygon's vertices in `EditorMenu` rather than registering a `Solid` on the
  first click.
- An explicit commit (right-click, or `ENTER`) that creates and registers the solid.
- An explicit discard (`ESC`) that throws the buffer away.
- Reject a commit with fewer than three vertices, with status-line feedback.

### Out of scope

- Removing degenerate solids from level files that already contain them.
- Hardening `LevelSaver`'s filter. It should probably reject fewer-than-three-vertex solids too — but
  that is a defence-in-depth change to a different file with its own tests, and belongs with
  [11](11-save-base-shape.md).
- Curve authoring.

## Definition of done

- Clicking once with the polygon tool registers **nothing** with `Solids`.
- Right-click (or `ENTER`) with ≥3 buffered vertices creates exactly one solid with those vertices in
  order, and clears the buffer.
- Right-click with 0–2 buffered vertices creates nothing and sets the status line to something like
  `need at least 3 vertices`.
- `ESC` clears the buffer without creating anything. Note `Menus.CONTROL_CLOSE_MENU` is already
  `Input.Keys.ESCAPE` and deselects the menu — decide and document which wins. Recommended: let the
  menu-close win, and have `discardInProgress()` run when the tool is deselected, so both behaviours
  are consistent and there is no new key contention.
- Switching tools discards the buffer (already the hook from [04](04-editor-tool-modes.md)).
- `EditorMenuTest`'s `rightClickDiscardsTheCurrentSolidSoTheNextVertexStartsANewOne` is **rewritten**,
  not deleted — it currently asserts two solids exist after a right-click between placements, which
  is the exact bug. The replacement asserts *zero* solids after that sequence, and one solid after a
  full three-vertex commit.
- New test: committing two separate polygons in sequence produces two solids in creation order with
  the right vertices each.

## Implementation details

### Buffer

```java
private final List<Vector2> pendingVertices = new ArrayList<>();
```

Store copies (`cursor.cpy()`), not the `Vector2` returned by `viewport.unproject` — `unproject`
mutates and returns its argument, and the tests mock it to return a single shared instance, so
storing the reference would give you N aliases of the same point. This is a real trap and worth a
comment.

### Commit

```java
private void commitPolygon() {
    if (pendingVertices.size() < 3) {
        setStatus("need at least 3 vertices - discarded");
        pendingVertices.clear();
        return;
    }
    Solid solid = Solids.createSolid();
    pendingVertices.forEach(solid::addVertex);
    pendingVertices.clear();
    setStatus("placed solid with " + ... + " vertices");
}
```

`setStatus` comes from [09](09-menu-status-line.md); if that has not landed, `System.out.println` is
an acceptable placeholder but should be marked `// TODO P1-09`.

This is where [07](07-winding-indicator.md)'s auto-reverse hooks in — after `addVertex`, before the
method returns.

### `currentSolid` goes away

With the buffer, `currentSolid` has no remaining purpose. Delete the field rather than leaving it
`null`-valued; a half-migrated version where both exist is how the "which one is the truth" bug in
`Particle`'s velocity field (see its javadoc) happened.

### Interaction with `Solids.createSolid`

`createSolid()` calls `registerSolid`, which calls `markTopologyDirty()`. With the buffer, that now
happens once per polygon instead of once per vertex — a small, free reduction in rebuilds. Mention it
in the commit message; do not build anything on it.
