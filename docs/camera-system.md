# Camera System

> The design proposal this was built from lives at
> [ideas/player-camera/proposal.md](ideas/player-camera/proposal.md), and the work breakdown at
> [backlog/camera/](backlog/camera/). Both are historical: this document describes what the code
> actually does today. Where the two disagree, this document wins.

The camera is a *follow* camera. It does not track the player directly — it tracks the weighted
average of every `CameraTarget` component in the ECS, then filters that point through a deadzone,
look-ahead, free-look, zoom, a level confiner and exponential damping before writing it to the
world viewport's `OrthographicCamera`.

## Where it lives

Everything is in [`bob.platformer.engine.camera`](../core/src/main/java/bob/platformer/engine/camera/):

| Type | Role |
|---|---|
| [`PlayerCamera`](../core/src/main/java/bob/platformer/engine/camera/PlayerCamera.java) | The whole follow pipeline. Owns the tuning constants and writes `camera.position` / `camera.zoom`. |
| [`CameraInput`](../core/src/main/java/bob/platformer/engine/camera/CameraInput.java) | Polled input — zoom keys, wheel steps, right-button free-look drag. |
| [`CameraInputProcessor`](../core/src/main/java/bob/platformer/engine/camera/CameraInputProcessor.java) | The engine's only `InputProcessor`. Accumulates wheel deltas for `CameraInput` to drain. |
| [`CameraTarget`](../core/src/main/java/bob/platformer/engine/camera/CameraTarget.java) | Plain-data component. Marks an entity as something the camera should look at. |
| [`CameraZone`](../core/src/main/java/bob/platformer/engine/camera/CameraZone.java) | Plain-data component. An authored rectangle that overrides vertical bias and/or zoom. |
| [`CameraZones`](../core/src/main/java/bob/platformer/engine/camera/CameraZones.java) | Static registry over the ECS: load, add, remove, and point-query zones. |
| [`Deadzone`](../core/src/main/java/bob/platformer/engine/camera/Deadzone.java) | The rectangle the focus may move inside without dragging the camera. |
| [`Damping`](../core/src/main/java/bob/platformer/engine/camera/Damping.java) | Frame-rate-independent exponential approach. |
| [`ZoomControl`](../core/src/main/java/bob/platformer/engine/camera/ZoomControl.java) | `UPHOLD` / `OVERRIDE` — whether a zone's zoom outranks the player's. |

`PlayerCamera` is a plain object, **not** an ECS system. Its *inputs* are components; the camera
itself is a singleton-ish collaborator owned by `Main`. That split is deliberate: a new entity type
becomes camera-relevant purely by carrying a `CameraTarget`, with no camera code change, but the
camera does not have to be scheduled, ordered or queried like a system.

```mermaid
classDiagram
    class PlayerCamera {
        -OrthographicCamera camera
        -Deadzone deadzone
        -Vector2 focus
        -Vector2 smoothedVelocity
        -Vector2 lookOffset
        -Rectangle confiner
        -float zoomTarget
        -float playerZoomTarget
        +update(delta)
        +snapToTarget()
        +stepZoom(steps)
        +addLookOffset(dx, dy)
        +drawDebug(ShapeRenderer)
    }
    class CameraInput {
        -boolean looking
        +input()
        -freeLook()
    }
    class CameraInputProcessor {
        -float pendingScroll
        +scrolled(x, y) boolean
        +drainScrollSteps() int
    }
    class Deadzone {
        +float halfWidth
        +float halfHeight
        +solve(position, tx, ty, out) Vector2
    }
    class Damping {
        +factor(stiffness, delta) float
        +towards(current, target, stiffness, delta) float
    }
    class CameraTarget {
        +float weight
        +float offsetX
        +float offsetY
        +boolean active
    }
    class CameraZone {
        +float x, y, width, height
        +float verticalBias
        +float zoom
        +ZoomControl zoomControl
        +boolean hasVerticalBias
        +boolean hasZoom
    }
    class CameraZones {
        +loadZones(Array~CameraZone~)$
        +addZone(CameraZone)$
        +removeZone(CameraZone)$
        +zones() Array~CameraZone~$
        +zoneAt(x, y) CameraZone
    }

    CameraInput --> PlayerCamera
    CameraInput --> CameraInputProcessor
    PlayerCamera --> Deadzone
    PlayerCamera ..> Damping
    PlayerCamera ..> CameraTarget : queries
    PlayerCamera ..> CameraZones : queries
    CameraZones ..> CameraZone : stores in ECS
```

## Two viewports

[`Main`](../core/src/main/java/bob/platformer/engine/Main.java) builds **two** `ExtendViewport(12, 8)`s:

- `viewport` — the world view. `PlayerCamera` moves and zooms this one.
- `hudViewport` — never moved, never zoomed. Menus and debug text draw here.

Both are resized together in `resize()`. Because `ShapeRenderer` and `SpriteBatch` bind different
shaders and cannot interleave, each pass is drawn whole: `drawWorld(...)` runs under
`viewport.getCamera().combined`, then `drawHud(...)` re-projects everything to the HUD camera.

Menus can draw into *either* surface. `Menus.drawShapes` / `drawText` are HUD-space; `Menus.drawWorldShapes`
/ `drawWorldText` are world-space. The editor's in-progress polygons and camera zones use the world
hooks — they are authored at world coordinates and must scroll with the camera. See
[menu-system.md](menu-system.md).

```mermaid
sequenceDiagram
    participant Main
    participant CameraInput
    participant PhysicsWorld
    participant PlayerCamera

    Main->>CameraInput: input()
    Note over CameraInput: drain wheel steps, apply zoom keys,<br/>accumulate free-look drag
    Main->>PhysicsWorld: step(delta)
    Main->>PlayerCamera: update(delta)
    Note over PlayerCamera: the pipeline below
    Main->>Main: viewport.apply()
    Main->>Main: drawWorld(...)
    Main->>Main: hudViewport.apply()
    Main->>Main: drawHud(...)
```

The camera updates **after** the physics step, so it follows the position the player is about to be
drawn at rather than last frame's — no one-frame lag between sprite and view.

## The update pipeline

`PlayerCamera.update(delta)` runs these stages in this order. The order matters; several stages read
values written by earlier ones.

```mermaid
flowchart TD
    A["sample raw velocity<br/>smooth it (VELOCITY_SMOOTHING)"] --> B["arbitrateZoom()<br/>zone zoom vs player zoom"]
    B --> C["damp camera.zoom toward zoomTarget"]
    C --> D["landing detection<br/>settleWeight ← 1 on touchdown, then decays"]
    D --> E["size the deadzone<br/>× zoom, × airborne vertical scale"]
    E --> F["fall pan<br/>damped extra downward bias"]
    F --> G["computeFocus()<br/>weighted mean of CameraTargets<br/>+ vertical bias − fall pan"]
    G --> H["damp lookOffset, add to focus<br/>(free-look)"]
    H --> I["look-ahead<br/>speed-scaled horizontal lead"]
    I --> J["deadzone.solve()<br/>→ target"]
    J --> K["populateConfiner() + clampToBounds()"]
    K --> L["damp position → target<br/>X: FOLLOW_STIFFNESS<br/>Y: settle- and fall-aware"]
    L --> M["camera.position.set(...)<br/>camera.update()"]
```

### 1. Velocity smoothing

Two velocities are kept. `rawVelocity` is this frame's player velocity, used where the camera must
react *now* (airborne deadzone sizing, fall stiffness). `smoothedVelocity` is `rawVelocity` damped at
`VELOCITY_SMOOTHING = 4`, used where a jittery signal would visibly shake the view (look-ahead, fall
pan). Sampling is guarded by a row-count check so a stale `Player` row cannot read past the
`ParticleTable`.

### 2. Zoom

Zoom is multiplicative and stepped: `stepZoom(n)` multiplies (or divides) by `ZOOM_STEP = 1.25` per
step and clamps into `[MIN_ZOOM, MAX_ZOOM]` = `[0.5, 2.5]`. **Smaller `zoom` is zoomed in**, so
`stepZoom(-1)` zooms in.

Two targets are tracked:

- `playerZoomTarget` — what the player asked for. Always updated by `setZoomTarget`.
- `zoomTarget` — what the camera is actually approaching.

`arbitrateZoom()` reconciles them each frame against the zone under the player:

| Situation | Result |
|---|---|
| Zone with `hasZoom` and `zoomControl = OVERRIDE` | `zoomTarget` is pinned to the zone's zoom every frame; player input only moves `playerZoomTarget`. |
| Zone with `hasZoom` and `zoomControl = UPHOLD`, on **entry** | `zoomTarget` snaps to the zone's zoom once; the player may then zoom freely from there. |
| Zone with `hasZoom` and `UPHOLD`, already inside | Left alone — the player's in-zone choice is preserved. |
| Leaving any zone | `zoomTarget` reverts to `playerZoomTarget`. |

`camera.zoom` then damps toward `zoomTarget` at `ZOOM_STIFFNESS = 8`.

### 3. Deadzone

The deadzone is the rectangle centred on the camera inside which the focus can move without moving
the camera. `Deadzone.solve` handles each axis independently and treats the boundary as inclusive:
the target only moves by the amount the focus has escaped by.

**The deadzone has no restoring force — it is hysteretic.** Once the focus stops, the camera settles
offset from it by exactly the current half-extent, and nothing pulls it back to centre. This is why
a resting camera sits `Deadzone.HALF_HEIGHT` above the player rather than on them, and it is the
single most common surprise when writing camera tests.

Sizing, every frame:

```
halfWidth  = HALF_WIDTH  × zoom                    (1.2 × zoom)
halfHeight = HALF_HEIGHT × zoom × verticalScale     (0.9 × zoom × scale)
```

Scaling by live zoom keeps the deadzone a constant fraction of the *screen* rather than of the world.
The vertical scale depends on what the player is doing:

| State | Scale | Effective half-height at zoom 1 |
|---|---|---|
| Grounded | `1.0` | 0.9 |
| Rising at full jump speed | `RISING_DEADZONE_SCALE = 3.0` | 2.7 |
| Falling (or rising slowly) | `FALLING_DEADZONE_SCALE = 1.25` | 1.125 |

Between those, `airborneDeadzoneScale()` lerps by `clamp(rawVelocity.y / Player.JUMP_SPEED, 0, 1)`.
A tall jump therefore barely moves the camera on the way up — the arc is absorbed — while a fall
starts pulling the view down almost immediately, so the ground you are heading for stays visible.
The asymmetry is the point.

### 4. Vertical bias and fall pan

The focus sits `verticalBias()` *above* the target's actual position, so the player is drawn slightly
below centre and more of the level ahead is visible. Resolution order:

1. The active `CameraZone`'s `verticalBias`, if it sets one.
2. The level's `properties.json` `verticalBias`.
3. `PlayerCamera.VERTICAL_BIAS = 0.75`.

On a sustained fast fall an *extra* downward bias is blended in. `fallRatio` ramps from 0 to 1 as the
smoothed fall speed goes from `FALL_PAN_SPEED_THRESHOLD = 10` to twice that, and `fallPan` damps
toward `fallRatio × FALL_PAN_EXTRA_BIAS = 1.5`, then is *subtracted* from the focus inside
`computeFocus`. Long drops look further down without affecting ordinary jumps.

### 5. Focus — `computeFocus`

```
focus = Σ (position + offset) × weight  /  Σ weight     (+ verticalBias − fallPan on Y)
```

over every entity with an `active` `CameraTarget` of positive weight whose position resolves through
a `ParticleRef`. If no target qualifies, the previous focus is left untouched — the camera holds
rather than snapping to the origin.

Two consequences worth knowing:

- Adding a second weighted target (a boss, a co-op player, a cutscene marker) is a data change, not
  a code change.
- A test that creates **two** `Player`s in one method silently averages them and produces nonsense.

### 6. Free-look

Free-look is not a mode. Holding the right mouse button accumulates `lookOffsetTarget`, a vector
added to the focus, radially capped at `MAX_OFFSET = 4`. Releasing zeroes the target and the offset
damps back at `LOOK_STIFFNESS = 10`.

`CameraInput.freeLook()` converts pixels to world units with

```
worldPerPixel = viewport.getWorldWidth() × zoom / viewport.getScreenWidth()
```

so drag distance is zoom-correct, and **negates `getDeltaY()`** because screen Y grows down while
world Y grows up. The first frame of a press is skipped, since libGDX's delta on that frame is the
jump from wherever the pointer last was.

Free-look is suppressed while an editor tool is active (`EditorMenu.getTool() != NONE`), so
right-clicking to delete a polygon does not also swing the view.

Note that the deadzone absorbs the first part of any drag as a **fixed margin, not a proportion**: at
zoom 1 the first 1.2 world units horizontally and 0.9 vertically move nothing at all, and only the
excess reaches `camera.position`. At a 1280-wide screen that is roughly the first 110 px of travel.
This reads as "free-look barely works" until you drag past it, and is behaviour rather than a defect.

### 7. Look-ahead

The camera leads a moving player. `lookAhead` damps at `LOOK_AHEAD_STIFFNESS = 3` toward

```
speedRatio      = clamp(smoothedVelocity.x / MOVE_SPEED, -1, 1)
lagCompensation = deadzone.halfWidth + MOVE_SPEED / FOLLOW_STIFFNESS
lookAheadTarget = speedRatio × (LOOK_AHEAD_DISTANCE + lagCompensation)
```

The `lagCompensation` term exists because two later stages eat the lead before it reaches the screen.
The deadzone swallows `halfWidth` of it outright, and exponential damping toward a moving target
settles at a steady-state error of `v / k` — here `MOVE_SPEED / FOLLOW_STIFFNESS = 10 / 6 ≈ 1.67`
world units *behind*. Without compensation the "look-ahead" was a net **lag**: `2 − 1.2 − 1.67 ≈
−0.87`. Adding both terms back makes the requested `LOOK_AHEAD_DISTANCE = 2` roughly what actually
appears on screen.

The compensation is proportional to speed, so it does not shove the camera sideways when the player
is standing still. Measured steady-state leads at 60 Hz: **+0.44** at half speed, **+1.26** at three
quarters, **+2.08** at a full run; the camera stops trailing at about 3.75 units/s.

### 8. Confiner

`populateConfiner()` decides what the camera is allowed to see:

1. If the level's `properties.json` declares `bounds`, that rectangle wins and both axes are confined.
2. Otherwise the bounding box of every vertex of every `Solid` is taken, and expanded outward by half
   a view extent per axis (so the *edge* of the view, not its centre, stops at the geometry).
3. If there is no geometry at all, **nothing is confined**.

Confinement is decided **per axis, and only where the level is genuinely bigger than the view**
(`confiner.width >= viewWidth`). A level narrower than the screen is not clamped horizontally, and a
single test platform does not pin the camera at all. When a clamp range does invert, the camera is
centred on the confiner instead.

Both the earlier hard-coded confiner and an unconditional geometry clamp caused real bugs — a fixed
`(0, 0, 40, 24)` box pinned the camera solid at the shipped start position, and an unconditional
clamp broke 45 tests whose fixtures stand on one small platform. Keep the per-axis condition.

### 9. Damping

`Damping.factor(k, dt) = 1 − exp(−k·dt)` — frame-rate independent, unlike a raw `lerp(a, b, k)`.
Horizontal follow always uses `FOLLOW_STIFFNESS = 6`. Vertical takes the **maximum** of two demands:

```
verticalStiffness = max( lerp(FOLLOW_STIFFNESS, LANDING_SETTLE_STIFFNESS, settleWeight),
                         max(-rawVelocity.y, 0) / MAX_VERTICAL_LAG )
```

The first term is the landing settle: touchdown sets `settleWeight = 1`, which decays at
`SETTLE_DECAY = 4` and temporarily stiffens the follow to `LANDING_SETTLE_STIFFNESS = 12` so the view
stops bobbing quickly after a jump. `wasGrounded` initialises to `true` — starting it `false` fires a
phantom landing on the first frame.

The second term bounds how far behind a *falling* player the camera may get. Since steady-state lag
is `v / k`, demanding `k >= v / MAX_VERTICAL_LAG` caps that lag at `MAX_VERTICAL_LAG = 1` world unit
no matter how fast the fall becomes. This matters because **there is no terminal velocity anywhere in
the physics** — gravity is a constant `-12` and a long drop accelerates without limit, so a fixed
stiffness would eventually lose the player off the bottom of the screen.

## Constants

All tuning lives as class-owned `private static final float`s on `PlayerCamera`, per the codebase's
house style — there is no shared constants class, and visibility is never widened for a test.

| Constant | Value | Effect |
|---|---|---|
| `FOLLOW_STIFFNESS` | `6` | Horizontal follow rate, and the floor for vertical. |
| `DEFAULT_ZOOM` / `MIN_ZOOM` / `MAX_ZOOM` | `1` / `0.5` / `2.5` | Zoom range. Smaller is closer. |
| `ZOOM_STEP` / `ZOOM_STIFFNESS` | `1.25` / `8` | Multiplicative step per notch; approach rate. |
| `VERTICAL_BIAS` | `0.75` | Default focus offset above the target. Public — the level default reads it. |
| `VELOCITY_SMOOTHING` | `4` | Smoothing rate for the velocity signal. |
| `LOOK_AHEAD_DISTANCE` | `2` | Requested lead at full speed. |
| `LOOK_AHEAD_STIFFNESS` | `3` | How fast the lead builds and releases. |
| `RISING_DEADZONE_SCALE` | `3` | Vertical deadzone multiplier at full jump speed. |
| `FALLING_DEADZONE_SCALE` | `1.25` | Vertical deadzone multiplier while falling. |
| `MAX_VERTICAL_LAG` | `1` | Hard cap on how far the camera trails a fall. |
| `LANDING_SETTLE_STIFFNESS` / `SETTLE_DECAY` | `12` / `4` | Post-landing stiffening, and how fast it fades. |
| `FALL_PAN_SPEED_THRESHOLD` / `FALL_PAN_EXTRA_BIAS` | `10` / `1.5` | When fall pan starts, and how far it goes. |
| `MAX_OFFSET` / `SENSITIVITY` / `LOOK_STIFFNESS` | `4` / `1` / `10` | Free-look radius, drag scale, return rate. |
| `Deadzone.HALF_WIDTH` / `HALF_HEIGHT` | `1.2` / `0.9` | Base deadzone, before zoom and airborne scaling. |

## ECS integration

The camera reads two component types out of
[`bob.platformer.engine.ecs.World`](../core/src/main/java/bob/platformer/engine/ecs/World.java),
reached via `PhysicsWorld.getInstance().world()`. See [data-model.md](data-model.md) for the ECS
itself.

**`CameraTarget`** — `weight`, `offsetX`, `offsetY`, `active`. The player carries one at weight `1`.
Queried with `entitiesWithInto` into a field-held buffer so the per-frame query does not allocate.

**`CameraZone`** — one entity per authored rectangle. `CameraZones` is the registry: `loadZones`
replaces the set at level load, `addZone` / `removeZone` serve the editor, and `zoneAt(x, y)` returns
the first zone containing a point. `zoneAt` **sorts the entity buffer first**, because
`entitiesWithInto` refills in unspecified `IntMap` key order — without the sort, overlapping zones
would resolve non-deterministically between frames.

Zones are looked up by the *player's* position, not the camera's, so the transition happens when the
player crosses the boundary.

## Authoring

Zones and level-wide camera settings are stored in `assets/levels/<name>/properties.json`, alongside
`solids.csv`. The file is optional; a level without one loads with `verticalBias` at the
`PlayerCamera` default, no `bounds` and no zones. Full format and the read/write paths are documented
in [level-format-and-io.md](level-format-and-io.md).

The editor's **Zone** tool ([`EditorMenu`](../core/src/main/java/bob/platformer/engine/menu/levelEditor/EditorMenu.java))
draws them: press-drag-release creates a normalised rectangle, right-click deletes the zone under the
cursor, and three menu rows cycle the selected zone's `verticalBias`, `zoom` and `zoomControl`. A
drag below `MIN_ZONE_AREA` selects the zone under the release point instead of creating a degenerate
one. Outlines draw in the world shape pass, only while the tool is active. Saving a level writes
zones through `LevelPropertiesSaver`, which is read-modify-write — unknown keys in an existing
`properties.json` survive, and a zoneless level does not gain a stub file.

## Input

| Binding | Action |
|---|---|
| Mouse wheel | Zoom in/out one step |
| `=` / numpad `+` | Zoom in |
| `-` / numpad `-` | Zoom out |
| `0` | Reset zoom to default |
| Hold right mouse button + drag | Free-look |

Input is both polled and event-driven. `CameraInputProcessor` is the engine's only `InputProcessor`,
sitting on an `InputMultiplexer`; it accumulates wheel deltas as the events arrive and
`CameraInput.input()` drains them once per frame, so wheel input takes effect at the same point in
the frame as everything else. **Nothing else may call `Gdx.input.setInputProcessor`** — it would
displace the multiplexer and silently kill wheel zoom.

Zoom bindings are ignored while a menu is open (`Menus.isAnySelected()`), so typing in a menu does not
move the view. Free-look is checked *before* that guard, since it has its own editor-tool guard and
needs to release cleanly whatever the menu state.

## Debug

`DebuggerMenu` exposes a live readout — camera position, zoom, focus, free-look state — plus a
deadzone overlay toggle and a "snap to target" action. `PlayerCamera.drawDebug(ShapeRenderer)`
no-ops unless the overlay is on, and draws the deadzone rectangle at its current live size, which
makes the airborne scaling and zoom scaling directly visible.

`snapToTarget()` skips the whole damping pipeline: it jams zoom to its target, recomputes the focus,
clamps, and writes the position. It is used after a teleport or a level load so the camera does not
sweep across the world. It deliberately does **not** run zoom arbitration.

## Testing notes

Camera tests live in
[`core/src/test/java/bob/platformer/engine/camera/`](../core/src/test/java/bob/platformer/engine/camera/).
A few traps, all of which have cost real debugging time:

- **`Gdx.gl` must be mocked first.** `ExtendViewport.update(...)` calls `apply()` →
  `HdpiUtils.glViewport`, so constructing or updating a viewport headlessly NPEs unless
  `Gdx.gl = mock(GL20.class);` is the first line of `@BeforeEach`.
- **Viewport size changes the arithmetic.** `new ExtendViewport(12, 8).update(1280, 720, true)` gives
  a world of 14.222 × 8, not 12 × 8. Use `update(1200, 800, true)` when you want the nominal size.
- **Grounding is driven by `player.controls()`.** `timeSinceGrounded` starts at `POSITIVE_INFINITY`
  and is only advanced or zeroed inside `updateGroundContact(delta)`, called only from `controls()`.
  A fixture that never calls it is *permanently airborne* — and therefore exercises the falling
  deadzone scale throughout. `testsupport.Grounding.ground(player)` handles this.
- **`setPosition` does not synthesise a velocity.** A fixture that teleports is, as far as the camera
  is concerned, falling at zero speed.
- **The deadzone does not re-centre.** Assert `resting + halfHeight`, not `resting`.
- **Never create two `Player`s in one test method** — `computeFocus` averages them.
- When counting results, wipe `core/build/test-results/test` and pass `--rerun-tasks`; parse the
  JUnit XML with a real XML parser, not a regex over attribute order.

## Known gaps

- Mouse-wheel **scroll direction** has never been confirmed against the running game — it cannot be
  verified headlessly.
- `FreeLookTest` still reaches private fields by reflection in places where the public
  `isFreeLookActive()` would now do.
- Only `zones` is written back to `properties.json`; `verticalBias` and `bounds` are load-only, with
  no editor UI.
