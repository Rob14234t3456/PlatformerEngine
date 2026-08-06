# Code Review Report

Findings from reading the current state of the codebase while writing the rest of the [docs](README.md).
Ordered by severity. File:line references are to the working tree as of this writing.

Legend: 🔴 Critical (crashes / data corruption in normal use) · 🟠 High (real bug or serious fragility,
not necessarily hit yet) · 🟡 Medium (architectural smell, maintenance/perf risk) · ⚪ Low (style/minor)

---

## 🔴 Critical

### 1. Saving a level after using the editor reliably corrupts the file, and reloading it crashes

**Where:** [`EditorMenu.java:22`](../core/src/main/java/bob/platformer/engine/menu/levelEditor/EditorMenu.java#L22), [`LevelSaver.java:18-27`](../core/src/main/java/bob/platformer/engine/files/LevelSaver.java#L18-L27), [`LevelLoader.java:33-43`](../core/src/main/java/bob/platformer/engine/files/LevelLoader.java#L33-L43)

`EditorMenu`'s constructor unconditionally does `currentSolid = Solids.createSolid();` — this creates an
**empty, 0-vertex** `Solid` and adds it to the global `Solids` registry immediately, before the user has
placed a single vertex. Every right-click while in place-mode does the same thing again to "start a new
polygon," so any editing session accumulates at least one (often more) empty solids in the list unless the
user is careful to never right-click without having placed vertices first.

**Failure scenario:**
1. Launch the game, open the editor (`F2`), press "Load Level" or just leave the default test solids in
   place, open Files I/O (`F3`) and click "Save Level".
2. `LevelSaver` iterates every `Solid`, including the empty one. For 0 vertices, `getEdges()` is empty, so
   `edges.stream().map(...).reduce(...).orElse("")` produces an **empty string** for that solid's line.
   Unless that empty solid happens to be *last* in the list, its blank line lands in the *middle* of the
   file (Java's `split()` only strips **trailing** empty tokens, so an embedded blank line survives).
3. Click "Load Level" (or any `loadLevel:` button) to reload that file. `LevelLoader.loadSolids` does
   `Arrays.stream(fileLine.split(","))...map(pointString -> pointString.split(" "))...map(split ->
   new Vector2(parseFloat(split[0]), parseFloat(split[1])))`. For the blank line, `"".split(",")` is `[""]`,
   then `"".split(" ")` is again `[""]`, and `Float.parseFloat("")` throws `NumberFormatException` —
   uncaught, so it propagates out of the menu's `clickAction` and crashes the render loop.

**Suggested direction:** don't add a `Solid` to the registry until it has at least one vertex (e.g. only
call `Solids.createSolid()` lazily on the first placed vertex, and drop empty solids before they're ever
persisted), and have `LevelSaver`/`LevelLoader` skip/guard against zero-vertex or blank entries defensively
either way.

---

### 2. The "Load Level" button is unconditionally broken (path built twice)

**Where:** [`LevelLoader.java:17-21`](../core/src/main/java/bob/platformer/engine/files/LevelLoader.java#L17-L21) and [`LevelLoader.java:33-43`](../core/src/main/java/bob/platformer/engine/files/LevelLoader.java#L33-L43), used by [`FilesIOMenu.java:28-31`](../core/src/main/java/bob/platformer/engine/menu/levelEditor/FilesIOMenu.java#L28-L31)

`loadLevel(String levelName)` builds a path that **already ends in `solids.csv`**:

```java
String filePath = LEVEL_PATH.getPath() + levelName + SOLIDS_FILENAME.getPath();
// "/levels/" + "tmp.csv" + "/solids.csv" = "/levels/tmp.csv/solids.csv"
```

...then hands that `FileHandle` to `loadLevel(FileHandle)` → `loadSolids(FileHandle)`, which does
`levelFile.child("solids.csv")` — appending the filename **a second time**, producing
`/levels/tmp.csv/solids.csv/solids.csv`, which never exists. This throws a `GdxRuntimeException` from
`readString()` every single time the "Load Level" button (`FilesIOMenu`'s hardcoded
`LevelLoader.loadLevel(DEFAULT_SAVE_FILENAME)`) is used — independent of Bug #1 above.

The per-level buttons (`loadLevel: wall-bouncin`, etc.) work correctly because they call
`loadLevel(FileHandle)` directly with a **directory** handle from `FileHandle.list()`, so the single
`.child("solids.csv")` in `loadSolids` resolves correctly for *that* call path. The two overloads
implicitly expect different "shapes" of `FileHandle` (file vs. directory) despite one calling the other.

**Suggested direction:** pick one contract for `loadSolids`/`loadLevel(FileHandle)` — always take a
*directory* handle — and have `loadLevel(String)` pass `Gdx.files.local(LEVEL_PATH + levelName)` (no
`SOLIDS_FILENAME` suffix) instead of a pre-built file path.

---

## 🟠 High

### 3. ~~Collision resolution accepts the first intersecting edge, not the nearest one~~ (already fixed as of this writing)

**Where:** [`PhysicsSystem.java`](../core/src/main/java/bob/platformer/engine/physics/PhysicsSystem.java) (formerly `Particle.java`)

**Note:** this finding describes a bug that was apparently already fixed by the time this report was
written - the version of the collision loop present at the time of writing (and faithfully ported
into `PhysicsSystem.step` by the data-driven physics refactor, see
[data-model.md](data-model.md)) already tracks the intersection with the smallest trajectory-parametric
fraction across every solid/edge and resolves against that one, not whichever is iterated first. See
`step_resolvesAgainstNearestIntersection_notFirstIteratedOne` in `ParticleTest`, which pins this
as the current (correct) behaviour. The related sharp-corner "catching" gap noted by the code's own
`TODO` (now in `PhysicsSystem.step`) is a separate, still-open concern.

---

### 4. ~~`Solids`' static list is only initialized by an unrelated, order-dependent side effect~~ (resolved)

**Where:** [`Solids.java`](../core/src/main/java/bob/platformer/engine/objects/solids/Solids.java), [`PhysicsWorld.java`](../core/src/main/java/bob/platformer/engine/physics/PhysicsWorld.java)

**Resolved by the data-driven physics refactor (see [data-model.md](data-model.md)).** `Solids` no
longer holds its own lazily-initialized static list at all - it's a thin view over
`PhysicsWorld.getInstance().world()`, whose `World` (and the `ParticleTable`/`EdgeTable` alongside it)
is constructed eagerly at field-declaration time (`PhysicsWorld`'s fields are all `final`,
initialized where declared). There is no remaining lazy-singleton-as-side-effect ordering hazard.

---

### 5. ~~`Particle.onSolid` is `static`, but conceptually per-instance~~ (resolved)

**Where:** [`Particle.java`](../core/src/main/java/bob/platformer/engine/objects/particles/Particle.java)

**Resolved by the data-driven physics refactor.** Contact state is no longer a field at all - each
particle's row in `ParticleTable` carries its own `contactEdgeRow` (see
[data-model.md](data-model.md)), and `Particle.getContactSolid()`/`getContactEdge()` derive the
answer per-instance from it. `ParticleTest`'s `eachParticleHasIndependentContactState` pins the fix:
two particles landed on different solids (or one landed, one airborne) now hold correct, independent
state simultaneously, where the old shared `static` field could only ever represent one particle's
contact at a time.

---

### 6. Player's animation atlas is loaded four times and never released

**Where:** [`PlayerStates.java:15-16`](../core/src/main/java/bob/platformer/engine/objects/particles/player/PlayerStates.java#L15-L16)

```java
private final Animation<TextureRegion> animation;
private final TextureAtlas textureAtlas = new TextureAtlas(Gdx.files.internal("packs/pack.atlas"));
```

`textureAtlas` is an **instance field of the enum**, so each of the four constants (`IDLE`, `WALKING`,
`JUMPING`, `FALLING`) parses and loads `packs/pack.atlas` — and every texture page it references — into
its own separate `TextureAtlas`, four times over, at class-init time. None of the four are ever disposed
(no `dispose()` anywhere for `PlayerStates`), nor is the `BitmapFont` created in
[`Main.create()`](../core/src/main/java/bob/platformer/engine/Main.java#L36) ever disposed in
[`Main.dispose()`](../core/src/main/java/bob/platformer/engine/Main.java#L75-L78) (only `batch` and
`shapeRenderer` are). These are GPU-backed resources; in a short-lived desktop process this just wastes
load time and memory, but it's a real leak pattern.

**Suggested direction:** load one shared `TextureAtlas` (e.g. a `static` field on `PlayerStates`, or owned
by `Main`/an asset manager) and dispose it, plus the font, in `Main.dispose()`.

---

## 🟡 Medium

### 7. `Solids` mixes the static-utility and singleton patterns for no clear benefit

**Where:** [`Solids.java`](../core/src/main/java/bob/platformer/engine/objects/solids/Solids.java)

`createSolid`, `createOscillatingSquare`, `clearSolids`, `logic`, and `draw` are all `static`, operating on
a `static` list — but `getSolids()` is an *instance* method, requiring callers to fetch
`Solids.getInstance()` first even though the instance itself carries no per-instance state (it's a
singleton wrapping static data). Callers end up doing both `Solids.createSolid()` (static) and
`Solids.getInstance().getSolids()` (instance) to talk to what is, in practice, one global list. Pick one
pattern — either a pure static utility class, or a true singleton with instance-held (non-static) state.

### 8. `@Getter` on `Solid` exposes mutable internals as the primary mutation API

**Where:** [`Solid.java:11-19`](../core/src/main/java/bob/platformer/engine/objects/solids/Solid.java#L11-L19), used from [`OscillatingSquare.java:11,22-27`](../core/src/main/java/bob/platformer/engine/objects/solids/OscillatingSquare.java#L11), [`EditorMenu.java:44`](../core/src/main/java/bob/platformer/engine/menu/levelEditor/EditorMenu.java#L44), [`LevelLoader.java:37-41`](../core/src/main/java/bob/platformer/engine/files/LevelLoader.java#L37-L41)

Lombok's `@Getter` on `Solid` returns direct references to its mutable `position`/`velocity`/`baseShape`
fields. The rest of the codebase relies on this to mutate solids from the outside
(`getPosition().add(...)`, `getVelocity().set(...)`, `getBaseShape().addVertex(...)`) rather than through
purpose-built methods. This isn't wrong, exactly — it's the only mutation mechanism that exists — but it
means "getter" and "mutator" are the same method, which defeats the usual purpose of exposing a getter
instead of a public field and makes it easy to accidentally mutate state from code that only meant to read
it.

### 9. ~~`Solid.getShape()` deep-copies and re-transforms the polygon on every call, with no caching~~ (resolved for collision; still true for debug draw)

**Where:** [`Solid.java`](../core/src/main/java/bob/platformer/engine/objects/solids/Solid.java), [`PhysicsWorld.java`](../core/src/main/java/bob/platformer/engine/physics/PhysicsWorld.java)

**Resolved for the collision path by the data-driven physics refactor (see
[data-model.md](data-model.md)):** the sweep (`PhysicsSystem.step`) now reads pre-flattened rows from
`EdgeTable` and never calls `Solid.getShape()`. `PhysicsWorld.syncSolids()` still calls
`getShape().getEdges()` internally, but only for solids whose topology or position actually changed
since the last sync (a `shapeDirty` flag plus a per-entity remembered position), not once per
solid *per particle* every single frame regardless of change.

`Solid.drawDebug()` still calls `getShape()` directly and still rebuilds the polygon from scratch
every frame it's drawn - unlike the collision path, debug rendering isn't currently routed through
`EdgeTable`, so this half of the original finding stands.

### 10. `OscillatingSquare`'s motion is frame-rate dependent

**Where:** [`OscillatingSquare.java:21`](../core/src/main/java/bob/platformer/engine/objects/solids/OscillatingSquare.java#L21)

```java
frameTime = (frameTime + .01f) % 2;
```

Every other moving thing in the engine (`PhysicsSystem.step`, `Player.controls`) scales its motion by
`Gdx.graphics.getDeltaTime()`. `OscillatingSquare` instead advances by a fixed `0.01` **per logic tick**,
so its oscillation speed changes with frame rate — faster on a high-refresh-rate display, slower under
load — unlike the delta-time-scaled physics it's meant to interact with (including carrying the player,
per `Solid.logic()`'s `Player.getInstance().getContactSolid() == this` check).

### 11. `AbstractMenu` leaks `this` to a global registry from inside its own constructor

**Where:** [`AbstractMenu.java:31-36`](../core/src/main/java/bob/platformer/engine/menu/AbstractMenu.java#L31-L36)

```java
public AbstractMenu(int controlToggle) {
    CONTROL_TOGGLE = controlToggle;
    menuOptions = new ArrayList<>();
    Menus.addMenu(this);
}
```

`this` is published to `Menus`' global registry before the *subclass* constructor (e.g. `EditorMenu`,
which still needs to set `viewport`/`currentSolid`) has finished running. Nothing currently re-enters the
menu synchronously during construction, so this doesn't misbehave today, but it's a recognized Java
anti-pattern ("leaking `this` in a constructor") that becomes a real bug the moment anything does call back
into a half-constructed menu.

### 12. No automated tests anywhere in the repository

There is no `core/src/test` or `lwjgl3/src/test`. `README.md` and `build.gradle` both reference a `test`
Gradle task, but nothing exercises it. `util.geometry.Line2`/`Polygon2` in particular are pure,
deterministic math (line intersection, polygon transforms) with zero dependency on a running libGDX
application context — exactly the kind of logic that's cheap to unit test and where a regression (e.g. in
the intersection math driving all collision) would otherwise only surface as a gameplay bug.

### 13. Saved levels capture live/transformed state, not design-time shape

**Where:** [`Solid.java:35-37`](../core/src/main/java/bob/platformer/engine/objects/solids/Solid.java#L35-L37), [`LevelSaver.java:18-27`](../core/src/main/java/bob/platformer/engine/files/LevelSaver.java#L18-L27)

`LevelSaver` serializes `solid.getShape()` — the current, transformed vertex positions — rather than
`solid.getBaseShape()` plus its `position` separately. For a static `Solid` this is harmless, but for
anything with independent motion (`OscillatingSquare`), "Save Level" captures whatever position it happens
to be mid-orbit at the moment the button is clicked, not a stable, reproducible design-time shape.

### 14. Magic numbers throughout layout/tuning code

**Where:** [`AbstractMenu.java:22-23,119-122`](../core/src/main/java/bob/platformer/engine/menu/AbstractMenu.java#L22-L23) (row spacing/height, hardcoded display width `4f`), [`Player.java:106,109,113,131-134`](../core/src/main/java/bob/platformer/engine/objects/particles/player/Player.java#L106) (jump tuning `.15f`, `15f` degrees; sprite draw offsets `0.3f`/`1f`), [`OscillatingSquare.java:11,23-26`](../core/src/main/java/bob/platformer/engine/objects/solids/OscillatingSquare.java#L11)

Several of these interact in ways that make the duplication risky rather than just unreadable —
`OscillatingSquare`'s orbit center `(3, 3)` appears both as the constructor's initial position offset
(line 11) and independently inside the `logic()` oscillation formula (lines 23-26); changing one without
the other decouples the square's starting position from the circle it's supposed to orbit.

---

## ⚪ Low

### 15. `PhysicsConstants` uses an enum where `static final float` would do

[`PhysicsConstants.java`](../core/src/main/java/bob/platformer/engine/PhysicsConstants.java) models three
unrelated scalar tuning values (`GRAVITY`, `AIR_RESISTANCE`, `DEFAULT_FRICTION`) as an `enum` with a Lombok
`@Getter`, purely to get named-constant-with-a-value semantics. Works fine, but it's a heavier pattern than
necessary for values that aren't actually a closed set of interchangeable variants.

### 16. `MenuOption` has no first-class "display only" concept

**Where:** [`AbstractMenu.java:124`](../core/src/main/java/bob/platformer/engine/menu/AbstractMenu.java#L124), [`DebuggerMenu.java:29-30`](../core/src/main/java/bob/platformer/engine/menu/debug/DebuggerMenu.java#L29-L30)

Read-only rows (e.g. "Player x:", "Player y:") are implemented by passing `AbstractMenu::doNothing` — a
public no-op method that exists on every menu solely to be used as a placeholder `Runnable`.

### 17. Level I/O failures crash the game rather than surfacing an in-game error

**Where:** [`LevelLoader.java:24-25`](../core/src/main/java/bob/platformer/engine/files/LevelLoader.java#L24-L25), [`AbstractMenu.java:53-56`](../core/src/main/java/bob/platformer/engine/menu/AbstractMenu.java#L53-L56)

`LevelLoader` throws a generic `RuntimeException` if the target file is missing (or lets libGDX's
`GdxRuntimeException`/`NumberFormatException` propagate from parsing failures — see Bugs #1 and #2), with
nothing in `AbstractMenu`/`Menus` catching exceptions thrown from a `MenuOption`'s `clickAction`. Any level
I/O problem takes down the whole render loop instead of being reported to the user in-game.

### 18. Exact floating-point zero comparison in intersection math

**Where:** [`Line2.java:44`](../core/src/main/java/util/geometry/Line2.java#L44)

`if (determinant != 0)` compares a computed float to zero exactly. Near-parallel (but not exactly parallel)
lines produce a very large, numerically unstable intermediate result before the subsequent bounds check
ultimately rejects them — works in practice for this codebase's inputs, but is fragile compared to an
epsilon-based check.

### 19. Saved and browsable levels live in different filesystem roots

**Where:** [`FilesIOMenu.java:18-38`](../core/src/main/java/bob/platformer/engine/menu/levelEditor/FilesIOMenu.java#L18-L38), [`LevelLoader.java`](../core/src/main/java/bob/platformer/engine/files/LevelLoader.java), [`LevelSaver.java:30-31`](../core/src/main/java/bob/platformer/engine/files/LevelSaver.java#L30-L31)

`LevelSaver`/`LevelLoader.loadLevel(String)` operate on `Gdx.files.local(...)` (the user/working
directory), while `FilesIOMenu`'s auto-generated per-level buttons are built by scanning
`Gdx.files.internal("levels")` (the bundled `assets/levels`). A level saved via "Save Level" will never
appear in that auto-generated list — the two only happen to overlap for shipped levels, which are never
written to by `LevelSaver`.

### 20. `Player`'s control-key/tuning fields are declared after the constructor

**Where:** [`Player.java:26-31`](../core/src/main/java/bob/platformer/engine/objects/particles/player/Player.java#L26-L31)

`CONTROL_MOVE_RIGHT`/`CONTROL_MOVE_LEFT`/`CONTROL_MOVE_JUMP`/`MOVE_SPEED`/`JUMP_SPEED` are declared between
the private constructor and the rest of the class's methods, splitting the field declarations across two
non-adjacent blocks in source order — purely a readability nit.
