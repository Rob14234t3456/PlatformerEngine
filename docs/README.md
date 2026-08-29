# PlatformerEngine Documentation

PlatformerEngine is a small [libGDX](https://libgdx.com/) 2D platformer prototype. It combines:

- A **particle-based physics model** where the player is swept along a trajectory line each frame and
  collided against arbitrary convex/concave polygon "solids" (see [physics-and-collision.md](physics-and-collision.md)).
- An **in-game level editor and debug overlay**, built on a small custom menu framework
  (see [menu-system.md](menu-system.md)).
- A **CSV-based level format** for saving and loading the polygons that make up a level
  (see [level-format-and-io.md](level-format-and-io.md)).
- A standard **libGDX/Gradle multi-module layout** (`core` + `lwjgl3`)
  (see [build-and-modules.md](build-and-modules.md)).

## Contents

| Doc | Covers |
|---|---|
| [architecture.md](architecture.md) | High-level module map, runtime component graph, main game loop |
| [physics-and-collision.md](physics-and-collision.md) | `Particle`/`Player`/`Solid` physics, collision detection algorithm |
| [data-model.md](data-model.md) | The data-driven physics core: `FloatTable`-backed particle/edge tables, the ECS join between gameplay objects and rows, and how `Solid`s get flattened into edges |
| [camera-system.md](camera-system.md) | The follow camera: `PlayerCamera`'s update pipeline, deadzone/look-ahead/free-look, `CameraTarget` and `CameraZone` |
| [menu-system.md](menu-system.md) | `AbstractMenu`/`Menus`/`MenuOption`, the Debugger/Editor/FilesIO menus |
| [level-format-and-io.md](level-format-and-io.md) | The `solids.csv` format, save/load flows |
| [build-and-modules.md](build-and-modules.md) | Gradle module layout, build & run commands, asset pipeline |
| [code-review-report.md](code-review-report.md) | Known bugs and architectural smells found while documenting the codebase |
| [ideas/](ideas/) | Design notes for features that are **proposed, not implemented** — see [ideas/curve-solids/proposal.md](ideas/curve-solids/proposal.md), with the work broken down under [backlog/](backlog/), and [ideas/player-camera/proposal.md](ideas/player-camera/proposal.md), broken down under [backlog/camera/](backlog/camera/) — that one **has** since been implemented, and is documented as built in [camera-system.md](camera-system.md) |

## Quick orientation

The whole game is driven by [`Main`](../core/src/main/java/bob/platformer/engine/Main.java), a libGDX
`ApplicationAdapter`. Each frame it runs `input()` → `logic()` → `draw()`, delegating to a handful of
static/singleton managers:

- `Menus` — routes keyboard input to whichever debug/editor menu is open and draws it.
- `Player` (a singleton `Particle`) — physics-driven player character.
- `Solids` — the global registry of collidable polygons (`Solid`, `OscillatingSquare`) making up the level.
- `LevelLoader` / `LevelSaver` — read/write `Solids` to/from `assets/levels/<name>/solids.csv`.

See [architecture.md](architecture.md) for the full picture, including diagrams.

> **Read this alongside the code review:** several diagrams below link to entries in
> [code-review-report.md](code-review-report.md) where the documented behavior is actually a bug rather
> than an intentional design choice. Those call-outs are marked with ⚠️.
