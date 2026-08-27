# Proposal: `PlayerCamera` — a follow camera with deadzone, damping, zoom and free-look

> **Status: proposal / not implemented.** Nothing in this document exists in the codebase. Today
> [`Main`](../../../core/src/main/java/bob/platformer/engine/Main.java) builds one
> `ExtendViewport(12, 8)` in `create()` and never touches its camera again: the view is nailed to the
> world origin and the player walks off it.
>
> **Decisions taken** (see [Decisions](#decisions)): the camera is a `core` object that owns a
> *target* and writes to the existing viewport's camera, not a replacement for the viewport; damping is
> exponential and frame-rate independent; the HUD gets its own camera before anything else moves.
> **Left open:** [camera bounds authoring](#part-5--bounds-and-per-level-framing) and whether the
> free-look offset survives a player death/teleport.

## Contents

- [Motivation](#motivation)
- [Decisions](#decisions)
- [Staging](#staging)
- [Part 0 — Split the HUD off the world camera](#part-0--split-the-hud-off-the-world-camera)
- [Part 1 — Follow, deadzone and damping](#part-1--follow-deadzone-and-damping)
- [Part 2 — Zoom](#part-2--zoom)
- [Part 3 — Free-look](#part-3--free-look)
- [Part 4 — Platformer-specific behaviours](#part-4--platformer-specific-behaviours)
- [Part 5 — Bounds and per-level framing](#part-5--bounds-and-per-level-framing)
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

### Tunables live in a `CameraConstants` enum

Mirroring [`PhysicsConstants`](../../../core/src/main/java/bob/platformer/engine/PhysicsConstants.java)
exactly — a Lombok `@Getter @AllArgsConstructor` enum of named floats. It is the existing house pattern
for "numbers a designer will want to change", and it keeps the tuning surface enumerable in one screen.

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

## Staging

| Stage | What lands | Why here |
|---|---|---|
| **0** | Separate static `hudViewport`; `Menus` draws through it | Every later stage breaks the HUD without this |
| **1** | `PlayerCamera` with follow + deadzone + exponential damping; debug visualisation | The core feature; everything else modulates it |
| **2** | Zoom (input, smoothing, clamps), deadzone re-derived per zoom level | Needs a working camera to zoom |
| **3** | Free-look (hold button + mouse), with a return blend | Needs zoom, because look-radius scales with view size |
| **4** | Look-ahead, vertical bias, landing settle, snap-on-teleport | Polish that only reads as polish once 1–3 feel right |
| **5** | Per-level bounds/confiner, authored in the editor | Needs level-format work; independent of 1–4 |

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

**One thing genuinely breaks and must be fixed here:** `DebuggerMenu.bringPlayerToCursor()` and the
editor's vertex placement unproject through `viewport`, which is correct (they want *world* space), but
menu *hit-testing* — deciding which option the mouse is over — must unproject through `hudViewport`.
Any code that conflates the two has to be split. This is the whole reason Part 0 is its own stage.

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

Input: mouse wheel, plus keyboard fallback. libGDX delivers the wheel through `InputProcessor.scrolled`,
not through the polled `Gdx.input` API that everything in this engine currently uses, so this stage
brings in the first `InputAdapter` in the codebase. That is a real addition and worth noting; the
alternative (keyboard-only zoom) avoids it entirely and may be the right Stage-2 scope.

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

Hold a button (proposal: right mouse button, with a keyboard alternative for parity with the existing
keyboard-only control scheme) and the camera pans toward the cursor.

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

- **Vertical bias.** Grounded, bias the focus point slightly *above* the player, so more of the space
  ahead and above is framed than the floor underfoot.
- **Vertical follow stiffness.** While airborne, soften vertical follow further, or suppress it
  entirely for small hops. A camera that faithfully tracks every jump arc makes the world appear to
  bob. Suppressing it means a normal jump does not move the camera vertically at all, which is what
  most 2D platformers actually do.

The "platform snap" version of this — the camera tracks the last *grounded* Y and only moves vertically
when the player lands on a new level — is stronger still and is a cheap addition once `isGrounded()` is
already being read: store `lastGroundedY` on the frame grounding begins, and use it as the vertical
focus while airborne.

### Landing settle

On the grounded transition after a fall, briefly raise vertical stiffness so the camera catches up
quickly rather than drifting down for half a second after the player has already stopped. Purely a
stiffness modulation on a timer; no new pipeline stage.

### Snap on teleport

`DebuggerMenu.bringPlayerToCursor()` and level load both move the player discontinuously. Damping
toward the new position produces a long swoop across the level. `PlayerCamera` needs a `snapToTarget()`
that skips the damper for one frame, called from those two sites. Cheap, and its absence is immediately
obvious in use.

### Screen shake hook

Not a Stage-4 requirement, but the pipeline should have the seam: a final additive offset applied
*after* damping (so the shake is not itself smoothed away), decaying on a timer. Landing impact and
future hazards are the obvious consumers.

---

## Part 5 — Bounds and per-level framing

A confiner rectangle per level: the camera clamps so the view never shows outside it. Clamped before
damping so the camera decelerates into the edge.

This needs somewhere to *store* the rectangle, and the level format is currently `solids.csv` only —
polygons, nothing else (see [level-format-and-io.md](../../level-format-and-io.md)). So this stage is
really "the level format grows a non-solid record type", which is why it is sequenced independently of
1–4 and why the authoring question is left open.

An interim version with no format change: derive the bounds from the axis-aligned bounding box of all
`Solids`. Wrong in general (a level with one stray far-off platform gets useless bounds) but free and
better than nothing.

---

## Further suggestions

Things worth having eventually, listed with what they cost, not proposed for any stage:

| Mechanic | What it does | Cost |
|---|---|---|
| **Focus targets** | Camera temporarily frames a point of interest (a boss, a switch that just opened a door) by adding a weighted target | Needs a target-blending API; the single-target pipeline above does not generalise for free |
| **Zoom to fit** | Camera zooms out to keep several targets in view — multiplayer, or player + objective | Needs the target list too; zoom becomes derived rather than player-controlled, which conflicts with Part 2 |
| **Camera regions** | Volumes in the level that override camera settings on entry (a locked-Y corridor, a fixed camera in a boss arena) | The most gameplay value per unit of work here, but wholly gated on Part 5's level-format change |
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
    PC2 -->|reads| CC["CameraConstants"]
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

## Remaining open questions

1. **Free-look button binding.** Right mouse button is conventional but this engine is keyboard-only
   today and the level editor already owns mouse buttons. Needs a decision about whether free-look is
   suppressed while the editor is open, or bound to something else entirely.
2. **Does the free-look offset survive a teleport?** `snapToTarget()` clearly resets follow. Whether it
   also zeroes the look offset is a feel question, not a correctness one.
3. **Camera bounds authoring** — see [Part 5](#part-5--bounds-and-per-level-framing). Editor tool plus a
   level-format record, or derived from solids, or deferred entirely.
4. **Does zoom belong to the player or to the level?** Player-controlled zoom is a debug/editor
   affordance; a shipped platformer usually fixes it per region. Both can coexist (level sets the
   target, player offsets it), but that is a third input to the zoom damper and should be decided
   before Part 2 is built rather than retrofitted.
5. **Whether Stage 2 is worth an `InputProcessor`.** Introducing libGDX's event-driven input path for
   the scroll wheel alone is the largest structural change in this document. Keyboard-only zoom in
   Stage 2, with the wheel deferred, is a defensible smaller step.
