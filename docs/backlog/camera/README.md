# Backlog — `PlayerCamera`

Work breakdown for [docs/ideas/player-camera/proposal.md](../../ideas/player-camera/proposal.md).
Each file below is one independently deliverable, independently reviewable piece of work with its own
context, scope, definition of done, and implementation notes.

Folders map onto the proposal's parts, which here line up one-to-one with its
[stages](../../ideas/player-camera/proposal.md#staging).

| Folder | Proposal section | Status |
|---|---|---|
| [part-0/](part-0/) | [Part 0 — Split the HUD off the world camera](../../ideas/player-camera/proposal.md#part-0--split-the-hud-off-the-world-camera) | Approved — **blocks everything** |
| [part-1/](part-1/) | [Part 1 — Follow, deadzone and damping](../../ideas/player-camera/proposal.md#part-1--follow-deadzone-and-damping) | Approved |
| [part-2/](part-2/) | [Part 2 — Zoom](../../ideas/player-camera/proposal.md#part-2--zoom) | Approved |
| [part-3/](part-3/) | [Part 3 — Free-look](../../ideas/player-camera/proposal.md#part-3--free-look) | Approved |
| [part-4/](part-4/) | [Part 4 — Platformer-specific behaviours](../../ideas/player-camera/proposal.md#part-4--platformer-specific-behaviours) | Approved |
| [part-5/](part-5/) | [Part 5 — Level format, bounds and camera zones](../../ideas/player-camera/proposal.md#part-5--level-format-bounds-and-camera-zones) | Approved |
| [part-6/](part-6/) | [How this sits in the ECS](../../ideas/player-camera/proposal.md#how-this-sits-in-the-ecs) | Approved |

## Running this in parallel

The graph below is deliberately wide. **Five items have no dependencies at all** and can start
immediately and simultaneously:

| Item | Why it is free-standing |
|---|---|
| [part-0/01](part-0/01-hud-viewport.md) | Touches only `Main` and the `Viewport` argument `Menus` already takes |
| [part-1/02](part-1/02-damping-utility.md) | Pure math, no libGDX types beyond `Vector2` |
| [part-1/03](part-1/03-deadzone.md) | Pure math value type |
| [part-5/01](part-5/01-level-properties-format.md) | File I/O only; no camera code involved |
| [part-6/01](part-6/01-non-allocating-query.md) | A method on `World`; existing callers unchanged |

Everything else fans out from those. The two long poles are
`part-1/04 → part-2 → part-3` (each needs the camera object to exist) and
`part-5/01 → part-5/04 → part-5/05` (each needs the format to exist).

## Dependency order

```mermaid
flowchart TD
    subgraph P0["part-0 — HUD"]
        H["01 hudViewport"]
    end
    subgraph P1["part-1 — core camera"]
        B["02 damping utility"]
        C["03 Deadzone"]
        D["04 PlayerCamera wiring"]
        E["05 snapToTarget"]
        F["06 debug readout"]
    end
    subgraph P2["part-2 — zoom"]
        G["01 zoom state"]
        I["02 keyboard zoom"]
        J["03 deadzone scales"]
        K["04 mouse wheel"]
    end
    subgraph P3["part-3 — free-look"]
        L["01 look offset"]
        M["02 RMB binding"]
    end
    subgraph P4["part-4 — behaviours"]
        N["01 smoothed velocity"]
        O["02 look-ahead"]
        P["03 vertical rules"]
        Q["04 landing settle"]
        R["05 fall pan"]
    end
    subgraph P5["part-5 — format + zones"]
        S["01 properties format"]
        T["02 verticalBias property"]
        U["03 confiner"]
        V["04 zone entities"]
        W["05 zone overrides"]
        X["06 zone editor tool"]
    end
    subgraph P6["part-6 — ECS"]
        Y["01 non-allocating query"]
        Z["02 CameraTarget"]
        AA["03 camera reads targets"]
    end
    H --> D
    B --> D
    C --> D
    D --> E
    D --> F
    D --> G
    G --> I
    G --> J
    I --> K
    G --> L
    L --> M
    E --> M
    D --> N
    N --> O
    N --> R
    D --> P
    P --> Q
    S --> T
    P --> T
    D --> U
    S --> V
    Y --> V
    V --> W
    T --> W
    G --> W
    V --> X
    Y --> Z
    Z --> AA
    D --> AA
```

## Conventions for every item

- **Tests.** New behaviour is pinned by a test in the matching package under
  `core/src/test/java`. Anything touching global registries extends
  [`testsupport.AcceptanceTest`](../../../core/src/test/java/testsupport/AcceptanceTest.java), which
  resets `Solids`, `PhysicsWorld`, `Menus`, `Player` and mocks `Gdx.input` before each test.
- **Delta injection.** No camera code calls `Gdx.graphics.getDeltaTime()` internally. Every method
  that advances time takes `delta` as a parameter, the same discipline `PhysicsWorld.step(delta)`
  already follows. This is what makes the whole feature unit-testable headlessly, and it is not
  optional in any item here.
- **Frame-rate independence.** Every smoothing term uses the exponential form
  `1f - (float) Math.exp(-stiffness * delta)`. A bare per-frame `lerp` constant is a defect, not a
  simplification — see [code-review-report.md](../../code-review-report.md).
- **Hot path.** Nothing added to the per-frame camera update allocates. In particular
  `World.entitiesWith` allocates an `IntArray` per call and must not be used per frame until
  [part-6/01](part-6/01-non-allocating-query.md) lands.
- **Constants.** There is deliberately no shared camera constants class. The shared constants enum
  this backlog was originally written against has been removed; the house style is now that every
  tunable lives as a `private static final float` on the single class that uses it, promoted to
  `public static final float` only where another class genuinely has to read it across a boundary.
  `PhysicsSystem.GRAVITY` and `Solid.DEFAULT_FRICTION` are the precedent. Each item declares the
  constants it introduces, on the class it introduces; the table below is the full map for this
  feature. A value needed only by a test stays private — assert the behaviour, don't widen the field.

  | Owning class (item that creates it) | Constants | Visibility |
  |---|---|---|
  | `Deadzone` (part-1/03) | `HALF_WIDTH = 1.2f`, `HALF_HEIGHT = .9f` | `public` — read by part-2/03 |
  | `PlayerCamera` (part-1/04) | `FOLLOW_STIFFNESS = 6f`, `VERTICAL_BIAS = .75f` | `VERTICAL_BIAS` `public` — read by part-5; `FOLLOW_STIFFNESS` `private` |
  | `PlayerCamera` zoom state (part-2/01) | `DEFAULT_ZOOM = 1f`, `MIN_ZOOM = .5f`, `MAX_ZOOM = 2.5f`, `ZOOM_STEP = 1.25f`, `ZOOM_STIFFNESS = 8f` | `private` |
  | look-offset / free-look (part-3/01) | `MAX_OFFSET = 4f`, `SENSITIVITY = 1f`, `LOOK_STIFFNESS = 10f` | `private` |
  | smoothed-velocity (part-4/01) | `VELOCITY_SMOOTHING = 4f` | `private` |
  | look-ahead (part-4/02) | `LOOK_AHEAD_DISTANCE = 2f`, `LOOK_AHEAD_SPEED_REFERENCE = 8f`, `LOOK_AHEAD_STIFFNESS = 3f` | `private` (part-4/05 reuses `LOOK_AHEAD_STIFFNESS` as a sibling on the same class) |
  | vertical rules (part-4/03) | `AIRBORNE_DEADZONE_SCALE` (literal, hand-derived — see item) | `private` |
  | landing-settle (part-4/04) | `LANDING_SETTLE_STIFFNESS = 12f`, `SETTLE_DECAY` | `private` |
  | fall-pan (part-4/05) | `FALL_PAN_SPEED_THRESHOLD = 10f`, `FALL_PAN_EXTRA_BIAS = 1.5f` | `private` |
  | confiner (part-5/03) | `CONFINER_WIDTH = 40f`, `CONFINER_HEIGHT = 24f` | `private` |
- **Comments.** Follow the house style already visible in `AbstractMenu` and `EditorMenu`: comments
  explain *why* a non-obvious choice was made, never what the line does.
- **Docs.** An item that changes documented behaviour updates the matching file under `docs/` in the
  same change — [architecture.md](../../architecture.md) for the render/update loop,
  [menu-system.md](../../menu-system.md) for the HUD split,
  [level-format-and-io.md](../../level-format-and-io.md) for anything in part-5.
