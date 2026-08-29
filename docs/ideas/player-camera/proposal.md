# Proposal: `PlayerCamera` — a follow camera with deadzone, damping, zoom and free-look

> **Status: implemented.** This document is kept as the original design record; the behaviour as
> built is documented in [camera-system.md](../../camera-system.md), which wins wherever the two
> disagree. The historical framing below is preserved as written.
>
> ~~**Status: proposal / not implemented.** Nothing in this document exists in the codebase.~~ Today
> [`Main`](../../../core/src/main/java/bob/platformer/engine/Main.java) builds one
> `ExtendViewport(12, 8)` in `create()` and never touches its camera again: the view is nailed to the
> world origin and the player walks off it.
>
> **Decisions taken** (see [Decisions](#decisions)): the camera is a `core` object that owns a
> *target* and writes to the existing viewport's camera, not a replacement for the viewport; damping is
> exponential and frame-rate independent; the HUD gets its own camera before anything else moves; the
> camera's *inputs* live in the ECS while the camera itself does not (see
> [How this sits in the ECS](#how-this-sits-in-the-ecs)).
>
> **Reviewed and settled** — free-look is right mouse button and independent of teleport; the level
> format refactor is in scope; zone-authored and player zoom coexist behind a per-zone override flag;
> mouse-wheel zoom is a separate step after keyboard zoom; vertical bias is a variable, per-level and
> per-zone; the confiner is sized from global config; the screen-shake hook is dropped.
>
> Work breakdown: [docs/backlog/camera/](../../backlog/camera/).

## Contents

- [Motivation](#motivation)
- [Decisions](#decisions)
- [How this sits in the ECS](#how-this-sits-in-the-ecs)
- [Staging](#staging)
- [Part 0 — Split the HUD off the world camera](#part-0--split-the-hud-off-the-world-camera)
- [Part 1 — Follow, deadzone and damping](#part-1--follow-deadzone-and-damping)
- [Part 2 — Zoom](#part-2--zoom)
- [Part 3 — Free-look](#part-3--free-look)
- [Part 4 — Platformer-specific behaviours](#part-4--platformer-specific-behaviours)
- [Part 5 — Level format, bounds and camera zones](#part-5--level-format-bounds-and-camera-zones)
- [Further suggestions](#further-suggestions)
- [Interaction with the rest of the engine](#interaction-with-the-rest-of-the-engine)
- [Remaining open questions](#remaining-open-questions)

---

## Motivation

The engine has no camera abstraction at all. `Main.create()` does:

```java
viewport = new ExtendViewport(12, 8);
```

and `draw()` hands `viewport.getCamera().combined` to the batch and both shape renderers. The camera's
position is `(6, 4)` forever. That is fine for a debug harness and useless for a game: a 12×8 world
window is roughly twelve player-widths across, and `Player.MOVE_SPEED = 10f` crosses it in about a
second.

A follow camera is also not a small feature. The pieces interact — a deadzone changes what damping is
smoothing, zoom changes what a deadzone in *world* units means on screen, free-look has to hand control
back without a snap — and the naive version of each one is the version that produces motion sickness.
This document is mostly about the interactions.

There is a second, structural reason to do this deliberately: **the menus currently draw through the
world camera.** `Menus.drawShapes(viewport, …)` and `Menus.drawText(batch, viewport, font)` in
[`Main.draw()`](../../../core/src/main/java/bob/platformer/engine/Main.java) run under the same
projection matrix as the level geometry. The moment the camera moves, every menu and debug readout
slides off with it, and the moment it zooms, the font scale (`.0066f`, tuned against `ExtendViewport(12, 8)`
— see [menu-system.md](../../menu-system.md)) is wrong. That has to be fixed *first*, not after.

---

## Decisions

### The camera owns a target; the viewport stays where it is

`PlayerCamera` does not replace `ExtendViewport`. It is a plain object that, once per frame, computes a
desired position and zoom and writes them onto `viewport.getCamera()`, then calls `camera.update()`.
`ExtendViewport` keeps doing its job (letterbox-free resize, world-unit sizing, `unproject`), and every
existing caller of `viewport.unproject(...)` — `DebuggerMenu.bringPlayerToCursor()`,
`EditorMenu`'s vertex placement — keeps working with no change, because unprojection reads the camera
it was already reading.

The alternative, a `CameraViewport` subclass, buys nothing and couples framing policy to libGDX's
resize handling.

### Damping is exponential, and frame-rate independent

The obvious implementation is `position.lerp(target, 0.1f)` per frame. That is a *rate per frame*, so
the camera behaves differently at 60 and 144 Hz — a class of bug this codebase already has an entry
for (see [code-review-report.md](../../code-review-report.md)). The correct form is

```java
float t = 1f - (float) Math.exp(-stiffness * delta);
position.lerp(target, t);
```

where `stiffness` is in units of 1/second and is what gets tuned. At `stiffness = 8`, the camera closes
about 63% of the remaining gap in 125 ms, identically at any frame rate.

**Cost, stated plainly:** exponential smoothing never actually arrives; it asymptotes. That is
invisible for framing but matters if anything ever wants to ask "is the camera settled" (a cutscene, a
zoom-to-fit). The answer is a small epsilon snap, not a different integrator.

### Tunables are class-owned static constants

Each tunable is a `private static final float` on the one class that uses it, promoted to
`public static final float` only where another class genuinely has to read it across a boundary. This
is the house pattern the engine settled on after retiring its old shared constants enum:
[`PhysicsSystem.GRAVITY`](../../../core/src/main/java/bob/platformer/engine/physics/PhysicsSystem.java)
and `Solid.DEFAULT_FRICTION` are the precedent. There is deliberately no shared camera-constants class — the
tuning surface is discoverable from the class that owns each behaviour, and the backlog's
[Conventions](../../backlog/camera/README.md#conventions-for-every-item) section carries the full
ownership map.

### The deadzone is in world units, not screen fractions

Screen fractions sound more portable but interact badly with zoom: a deadzone that is 20% of the screen
becomes twice as large in world terms when you zoom out, so the camera gets *lazier* exactly when the
player can see less detail and needs framing most. World units keep the deadzone a fixed gameplay
distance. `ExtendViewport` already guarantees a minimum world window of 12×8, so a world-unit deadzone
can be sized against that floor and is never larger than the visible area.

### HUD split lands first

See [Staging](#staging). It is a dependency, not a preference: any camera motion at all makes the
existing menus unusable, which means it also makes the camera itself untestable, because the debug menu
is how you would read the camera's state.

---

## How this sits in the ECS

The question asked was whether the camera should be *part of the ECS* so that later mechanics — focus
targets, zoom-to-fit, camera zones — become drop-in for new entity types. The answer is **yes for the
camera's inputs, no for the camera itself**, and the split is worth stating precisely because getting
it wrong in either direction is expensive.

[`World`](../../../core/src/main/java/bob/platformer/engine/ecs/World.java) is deliberately a
*component registry*, not a full ECS: int entity ids, `Map<Class<?>, IntMap<Object>>` stores, an
`IntArray` of live entities for deterministic ordering, plain-data components, and — its own Javadoc
says so — **no systems**. There is nowhere to hang an update function; ordering lives in
`Main.logic()`.

### What belongs in the ECS

**`CameraTarget`** — a plain component any entity can carry:

```java
public final class CameraTarget {
    public float weight;
    public float offsetX;
    public float offsetY;
    public boolean active;
}
```

The camera resolves its focus point as the weighted centroid of every entity carrying one. Today that
is exactly one entity (the player) and the centroid degenerates to the player's position, so the
behaviour of Parts 1–4 is unchanged. But this is precisely the seam that makes the deferred mechanics
additive rather than a refactor: **focus targets** become "spawn an entity with a `CameraTarget`,
destroy it when done"; **zoom-to-fit** becomes "compute the bounding box over the same query";
multiplayer becomes "the second player also has one". None of those touch `PlayerCamera`.

**`CameraZone`** — a component on entities loaded from the level file, carrying a rectangle plus the
overrides in [Part 5](#part-5--level-format-bounds-and-camera-zones). `world.entitiesWith(CameraZone.class)`
is the natural containment query, and it means zones are ordinary level entities rather than a
side-table the camera has to own.

### What does not

`PlayerCamera` itself stays a plain object held by `Main`. There is exactly one of it; there is no
iteration and no polymorphism to gain; `World` has no system to run it in; and its output has to be
written onto libGDX's `OrthographicCamera` regardless, which is not a component. Making it an entity
would add a lookup to every access and buy nothing.

### The cost, stated plainly

`World.entitiesWith` allocates and returns a **fresh `IntArray` on every call**. A per-frame camera
query would therefore allocate every frame, which is exactly the hot-path rule the rest of the backlog
holds to. A non-allocating variant (fill a caller-owned `IntArray`) is a prerequisite, not an
afterthought — it is [camera/part-6/01](../../backlog/camera/part-6/01-non-allocating-query.md), and it
has no dependencies, so it can be built in parallel with everything else.

---

## Staging

| Stage | What lands | Why here |
|---|---|---|
| **0** | Separate static `hudViewport`; `Menus` draws through it | Every later stage breaks the HUD without this |
| **1** | `PlayerCamera` with follow + deadzone + exponential damping; debug visualisation | The core feature; everything else modulates it |
| **2** | Zoom — keyboard first, then mouse wheel behind an `InputProcessor` | Needs a working camera to zoom |
| **3** | Free-look (hold RMB + mouse), with a return blend | Needs zoom, because look-radius scales with view size |
| **4** | Look-ahead, variable vertical bias, landing settle, snap-on-teleport | Polish that only reads as polish once 1–3 feel right |
| **5** | Level format refactor, global level properties, confiner, camera zones | Needs level-format work; independent of 1–4 |
| **6** | `CameraTarget`/`CameraZone` ECS integration | Widens the focus point from "the player" to "whatever carries the component" |

---

## Part 0 — Split the HUD off the world camera

Add a second viewport in `Main`:

```java
private Viewport viewport;      // world
private Viewport hudViewport;   // static, never moved
```

`hudViewport` is an `ExtendViewport(12, 8)` too — same world size, so the menu layout and the `.0066f`
font scale stay exactly as tuned — but nothing ever writes to its camera. `resize()` updates both.
`draw()` grows a fourth and fifth pass:

```mermaid
flowchart TD
    A["viewport.apply()"] --> B["fill pass — Solids.drawFill"]
    B --> C["line pass — Solids.drawWireframe"]
    C --> D["sprite pass — player.draw"]
    D --> E["hudViewport.apply()"]
    E --> F["HUD line pass — Menus.drawShapes"]
    F --> G["HUD text pass — Menus.drawText"]
```

The pass count grows because a `ShapeRenderer` and a `SpriteBatch` still cannot interleave — the same
constraint that already splits `Menus` into `drawShapes`/`drawText`, documented in
[architecture.md](../../architecture.md).

**On mouse input.** Menus are navigated by keyboard only —
[`AbstractMenu`](../../../core/src/main/java/bob/platformer/engine/menu/AbstractMenu.java) reads
`UP`/`DOWN`/`ENTER` and does no hit-testing — so there is no menu-space unprojection to split. Every
`viewport.unproject(...)` in the codebase (`DebuggerMenu.bringPlayerToCursor()`,
`EditorMenu.cursorWorldPosition()`) genuinely wants *world* space and correctly keeps using the world
viewport. What Part 0 must fix is purely the **drawing** path: `Menus.drawShapes`/`drawText` take a
`Viewport` parameter already, so the change is confined to which one `Main.draw()` passes them, plus
`resize()` updating both. If mouse-driven menus ever arrive, they hit-test through `hudViewport` — but
that is not a change this stage has to make.

---

## Part 1 — Follow, deadzone and damping

### The pipeline

Each frame the camera runs a fixed chain. Every stage produces a position; the next stage takes it as
input.

```mermaid
flowchart LR
    P["Player.getX/getY"] --> F["focus point<br/>(+ vertical bias)"]
    F --> D["deadzone test<br/>→ desired position"]
    D --> L["look-ahead offset"]
    L --> O["free-look offset"]
    O --> C["clamp to bounds"]
    C --> S["exponential damp<br/>toward result"]
    S --> W["write camera.position<br/>camera.update()"]
```

Order matters in two places. **Damping is last**, so it smooths the *final* target and every upstream
feature inherits smoothing for free rather than each needing its own. **Clamping is before damping**,
so the camera decelerates into a level boundary instead of being teleported flat against it.

### Deadzone

A rectangle in world units, centred on the camera position. While the player's focus point is inside
it, the camera's desired position does not change at all. When the focus point leaves, the desired
position moves by exactly the overshoot — the minimum translation that puts the focus back on the
rectangle's edge.

```mermaid
flowchart TD
    subgraph view ["camera view"]
        subgraph dz ["deadzone"]
            p(("player"))
        end
    end
```

Axes are independent and sized differently on purpose. Horizontal is wide (the player oscillates
left/right constantly and a narrow horizontal deadzone reads as the camera twitching); vertical is
short but paired with the [grounded/airborne rules in Part 4](#part-4--platformer-specific-behaviours),
because a tall vertical deadzone means a jump apex is invisible.

**Cost:** a deadzone means the player is usually *not* centred, which is the point, but it also means
that at the moment the camera starts moving, the player is already at the edge of it. Combined with
damping the player can sit outside the deadzone for a while during fast movement. That is the correct
feel — the camera trails — but it is also the reason the deadzone must be comfortably inside the
visible area, not near the screen edge.

### Damping

Exponential, as decided above, with **separate stiffness per axis**. Vertical wants to be softer than
horizontal in a platformer: horizontal motion is continuous and predictable, vertical motion is
ballistic and full of discontinuities (jump, apex, land), and matching horizontal stiffness vertically
makes the camera pump on every jump.

### Debug surface

Extend [`DebuggerMenu`](../../../core/src/main/java/bob/platformer/engine/menu/debug/DebuggerMenu.java)
in its existing idiom:

```java
addOption(new MenuOption(() -> "Camera: " + camera.getX() + ", " + camera.getY(), this::doNothing));
addOption(new MenuOption(() -> "Deadzone viz: " + (…), this::toggleDeadzoneViz));
```

The deadzone visualisation draws through the *world* viewport in the line pass — it is a world-space
rectangle, not HUD.

---

## Part 2 — Zoom

`OrthographicCamera.zoom` is a divisor on the view size: `zoom = 2` shows twice as much world.

**Input arrives in two steps, deliberately.** Keyboard zoom lands first, on the polled `Gdx.input` API
every control in this engine already uses, so the zoom *state machine* — target, stepping, smoothing,
clamps, deadzone rescale — is built and tested against an input path that needs no new infrastructure.
The mouse wheel then lands as its own item: libGDX only delivers the wheel through
`InputProcessor.scrolled`, so it brings the first `InputAdapter` and `InputMultiplexer` into the
codebase. Splitting them means the structural change is reviewed on its own and the feel work is not
blocked behind it.

Zoom is **stepped and smoothed**: the wheel changes a *target* zoom by a multiplicative step, and the
actual zoom damps toward it with the same exponential form. Multiplicative rather than additive so that
each notch feels the same at every zoom level.

Clamped to `[MIN_ZOOM, MAX_ZOOM]`. The floor exists because zoomed far enough in, the deadzone is larger
than the view and the camera stops responding at all; the ceiling because zoomed out, `ExtendViewport`'s
extension plus a large zoom will happily show the void outside the level.

**Interaction with the deadzone:** the deadzone is authored in world units against the 12×8 base view.
At `zoom = 2` it should stay the same fraction of the screen, which means scaling it by `zoom`. Doing
nothing here is defensible but produces a camera that feels tight when zoomed in and unresponsive when
zoomed out.

---

## Part 3 — Free-look

Hold **right mouse button** and the camera pans toward the cursor.

```mermaid
sequenceDiagram
    participant In as input()
    participant Cam as PlayerCamera
    participant VP as viewport

    In->>Cam: button held, mouse at (sx, sy)
    Cam->>VP: unproject(sx, sy) → world cursor
    Cam->>Cam: offset = (cursor - camera) capped at LOOK_RADIUS
    Note over Cam: offset damps in, same exponential form
    In->>Cam: button released
    Cam->>Cam: offset damps back to zero
```

Three details that decide whether this feels good:

1. **The offset is capped**, not absolute. The camera moves *toward* the cursor by up to
   `LOOK_RADIUS` world units, it does not centre on it. An uncapped free-look loses the player
   instantly. `LOOK_RADIUS` scales with `zoom`.
2. **It damps both ways.** Releasing the button must not snap. Same exponential smoothing, and because
   the offset is applied upstream of the damping stage, this is free — the offset goes to zero and the
   existing damper does the return blend.
3. **Follow keeps running underneath.** Free-look is an *offset* on the follow target, not a mode that
   suspends following. If the player moves while you are looking around, the camera still tracks them;
   you are looking around from a moving frame. The alternative — freezing follow — means letting go
   produces a large snap back, which is exactly what the damping was there to avoid.

`viewport.unproject` mutates and returns the vector passed in and is called during a frame where the
camera has not yet been updated — the offset is therefore one frame stale. At 60 Hz over a damped
offset this is not observable, but it is worth knowing rather than rediscovering.

### The editor already owns the right mouse button

[`EditorMenu.polygonControls()`](../../../core/src/main/java/bob/platformer/engine/menu/levelEditor/EditorMenu.java)
binds `Input.Buttons.RIGHT` to *discard the in-progress polygon*. Both bindings are correct for their
context and neither should move, so free-look is **suppressed while an editor tool is active** —
concretely, while `Menus.isSelected(editorMenu)` and `tool != NONE`. That is a real, testable
condition, not a note to be careful. A camera that pans while you are trying to discard a polygon, or
an editor that eats vertices while you are looking around, are both worse than the suppression.

### Free-look is independent of teleport

`snapToTarget()` resets the follow position and **does not touch the look offset**. Teleporting the
player is a statement about where the player is, not about where the user is looking; zeroing the
offset would yank the view out from under a deliberate look on every editor teleport. The two pieces
of state are orthogonal and stay that way.

---

## Part 4 — Platformer-specific behaviours

These are the mechanics that make a follow camera read as a *platformer* camera. Each is a small
modification to one stage of the Part 1 pipeline.

### Look-ahead (lead)

Offset the focus point in the direction of travel, proportional to `Player.getVx()` and capped:

```java
lookAhead = clamp(player.getVx() * LOOK_AHEAD_SECONDS, -LOOK_AHEAD_MAX, LOOK_AHEAD_MAX);
```

Framing the space the player is running *into* rather than the space behind them. Expressing the gain
in seconds makes it physical: at `LOOK_AHEAD_SECONDS = .35f`, the camera leads by roughly a third of a
second of travel.

The failure mode is a player who rapidly reverses direction — the lead flips sign and the camera
lurches. Two mitigations: a much softer stiffness on the look-ahead term than on follow, and deriving
it from a smoothed velocity rather than the raw one. The engine's velocity is already noisy after
collisions (bounce resolution flips `vx` in a single frame), so the smoothing is not optional here.

### Grounded vs airborne vertical rules

`Player.isGrounded()` — which already includes `GROUND_MEMORY_SECONDS` of coyote time, so it does not
chatter — gates two things:

- **Vertical bias.** Bias the focus point away from the player along Y, so the framing favours the
  space the level actually uses. **This is a variable, not a constant** — see
  [Vertical bias is a level property](#vertical-bias-is-a-level-property).
- **Vertical follow stiffness.** While airborne, soften vertical follow further, or suppress it
  entirely for small hops. A camera that faithfully tracks every jump arc makes the world appear to
  bob. Suppressing it means a normal jump does not move the camera vertically at all, which is what
  most 2D platformers actually do.

The "platform snap" version of this — the camera tracks the last *grounded* Y and only moves vertically
when the player lands on a new level — is stronger still and is a cheap addition once `isGrounded()` is
already being read: store `lastGroundedY` on the frame grounding begins, and use it as the vertical
focus while airborne.

### Vertical bias is a level property

A single global "bias upward" constant is wrong for this engine. An ascending tower section wants the
camera above the player; a descending shaft or a long drop wants it *below*, so the landing is visible
before it arrives; a mixed level wants different answers in different rooms. So bias is resolved per
frame from a three-level cascade, each layer overriding the one above it:

```mermaid
flowchart LR
    A["PlayerCamera.VERTICAL_BIAS<br/>engine default"] --> B["level global property<br/>verticalBias"]
    B --> C["CameraZone override<br/>per region"]
    C --> D["focus point Y"]
```

The engine default stays a sensible mild upward bias, so a level that says nothing behaves exactly as
it does today. The level global property is the **first** entry in the new global-properties block
described in [Part 5](#part-5--level-format-bounds-and-camera-zones) — chosen first deliberately,
because it is the smallest possible real consumer of that block and therefore proves the format
without a large feature riding on it. Zone overrides come last and blend on entry rather than
switching, for the same reason every other transition here is damped.

### Landing settle

On the grounded transition after a fall, briefly raise vertical stiffness so the camera catches up
quickly rather than drifting down for half a second after the player has already stopped. Purely a
stiffness modulation on a timer; no new pipeline stage.

### Snap on teleport

`DebuggerMenu.bringPlayerToCursor()` and level load both move the player discontinuously. Damping
toward the new position produces a long swoop across the level. `PlayerCamera` needs a `snapToTarget()`
that skips the damper for one frame, called from those two sites. Cheap, and its absence is immediately
obvious in use.

> **Screen shake is out of scope.** An earlier draft proposed a post-damping additive offset as a seam
> for impact shake; it has been dropped. The pipeline stage order below still leaves the seam available
> if it is ever wanted, but nothing is built for it now.

---

## Part 5 — Level format, bounds and camera zones

### The level format refactor comes first

A level is currently a directory containing exactly one file, `solids.csv`, whose name is hardcoded as
a string literal in
[`LevelLoader.loadSolids`](../../../core/src/main/java/bob/platformer/engine/files/LevelLoader.java)
even though `Paths.SOLIDS_FILENAME` exists for it. There is nowhere to put anything that is not a
polygon.

Every remaining item in this part needs somewhere to write a non-solid record, so the format refactor
lands as its own piece of work with **no camera dependency at all** — which makes it the single most
parallelisable item in the whole backlog. It grows the level directory a properties file alongside
`solids.csv`, gives it a loader and a saver, routes both through `Paths` instead of literals, and
keeps existing levels loading unchanged: a level with no properties file gets engine defaults.

### Global level properties

A flat key/value block per level. **`verticalBias` is the first key**, for the reason given in
[Part 4](#vertical-bias-is-a-level-property) — it is a small, self-contained, immediately visible
consumer, so the format is exercised end-to-end by something a designer can actually feel, rather than
being introduced empty and speculatively.

### The confiner

A rectangle the camera clamps against so the view never shows outside the level. Clamped *before*
damping, so the camera decelerates into the edge instead of being pinned flat against it.

**Its size comes from global config** — the confiner class carries sensible defaults, so the confiner
works on every existing level with no authoring at all. A level's global properties may override the
size; a level that says nothing gets the default. This deliberately avoids the earlier proposal of an
editor-authored rectangle as a prerequisite: authoring is a later convenience, not a gate on the
feature working.

### Camera zones

Rectangular regions that override camera settings while the focus point is inside them, loaded from
the level file as entities carrying a `CameraZone` component (see
[How this sits in the ECS](#how-this-sits-in-the-ecs)). A zone may set:

| Field | Effect |
|---|---|
| `verticalBias` | Overrides the level global for the duration — a descending shaft biases down, the corridor after it does not |
| `zoom` | A zone-authored zoom target |
| `zoomControl` | `OVERRIDE` — the zone's zoom wins and player zoom input is ignored; or `UPHOLD` — the zone sets the base and the player's zoom offset still applies on top |

`zoomControl` is the answer to "does zoom belong to the player or the level": **both, and the zone
says which**. A boss arena that must frame the whole fight uses `OVERRIDE`; an ordinary room that just
wants to feel more open uses `UPHOLD` and leaves the player their control. Making it per-zone rather
than a global mode means the decision is made where the design intent lives.

Entering and leaving a zone **blends** rather than switching — the zone's values become new damper
targets. A hard switch on a boundary the player can straddle produces visible flicker.

---

## Further suggestions

Things worth having eventually, listed with what they cost, not proposed for any stage:

| Mechanic | What it does | Cost |
|---|---|---|
| **Focus targets** | Camera temporarily frames a point of interest (a boss, a switch that just opened a door) by adding a weighted target | Nearly free once Part 6 lands: spawn an entity with a `CameraTarget`, destroy it when done. `PlayerCamera` does not change |
| **Zoom to fit** | Camera zooms out to keep several targets in view — multiplayer, or player + objective | Reuses Part 6's `CameraTarget` query for a bounding box; the open part is that zoom becomes derived, which has to reconcile with `zoomControl` |
| **Cinematic pan** | Scripted move to a point and back — used for "the door you just opened is over there" | Needs the camera to be suspendable and to report "settled", which the exponential damper cannot do without an epsilon snap |
| **Anticipatory vertical** | Pan *down* when the player is falling fast, to reveal the landing | A special case of look-ahead applied to `getVy()`; cheap, and the single highest-value item in this table |
| **Pixel snapping** | Round the final camera position to whole pixels | Only matters if the renderer moves to a pixel-art target; at the current 1-world-unit-per-player scale it is not relevant yet |

---

## Interaction with the rest of the engine

```mermaid
graph TD
    Main["Main.render()"] --> Input["input()"]
    Main --> Logic["logic()"]
    Main --> Draw["draw()"]

    Input --> PC1["playerCamera.controls()<br/>zoom input, free-look button"]
    Logic --> Phys["PhysicsWorld.step(delta)"]
    Phys --> PC2["playerCamera.update(delta)"]
    PC2 --> Cam["viewport.getCamera().position/.zoom<br/>+ camera.update()"]
    Draw --> Cam
    Draw --> HUD["hudViewport — Menus"]

    PC2 -->|reads| Player["Player: getX/getY/getVx/getVy/isGrounded"]
    PC2 -->|reads| CC["class-owned camera constants"]
```

- **Update order is load-bearing.** `playerCamera.update(delta)` must run *after*
  `PhysicsWorld.step(delta)` — reading the player's pre-step position gives a camera that is one frame
  behind, which at 10 units/second is a visible lag independent of the deliberate damping lag.
- **`Player` needs no changes.** Everything the camera reads (`getX`, `getY`, `getVx`, `getVy`,
  `isGrounded`) is already public. The camera is a pure consumer.
- **`Player.hasInstance()` matters.** The camera must not force the singleton — and its atlas load —
  into existence. Guard with `hasInstance()` and idle when there is no player, the pattern that method
  exists for.
- **`Solids` is untouched.** Rendering already goes through the projection matrix; nothing in
  `Solids.drawFill`/`drawWireframe` knows where the camera is.
- **The editor gets better, not worse.** A movable, zoomable camera is a prerequisite for editing a
  level larger than one screen, which is currently impossible. `EditorMenu` unprojects through the
  world viewport and keeps working unchanged.
- **Testability.** The damping and deadzone math should live in methods that take
  `(current, target, delta)` and return a position — no `Gdx.graphics.getDeltaTime()` reached for
  internally. That is the difference between a camera that can be unit-tested headlessly and one that
  cannot, and it is the same delta-injection discipline that `PhysicsWorld.step(delta)` already
  follows.

---

## Settled in review

| Question | Decision |
|---|---|
| Free-look binding | Right mouse button, suppressed while an editor tool is active — see [Part 3](#the-editor-already-owns-the-right-mouse-button) |
| Free-look vs. teleport | Independent; `snapToTarget()` leaves the look offset alone |
| Bounds authoring | Level format refactor is in scope; confiner size from global config with defaults |
| Zoom ownership | Both, with a per-zone `zoomControl` of `OVERRIDE` or `UPHOLD` |
| `InputProcessor` for the wheel | Keyboard zoom first as its own item, mouse wheel as a separate one |
| Vertical bias | Variable: engine default → level global property → zone override |
| Screen shake | Dropped |
| ECS | Inputs (`CameraTarget`, `CameraZone`) are components; the camera is not an entity |

## Remaining open questions

1. **The level properties file format.** A properties refactor is agreed; whether the block is
   `properties.csv` in the existing key-value-per-line spirit of `solids.csv`, or JSON via libGDX's
   `Json`, is left to the item that builds it. The constraint that matters is that a level with no
   properties file must still load.
2. **Zone shape.** Rectangles are assumed throughout. Convex polygons would reuse `Polygon2` and the
   editor's existing polygon tool, at the cost of a per-frame point-in-polygon test instead of four
   comparisons. Not decided; rectangles are the safe default and the containment query is small enough
   to swap.
3. **Zoom-to-fit vs. `zoomControl`.** If zoom ever becomes derived from a target bounding box, it is a
   third writer to the zoom damper alongside the player and the zone. Out of scope here, but the
   reconciliation is not obvious and should not be discovered by accident.
