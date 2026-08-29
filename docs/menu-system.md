# Menu System

The engine has a small, self-registering menu framework used for the debug overlay and the in-game level
editor UI. There is no "real" HUD/UI toolkit here (no Scene2D) — menus are drawn as simple translucent
rectangles with `BitmapFont` rows via `ShapeRenderer`/`Batch`.

## Class overview

```mermaid
classDiagram
    class Menus {
        <<static>>
        +static int CONTROL_CLOSE_MENU
        -static List~AbstractMenu~ menus
        -static AbstractMenu selectedMenu
        +static selectMenu(AbstractMenu)
        +static isSelected(AbstractMenu) bool
        +static controls()
        +static drawShapes(...)
        +static drawText(...)
        +static addMenu(AbstractMenu)
    }
    class AbstractMenu {
        <<abstract>>
        -int CONTROL_TOGGLE
        -List~MenuOption~ menuOptions
        -int optionPointer
        -String status
        -GlyphLayout layout
        +controls()
        +drawShapes(Viewport, ShapeRenderer, BitmapFont)
        +drawText(Batch, Viewport, BitmapFont)
        +addOption(MenuOption)
        +getPointedOption() MenuOption
        #setStatus(String)
        +doNothing()
    }
    class MenuOption {
        <<record>>
        +Supplier~String~ displayText
        +Runnable clickAction
        +runAction()
    }
    class DebuggerMenu {
        +bringPlayerToCursor()
        +screenshot()
    }
    class EditorMenu {
        -EditorTool tool
        -List~Vector2~ pendingVertices
        -Solid deleteTarget
        -Polygon2 deleteTargetShape
        -Vector2 deleteTargetCentroid
        -Vector2 deleteCursor
        +cycleTool()
        +discardInProgress()
        +canCloseAt(Vector2) bool
        +commitPolygon()
        +cursorWorldPosition() Vector2
        +deleteControls()
        +findDeleteTarget()
        +drawShapes(Viewport, ShapeRenderer, BitmapFont)
    }
    class EditorTool {
        <<enumeration>>
        NONE
        POLYGON
        DELETE
        ZONE
        +getDisplayName() String
        +next() EditorTool
    }
    class FilesIOMenu {
        +static String DEFAULT_SAVE_FILENAME
    }

    AbstractMenu <|-- DebuggerMenu
    AbstractMenu <|-- EditorMenu
    AbstractMenu <|-- FilesIOMenu
    AbstractMenu "1" *-- "*" MenuOption
    EditorMenu --> EditorTool : active mode
    Menus "1" o-- "*" AbstractMenu : registry
    AbstractMenu ..> Menus : self-registers in constructor
```

`AbstractMenu`'s constructor calls `Menus.addMenu(this)` directly — every subclass registers itself into
the global `Menus` registry the moment it's constructed, without `Main` (or anyone else) needing to hold
or wire up a reference.

## Input routing

Only one menu can be "selected" (open) at a time, tracked as a single static `AbstractMenu selectedMenu`
reference in `Menus`. Every registered menu still gets its `controls()` called every frame — that's how a
closed menu notices its own toggle key being pressed.

```mermaid
sequenceDiagram
    participant GDX as Input
    participant Menus
    participant AM as AbstractMenu (e.g. EditorMenu)
    participant Opt as MenuOption

    Note over Menus: Menus.controls() runs once per frame, for ALL menus

    GDX->>Menus: ESC pressed?
    Menus->>Menus: selectedMenu = null

    loop for each registered menu
        Menus->>AM: controls()
        AM->>GDX: toggle key just pressed?
        AM->>Menus: selectMenu(this)
        AM->>AM: setStatus("")
        alt this menu is selectedMenu
            AM->>GDX: UP/DOWN just pressed?
            AM->>AM: increment/decrement optionPointer (wraps via floorMod)
            AM->>GDX: ENTER just pressed?
            AM->>Opt: getPointedOption().runAction()
            Opt->>Opt: clickAction.run()
            Opt-->>AM: RuntimeException
            AM->>AM: setStatus(message), printStackTrace()
        end
    end
```

Drawing follows the same "ask every menu, only the selected one renders" pattern, but split across two
passes: `Menus.drawShapes(...)` and `Menus.drawText(...)` each call the matching method on every
registered menu, and both `AbstractMenu.drawShapes` and `AbstractMenu.drawText` early-out unless
`Menus.isSelected(this)`. `EditorMenu` overrides `drawShapes` to render its active tool's affordance
*outside* that gate — see [Editor tool modes](#editor-tool-modes) for why.

The split exists because a `ShapeRenderer` and a `Batch` cannot be interleaved: each one's `begin()`
binds its own shader and never restores the other's, so anything the `Batch` has queued flushes with the
shape shader still bound and comes out as untextured white boxes. `Main.draw` brackets one shape pass and
one batch pass, and every menu contributes to each in turn.

Menus draw in HUD space, not world space. `Main` keeps a second `ExtendViewport(12, 8)` — `hudViewport` —
that is never moved or zoomed, and `Main.drawHud` applies it and passes it to `Menus.drawShapes` /
`Menus.drawText` after the three world passes have finished. The render loop is therefore five passes:
world filled shapes, world line shapes, world sprite batch, then the HUD line pass and HUD batch pass.
Because the HUD viewport stays fixed, the layout origin and the `.0066f` font scale keep matching the
12×8 window no matter what the world camera does.

## The three menus

| Menu | Toggle key | Options |
|---|---|---|
| `DebuggerMenu` | `F1` | Player X (read-only), Player Y (read-only), "Bring player to cursor" (teleport to mouse in world space), "Screenshot" (writes `screenshots/screenshot1.png` via `Gdx.files.external`), "Wireframe: on/off" (toggles the edge/arrowhead overlay drawn over the solid fill, off by default) |
| `EditorMenu` | `F2` | A "Tool: None/Polygon/Delete/Zone" row that cycles through `EditorTool` on `ENTER`, followed by three rows that edit the selected camera zone ("Zone bias", "Zone zoom", "Zone zoom control" — see [The zone tool](#the-zone-tool)). Mouse input is dispatched per tool (see below). Also renders the active tool's affordance — the polygon preview, the delete highlight or the zone outlines — independent of whether this menu is open (see [Editor tool modes](#editor-tool-modes)) |
| `FilesIOMenu` | `F3` | "Save Level" / "Load Level" (both hardcoded to `tmp.csv`, see [level-format-and-io.md](level-format-and-io.md)), plus one auto-generated "loadLevel: `<name>`" option per subdirectory of `assets/levels/` |

### Editor tool modes

`EditorMenu` is modal: `EditorMenu.controls()` calls `super.controls()` (menu navigation) and then
dispatches to a per-tool handler on an exhaustive `switch` over `EditorTool` — no `default` branch, so
adding a tool to the enum is a compile error at the dispatch site rather than a silently ignored mode.

| Tool | Left click | Right click |
|---|---|---|
| `None` | nothing | nothing |
| `Polygon` | buffers a vertex at the cursor's world position — unless the cursor is within `CLOSE_RADIUS` of the buffer's *first* vertex and at least 2 vertices are already buffered, in which case it **closes the loop**: creates the `Solid` via `Solids.createSolid()` and registers it with the buffered vertices, in order (see below) | discards the buffer; nothing was ever registered, so there is nothing left behind |
| `Delete` | destroys the highlighted target via `Solids.destroySolid`, or is a no-op with a status message when nothing is in pick range | nothing |
| `Zone` | press-drag-release draws a new `CameraZone` over the dragged rectangle; a drag too small to be a zone instead *selects* the zone under the release point (see below) | deletes the zone under the cursor |

Nothing reaches `Solids` — and therefore nothing reaches the `EdgeTable` or a saved level file — until the
loop closes. This is [P1-08](backlog/part-1/08-discard-in-progress-solid.md): right-clicking mid-polygon,
or switching tools mid-polygon, now genuinely discards, because there was never anything registered to
discard. `ENTER` and `ESC` are deliberately **not** commit/discard keys for this tool — `ENTER` is already
`AbstractMenu.CONTROL_SELECT` (cycles the tool) and `ESC` is already consumed by `Menus.controls()` to
close the menu, both before `EditorMenu`'s own `controls()` runs, so binding either here would either be
shadowed or collide. The polygon tool's commit gesture instead matches
[the pen tool's](backlog/part-2/05-pen-tool.md) close-the-loop click, per the
[mockup](ideas/curve-solids/editor-mockup.html).

Switching tools runs `discardInProgress()` *before* the new tool becomes active, so in-progress state
cannot survive a switch — otherwise placing two vertices, cycling away and back, then placing a third
would silently continue the old polygon with nothing in the UI to show it. `discardInProgress()` also
clears the delete-tool's target fields, so the highlight cannot linger past a tool switch.

`cursorWorldPosition()` is the single place the world-space cursor is read
(`viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()))`). It allocates a `Vector2` per
call because `unproject` mutates and returns its argument; that is deliberate, since the tests mock
`unproject` to return a shared instance and a scratch field would make the mocking misleading.

#### The polygon tool's rubber-band preview

Since [P1-08](backlog/part-1/08-discard-in-progress-solid.md), an in-progress polygon is not a `Solid` —
it is `pendingVertices`, a plain buffer that nothing is registered with `Solids` from until commit. That
means `Solids.drawWireframe` has no `EdgeTable` rows for it at all, so `drawPolygonPreview` is the *only* thing
that makes the shape visible while it is being drawn, and it has to draw three distinct things:

- The **buffered edges** — the segments already implied by consecutive placed vertices (`v0`–`v1`,
  `v1`–`v2`, …). Without these a 3+-vertex polygon would show only its vertex crosses and the two lines
  to the cursor while it is being drawn, since there is no registered solid for `Solids` to render
  them from. `static List<Line2> bufferedEdges(List<Vector2> placedVertices)` decides this — pure and
  package-private, like `previewSegments` below — and deliberately does not close back to the first
  vertex; that edge does not exist until commit.
- The **aiming and closing lines** to the cursor — from the last placed vertex, and from the cursor back
  to the first vertex — so the polygon that would exist on the next click is fully enclosed on screen.
  Decided by `static List<Line2> previewSegments(List<Vector2> placedVertices, Vector2 cursor)`, also
  pure and package-private. It returns nothing for an empty polygon, and for a single vertex returns only
  the aiming line, since the closing line would be that same segment reversed.
- A small **cross** on each committed vertex, the only way a double-placed vertex is visible at all.

`polygonControls()` caches the frame's cursor in `polygonCursor`, for the same reason the delete tool
caches its pick (below), and a buffered vertex is a *copy* of it so a placed vertex never aliases live
cursor state.

Colour carries the distinction, per the
[visual language](../ideas/curve-solids/proposal.md#visual-language): the buffered edges are drawn in a
**translucent white** (`PENDING_EDGE_COLOUR`, alpha `.55f` — the mockup's "committed, not yet closed"),
while the aiming/closing lines and the crosses are **opaque white** (live/provisional), set explicitly
rather than left to the default, because `AbstractMenu`'s background leaves the colour at a translucent
white while the menu is open. Grey (committed-loop geometry with handles) belongs to the pen tool and is
not used here.

**Green** marks the close-the-loop affordance: once at least 2 vertices are buffered, `drawPolygonPreview`
draws a small ring (`CLOSE_RING_RADIUS`) around the first vertex whenever the cursor is within
`CLOSE_RADIUS` of it — the same predicate `polygonControls()` uses to decide whether the next click
closes the loop, so the ring can never promise a click that would miss. `CLOSE_RADIUS` (`.2f` world
units) and the ring's smaller-than-hitbox ratio both come from the
[mockup](../ideas/curve-solids/editor-mockup.html)'s `CLOSE_RADIUS`/`CLOSE_RADIUS * 1.6`, scaled from its
1600px canvas to this engine's `ExtendViewport(12, 8)`.

The stale-closing-edge artifact that used to sit alongside the preview — because the in-progress polygon
was a registered `Solid` and `Solids.drawWireframe` rendered its wrapping edge too — is gone: nothing reaches
the `EdgeTable` until the loop closes, so there is nothing for `Solids` to render early.

#### The delete tool's pick and highlight

`deleteControls()` runs once per frame while `Tool: Delete` is active, before `draw()`. It reads the
cursor, then calls `findDeleteTarget()`, which walks `Solids.getInstance().getSolids()` once: for each
solid it takes `getShape()` — position-transformed, so the pick tracks a moving `OscillatingSquare` —
skips it if it has no vertices (defence-in-depth against a legacy level file saved before
[P1-08](backlog/part-1/08-discard-in-progress-solid.md); the editor itself cannot produce one any more),
and computes the **vertex mean** of what remains. This is deliberately the vertex mean and not the area
centroid — they differ for a polygon with unevenly distributed vertices, and the vertex mean both is
cheaper and tracks where a hand-drawn polygon's author actually clicked. The nearest mean to the cursor
becomes the target, unless it is farther than `MAX_PICK_DISTANCE` (`2f` world units, compared as
squared distance to skip a per-frame `sqrt`) — see
[the backlog item](backlog/part-1/05-delete-tool.md#maximum-pick-distance) for why `2f`. Past that
bound, or with nothing to target at all, `deleteTarget` stays `null`.

The pick, its shape, and its centroid are cached in fields and read back by `draw()` and by the click
handler — never recomputed in `draw()`, or the highlight and a same-frame click could disagree about
which solid is being deleted. A left click either destroys `deleteTarget` and sets the status to
`"deleted - no undo"`, or — when there is no target — sets it to `"nothing to delete"` (empty level) or
`"nothing near the cursor - nothing deleted"` (something exists but nothing is in range).

`EditorMenu` overrides `drawShapes()` to render the highlight (target edges in red, a red cursor-to-centroid
line, a small red cross on the centroid) whenever `tool == EditorTool.DELETE` and a target exists —
**not** gated on `Menus.isSelected(this)`. That is a deliberate deviation from how every other menu
draws: `Menus.controls()` calls `controls()` on every registered menu regardless of which one is
selected, so `deleteControls()` — and the click it handles — runs even while the editor menu is closed.
Gating the highlight on selection would let a click delete something with nothing shown on screen. The
same reasoning covers the polygon preview, so the override dispatches on the same exhaustive `switch`
over `EditorTool` that `controls()` uses — again with no `default`, so a new tool is a compile error at
the draw site rather than a mode that silently renders nothing.

### The zone tool

`Tool: Zone` authors the `CameraZone` entities that [camera-system.md](camera-system.md) describes, so
zones can be placed in-game instead of hand-edited into `properties.json`.

Creation is a press-drag-release gesture, not a two-click one: `zoneControls()` records the world
position on `isButtonJustPressed(LEFT)` and commits when the button is no longer held. The committed
rectangle is normalised — the origin is the componentwise minimum of the two corners and the extents
are absolute — so dragging right-to-left or bottom-to-top produces the same zone as the forward drag.
A drag whose area falls below `MIN_ZONE_AREA` is *not* committed; a click, or a jittered near-click,
would otherwise leave a degenerate zone that is impossible to see and impossible to right-click off.
That sub-threshold gesture is instead read as a selection: it selects the zone under the release point
if there is one, and reports `"too small - no zone created"` if there is not.

Exactly one zone is selected at a time — the one just drawn or just clicked — and it is the target of
the three value rows below the tool row. Each row cycles its field through a fixed list of steps and
then through an `unset` position, which is what clears `hasVerticalBias` / `hasZoom` and returns the
zone to inheriting the global value. `Zone zoom control` toggles `ZoomControl.UPHOLD`/`OVERRIDE`.
Selection is deliberately not persisted: `discardInProgress()` clears it along with the in-progress
drag, so a tool switch cannot leave a stale zone wired to the value rows.

Right-clicking deletes the zone under the cursor immediately, with the status line saying so — there is
no undo, and dragging or resizing an existing zone is not supported yet. Both are follow-up work.

`drawZones()` renders every zone as an outline in the editor's `ShapeRenderer` pass, the selected one in
a distinct colour, plus a live outline of the in-progress drag. Like the polygon preview and the delete
highlight it is not gated on `Menus.isSelected(this)`, for the same reason: the click that creates or
deletes a zone runs while the menu is closed, so the outlines must be visible then too.

Zones reach disk through `LevelPropertiesSaver.saveZonesToFile`, the first *write* path for
`properties.json`. It is read-modify-write, not a fresh serialisation: it parses the existing file,
replaces only the `zones` key and writes the rest back untouched, so properties the editor does not
model survive a save. A level with no zones and no existing properties file is left without one rather
than gaining an empty stub. `FilesIOMenu`'s existing "Save Level" option writes solids and zones
together; there is no separate save-zones action.

### Status line and failing actions

`AbstractMenu` keeps a single `String status`, set by subclasses through `protected setStatus(String)`
and rendered as an extra row below the options whenever it is non-blank. It is indented to `x + .1f`
rather than the options' `x + .5f`, so it reads as a message rather than as an option the pointer can
never reach. It persists until it is replaced or the menu's toggle key is pressed again — there is no
timed expiry and no general toast/notification system.

`controls()` wraps `getPointedOption().runAction()` in a `try`/`catch (RuntimeException)` that routes
the exception's message (or its class name, when the message is null) into the status line and prints
the stack trace to stderr. Without it, a `LevelLoader.loadLevel` on a missing file would propagate out
of the render loop and take the application down. The catch deliberately lives here rather than inside
`MenuOption.runAction()`: this is the only caller with somewhere to display the message, and wrapping
the record would swallow failures for every other caller, tests included. `Error` is not caught — an
`OutOfMemoryError` should still end the process.

Read-only rows like "Player x:"/"Player y:" in `DebuggerMenu` are implemented by giving the `MenuOption` a
no-op `Runnable` (`AbstractMenu::doNothing`) — there's no dedicated "display-only" option type, so a
public `doNothing()` method exists on `AbstractMenu` purely to be passed around as a placeholder action.

## Layout

Menus are positioned with a handful of instance/constant fields on `AbstractMenu`: a fixed `x`/`y` origin
(`0.5, 0.5` world units from the top-left of the HUD viewport) and `ROW_SPACING`/`ROW_HEIGHT` (both
`0.2`).

The background box sizes itself to its contents. `getDisplayHeight()` counts the options plus the status
row when the status is non-blank; `getDisplayWidth(BitmapFont)` measures every option's current display
text — and the status — with a reused per-instance `GlyphLayout`, and returns the widest plus `1` world
unit of indent and trailing pad, with a floor of `4` so short menus keep the appearance they had when the
width was hardcoded. The font scale (`.0066f`) and the `ExtendViewport(12, 8)` are such that
`layout.width` already comes back in world units, so no conversion is needed. Measuring needs the font,
which `AbstractMenu` does not hold — it is threaded from `drawShapes` through to `drawBackground`.

There is still no support for more than one menu being visible at once (e.g. an overlay combining the
debugger readout with the editor controls).
