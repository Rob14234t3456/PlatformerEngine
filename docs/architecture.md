# Architecture

## Module layout

The project is a standard `gdx-liftoff`-generated Gradle multi-module build with two subprojects.

```mermaid
graph LR
    subgraph lwjgl3 ["lwjgl3 (desktop launcher)"]
        Lwjgl3Launcher
        Packer
        StartupHelper
    end

    subgraph core ["core (shared game logic)"]
        Main
        Menus["menu.*"]
        Physics["objects.particles.*"]
        Solids["objects.solids.*"]
        Files["files.*"]
        Geometry["util.geometry.*"]
    end

    Lwjgl3Launcher -->|"new Main()"| Main
    StartupHelper -.->|"JVM bootstrap (macOS / Windows workarounds)"| Lwjgl3Launcher
    Packer -.->|"offline tool: packs assets/sprites into assets/packs"| Geometry
    Main --> Menus
    Main --> Physics
    Main --> Solids
    Menus --> Files
    Physics --> Solids
    Solids --> Geometry
    Physics --> Geometry
```

- **`core`** has no dependency on any windowing backend; it only depends on `gdx` (the libGDX API) and Lombok.
- **`lwjgl3`** depends on `core` and the LWJGL3 backend, and is the only module that is actually run
  (`lwjgl3:run` / the built jar). There is no Android/HTML/iOS backend module in this project.
- `Packer` is a standalone `main()` utility (not wired into any Gradle task) that regenerates the sprite
  texture atlas in `assets/packs/pack.atlas` from `assets/sprites/`. See [build-and-modules.md](build-and-modules.md).

## Runtime component graph

Everything is wired together inside `Main.create()`. Most managers (`Menus`, `Solids`) are static
registries or singletons rather than objects passed around explicitly, so the diagram below shows the
*effective* dependency graph, not just constructor parameters.

```mermaid
graph TD
    Main["Main (ApplicationAdapter)"]

    Main -->|construct + drive per-frame| Menus["Menus (static registry)"]
    Menus -->|controls/draw dispatch| AbstractMenu

    AbstractMenu <|.. DebuggerMenu
    AbstractMenu <|.. EditorMenu
    AbstractMenu <|.. FilesIOMenu

    DebuggerMenu -->|reads position, teleports player, screenshots| Player
    EditorMenu -->|places vertices on| Solids["Solids (static registry)"]
    FilesIOMenu -->|Save/Load buttons| LevelSaver
    FilesIOMenu -->|Save/Load buttons| LevelLoader

    Main -->|"player.controls() / draw()"| Player["Player (singleton Particle)"]
    Main -->|"syncSolids() / step(delta)"| PhysicsWorld["PhysicsWorld (singleton)"]
    PhysicsWorld -->|sweeps every row via| PhysicsSystem
    PhysicsWorld --> ParticleTable
    PhysicsWorld --> EdgeTable
    Player -.->|entity + row, via ECS| PhysicsWorld
    Solids -->|entity + edges, via ECS| PhysicsWorld
    Solids -->|owns list of| Solid
    Solid <|.. OscillatingSquare
    Solid -->|shape math via, on sync only| Geometry["Polygon2 / Line2"]

    LevelLoader -->|repopulates| Solids
    LevelSaver -->|reads| Solids
    LevelLoader --> Paths
    LevelSaver --> Paths
```

> `Particle`/`Player` no longer touch `Solids` directly at all - the collision sweep runs entirely
> inside `PhysicsWorld`/`PhysicsSystem` over flattened table rows. See
> [data-model.md](data-model.md) for the full data model (row layouts, the ECS join, and how
> `Solid`s get flattened into edges) and [physics-and-collision.md](physics-and-collision.md) for the
> collision algorithm itself.

Key characteristics of this graph, elaborated in the other docs:

- **`Menus`, `Solids`, and `Player` are all effectively global/static state.** `Menus` and `Solids` are
  accessed exclusively through static methods; `Player` and `Solids` also expose a lazy-initialized
  singleton (`getInstance()`). Nothing in `Main` holds the only reference to these — any class in the
  codebase can reach into them directly. See [code-review-report.md](code-review-report.md) (Global
  mutable state) for the implications.
- **Menus self-register.** `AbstractMenu`'s constructor calls `Menus.addMenu(this)`, so simply
  `new DebuggerMenu(viewport)` is enough to wire a menu into the input/draw loop — `Main` never keeps a
  reference to the menus it creates.
- **`Solid`s never talk back to `Player` by name.** `Solid.logic()` used to reach into the singleton to
  carry whichever player was standing on it; that coupling is gone. A moving platform now carries its
  rider because `PhysicsSystem` sweeps in the edge's own frame and resolves friction there — see
  [physics-and-collision.md](physics-and-collision.md) (Moving platforms).

### Querying the ECS

`World` offers two ways to ask which entities carry a component type:

- **`entitiesWith(type)`** allocates a fresh `IntArray` per call and returns entities in **creation
  order** (it walks the `liveEntities` list, not the component store). Callers that keep the result,
  or that depend on the ordering — `Solids.getSolids()`, level save/load, editor indexing — use this
  form. It is a load-time / occasional-call API; it is not for the render loop.
- **`entitiesWithInto(type, out)`** clears the caller's `out` buffer, refills it from the component
  store, and returns that same buffer. It allocates nothing, so a per-frame caller holds one
  `IntArray` as a field and reuses it every frame. The result always reflects entities added or
  removed since the last call — there is no cache to go stale.

The borrowed-buffer contract for `entitiesWithInto`: the buffer belongs to the caller, never to
`World`, and `World` keeps no reference to it. The returned `IntArray` is that same buffer, valid only
until the caller's next `entitiesWithInto` call reuses it. Iteration order follows `IntMap` key order,
which is **unspecified** — a caller that needs a defined order (e.g. level file order) must sort the
buffer itself or keep its own ordered list.

### Camera targets

> The camera itself — the follow pipeline, deadzone, look-ahead, free-look, zoom zones and
> confiner — is documented in [camera-system.md](camera-system.md). This section covers only how
> it joins the ECS.


`bob.platformer.engine.camera.CameraTarget` is a plain-data component describing a point the camera
should keep in frame. It carries `weight` (relative pull when several targets are averaged — the
player is `1f`, something the camera should merely acknowledge, such as a boss, would be `0.5f`),
`offsetX` / `offsetY` (a shift of the followed point away from the entity's origin), and `active` (a
target switched off without removing the component, so a per-frame query's results do not jitter).

The player's entity carries one, registered in the `Player` constructor and cleared with the rest of
the `World` on level unload, so a respawn or level change never leaves a stale target behind. A future
entity type — a rideable vehicle, a cutscene marker, a second player — becomes camera-relevant purely
by setting a `CameraTarget` on its own entity; no camera code changes to accommodate it.

`PlayerCamera`'s focus point *is* defined by these components: every update it queries the active
`CameraTarget`s through `entitiesWithInto` (into a buffer held as a field, so the query allocates
nothing) and focuses on their weighted centroid, each target's position shifted by its
`offsetX` / `offsetY` before being weighted. Targets that are inactive or carry a non-positive weight
are skipped. With only the player carrying a target of weight `1f` and zero offsets the centroid is
exactly the player's position, so the follow behaviour is unchanged from before the components were
consumed. When no target contributes — none exist, all are inactive, or the total weight is zero —
the focus holds its previous value rather than snapping to the origin, so a despawn/respawn gap does
not throw the camera at `(0, 0)`. A target entity's position is resolved through its `ParticleRef`
row in the `ParticleTable`, which is the same row `Player` reads its own position from.

## Main game loop

`Main` implements libGDX's `ApplicationAdapter` lifecycle. `create()` runs once at startup; `render()` runs
every frame.

```mermaid
sequenceDiagram
    participant GDX as libGDX runtime
    participant Main
    participant Menus
    participant Player
    participant Solids
    participant PhysicsWorld
    participant PlayerCamera

    GDX->>Main: create()
    Main->>Main: build batch/shapeRenderer/font/viewport
    Main->>PlayerCamera: new PlayerCamera(viewport)
    Main->>Player: Player.getInstance()
    Note over Player: lazily constructs the singleton,<br/>which creates its entity + particle-table row in PhysicsWorld
    Main->>Menus: new DebuggerMenu(viewport)
    Main->>Menus: new EditorMenu(viewport)
    Main->>Menus: new FilesIOMenu()
    Main->>Solids: create test solid + OscillatingSquare

    loop every frame
        GDX->>Main: render()
        Main->>Main: input()
        Main->>Player: player.controls()
        Main->>Menus: Menus.controls()
        Main->>CameraInput: cameraInput.input()
        Main->>Main: logic()
        Main->>Solids: Solids.logic()
        Main->>PhysicsWorld: syncSolids(Solids.getSolids())
        Main->>PhysicsWorld: step(delta)
        Note over PhysicsWorld: steps every registered particle row<br/>(today: just the player's)
        Main->>PlayerCamera: playerCamera.update(delta)
        Note over PlayerCamera: zone zoom arbitration → zoom damp → focus (+ vertical bias + look-ahead<br/>+ free-look − fall pan) → deadzone → clamp → damp (settle-aware on Y) → write
        Main->>Main: draw()
        Main->>Solids: Solids.drawFill(fillShapeRenderer)
        Main->>Solids: Solids.drawWireframe(lineShapeRenderer)
        Main->>PlayerCamera: playerCamera.drawDebug(lineShapeRenderer)
        Note over PlayerCamera: no-ops unless the DebuggerMenu deadzone overlay is on
        Main->>Player: player.draw(batch)
        Note over Main: hudViewport.apply()
        Main->>Menus: Menus.drawShapes(hudViewport, lineShapeRenderer, font)
        Main->>Menus: Menus.drawText(batch, hudViewport, font)
    end

    GDX->>Main: dispose()
    Main->>Main: batch.dispose(), lineShapeRenderer.dispose(), fillShapeRenderer.dispose()
```

`draw()` is five strictly non-overlapping passes — world filled shapes, world line shapes, the world
sprite batch, then a HUD line pass and a HUD batch pass — because a `ShapeRenderer` and a `SpriteBatch`
cannot be interleaved: each one's `begin()` binds its own shader and never restores the other's, so
anything the batch has queued flushes under the shape shader and comes out as untextured white boxes.
That is why menus render in two halves (`Menus.drawShapes` / `Menus.drawText`) rather than one call.

The last two passes run in `Main.drawHud` against `hudViewport`, a second `ExtendViewport(12, 8)` that is
never moved or zoomed. Menus are HUD-space: the world viewport can pan and zoom without dragging the
menus off-screen or breaking the font scale, which is tuned to the fixed 12×8 window. `resize(w, h)`
updates both viewports.

Note that `input()` runs before `logic()`, so a key press this frame can affect this frame's physics step
(e.g. jump input is consumed by `Player.controls()` into the player's particle row before
`PhysicsWorld.step()` integrates it).

Input is both **polled** and **event-driven**. Most of it is polled: `Player.controls()`,
`Menus.controls()` and `CameraInput.input()` all read `Gdx.input` once per frame from `input()`. The
scroll wheel has no polled API, so `create()` installs an `InputMultiplexer` via
`Gdx.input.setInputProcessor` holding `CameraInputProcessor`, which accumulates wheel deltas as they
arrive and has them drained inside `CameraInput.input()` — events still take effect at a single
well-defined point in the frame. New event-driven input goes on that multiplexer rather than calling
`setInputProcessor` again, which would displace the camera processor.

`logic()` reads `Gdx.graphics.getDeltaTime()` once into a local and passes that same value to both
`PhysicsWorld.step(delta)` and `playerCamera.update(delta)`, so physics and camera cannot drift apart.
The camera update runs *after* the step: it follows the position the player is about to be drawn at
this frame rather than the previous frame's, which removes a one-frame lag between sprite and camera.
`PlayerCamera` owns the world `viewport` and moves its camera; `hudViewport` is untouched.

## Package layout

| Package | Responsibility |
|---|---|
| `bob.platformer.engine` | `Main` (entry point/game loop), `PhysicsConstants` |
| `bob.platformer.engine.files` | Level persistence: `LevelLoader`, `LevelSaver`, `Paths` |
| `bob.platformer.engine.menu` | Generic menu framework: `AbstractMenu`, `Menus`, `MenuOption` |
| `bob.platformer.engine.menu.debug` | `DebuggerMenu` — runtime inspection/debug tools |
| `bob.platformer.engine.menu.levelEditor` | `EditorMenu` (polygon placement), `FilesIOMenu` (save/load UI) |
| `bob.platformer.engine.objects.particles` | `Particle` — physics body base class (an ECS entity backed by a `ParticleTable` row) |
| `bob.platformer.engine.objects.particles.player` | `Player`, `PlayerStates` |
| `bob.platformer.engine.objects.solids` | `Solid`, `Solids`, `OscillatingSquare` |
| `bob.platformer.engine.physics` | `PhysicsWorld`, `PhysicsSystem`, `ParticleTable`, `EdgeTable`, `EdgeMath` — the data-driven collision core; see [data-model.md](data-model.md) |
| `bob.platformer.engine.physics.store` | `FloatTable`, `FloatBufferAllocator` — the underlying flat row storage |
| `bob.platformer.engine.ecs` | `World` and its components (`ParticleRef`, `EdgeBlockRef`, `SolidRef`) — the minimal entity/component join between gameplay objects and physics rows |
| `bob.platformer.engine.render` | `Positioned`, `Renderable` — decouples the render pipeline from how position is actually stored |
| `util.geometry` | `Line2`, `Polygon2` — shape/intersection math, backend-agnostic (no libGDX app dependency beyond `Vector2`); still used everywhere outside the hot collision-sweep loop. Also `CubicSegment` and `CubicSolver`, the cubic Bézier primitives (evaluation, derivatives, curvature, closed-form real roots) — pure geometry, not yet referenced by anything in `bob.platformer.engine` |
