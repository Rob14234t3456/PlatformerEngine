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
        +static draw(...)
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
        +draw(Batch, Viewport, ShapeRenderer, BitmapFont)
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
        -Solid currentSolid
        +cycleTool()
        +discardInProgress()
        +addVertexAtCursor()
        +cursorWorldPosition() Vector2
    }
    class EditorTool {
        <<enumeration>>
        NONE
        POLYGON
        DELETE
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

Drawing follows the same "ask every menu, only the selected one renders" pattern: `Menus.draw(...)` calls
`draw(...)` on every registered menu, and each `AbstractMenu.draw` early-outs unless
`Menus.isSelected(this)`.

## The three menus

| Menu | Toggle key | Options |
|---|---|---|
| `DebuggerMenu` | `F1` | Player X (read-only), Player Y (read-only), "Bring player to cursor" (teleport to mouse in world space), "Screenshot" (writes `screenshots/screenshot1.png` via `Gdx.files.external`) |
| `EditorMenu` | `F2` | One "Tool: None/Polygon/Delete" row that cycles through `EditorTool` on `ENTER`. Mouse input is dispatched per tool (see below) |
| `FilesIOMenu` | `F3` | "Save Level" / "Load Level" (both hardcoded to `tmp.csv`, see [level-format-and-io.md](level-format-and-io.md)), plus one auto-generated "loadLevel: `<name>`" option per subdirectory of `assets/levels/` |

### Editor tool modes

`EditorMenu` is modal: `EditorMenu.controls()` calls `super.controls()` (menu navigation) and then
dispatches to a per-tool handler on an exhaustive `switch` over `EditorTool` — no `default` branch, so
adding a tool to the enum is a compile error at the dispatch site rather than a silently ignored mode.

| Tool | Left click | Right click |
|---|---|---|
| `None` | nothing | nothing |
| `Polygon` | adds a vertex to the current polygon at the cursor's world position, creating the `Solid` via `Solids.createSolid()` on the first vertex | drops the in-progress solid reference |
| `Delete` | nothing yet — stub for the delete tool | nothing yet |

Switching tools runs `discardInProgress()` *before* the new tool becomes active, so in-progress state
cannot survive a switch — otherwise placing two vertices, cycling away and back, then placing a third
would silently continue the old polygon with nothing in the UI to show it.

`cursorWorldPosition()` is the single place the world-space cursor is read
(`viewport.unproject(new Vector2(Gdx.input.getX(), Gdx.input.getY()))`). It allocates a `Vector2` per
call because `unproject` mutates and returns its argument; that is deliberate, since the tests mock
`unproject` to return a shared instance and a scratch field would make the mocking misleading.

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
(`0.5, 0.5` world units from the top-left of the current viewport) and `ROW_SPACING`/`ROW_HEIGHT` (both
`0.2`).

The background box sizes itself to its contents. `getDisplayHeight()` counts the options plus the status
row when the status is non-blank; `getDisplayWidth(BitmapFont)` measures every option's current display
text — and the status — with a reused per-instance `GlyphLayout`, and returns the widest plus `1` world
unit of indent and trailing pad, with a floor of `4` so short menus keep the appearance they had when the
width was hardcoded. The font scale (`.0066f`) and the `ExtendViewport(12, 8)` are such that
`layout.width` already comes back in world units, so no conversion is needed. Measuring needs the font,
which `AbstractMenu` does not hold — it is threaded from `draw` through to `drawBackground`.

There is still no support for more than one menu being visible at once (e.g. an overlay combining the
debugger readout with the editor controls).
