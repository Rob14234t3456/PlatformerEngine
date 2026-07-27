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
        +controls()
        +draw(Batch, Viewport, ShapeRenderer, BitmapFont)
        +addOption(MenuOption)
        +getPointedOption() MenuOption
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
        -boolean placeSolidMode
        -Solid currentSolid
        +addVertexAtCursor()
    }
    class FilesIOMenu {
        +static String DEFAULT_SAVE_FILENAME
    }

    AbstractMenu <|-- DebuggerMenu
    AbstractMenu <|-- EditorMenu
    AbstractMenu <|-- FilesIOMenu
    AbstractMenu "1" *-- "*" MenuOption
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
        alt this menu is selectedMenu
            AM->>GDX: UP/DOWN just pressed?
            AM->>AM: increment/decrement optionPointer (wraps via floorMod)
            AM->>GDX: ENTER just pressed?
            AM->>Opt: getPointedOption().runAction()
            Opt->>Opt: clickAction.run()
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
| `EditorMenu` | `F2` | "Place solids: True/False" toggle. While enabled: **left-click** adds a vertex to the current polygon at the cursor's world position; **right-click** finalizes the current polygon and starts a new one via `Solids.createSolid()` |
| `FilesIOMenu` | `F3` | "Save Level" / "Load Level" (both hardcoded to `tmp.csv`, see [level-format-and-io.md](level-format-and-io.md)), plus one auto-generated "loadLevel: `<name>`" option per subdirectory of `assets/levels/` |

Read-only rows like "Player x:"/"Player y:" in `DebuggerMenu` are implemented by giving the `MenuOption` a
no-op `Runnable` (`AbstractMenu::doNothing`) — there's no dedicated "display-only" option type, so a
public `doNothing()` method exists on `AbstractMenu` purely to be passed around as a placeholder action.

## Layout

Menus are positioned with a handful of instance/constant fields on `AbstractMenu`: a fixed `x`/`y` origin
(`0.5, 0.5` world units from the top-left of the current viewport), `ROW_SPACING`/`ROW_HEIGHT` (both
`0.2`), and a hardcoded `getDisplayWidth()` of `4` world units. There is no auto-sizing to fit the longest
option's rendered text width, and no support for more than one menu being visible at once (e.g. an overlay
combining the debugger readout with the editor controls).
