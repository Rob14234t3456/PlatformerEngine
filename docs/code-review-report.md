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

### 3. Collision resolution accepts the first intersecting edge, not the nearest one

**Where:** [`Particle.java:47-69`](../core/src/main/java/bob/platformer/engine/objects/particles/Particle.java#L47-L69)

The nested loop over `solids` → `solid.getShape().getEdges()` keeps whichever qualifying intersection it
finds **first** (guarded only by `Objects.isNull(onSolid)`), in registry/iteration order — not the one
closest to the particle's starting position along the trajectory. The code even has a `TODO` acknowledging
a related correctness gap (sharp-corner "catching" on triangles). At normal player speeds against simple,
well-separated geometry this is invisible, but with fast motion, thin/overlapping solids, or corners, the
particle can resolve against the wrong surface, or a nearer, intended surface can be skipped in favor of a
farther one iterated earlier.

**Suggested direction:** track the intersection with the smallest trajectory-parametric `t` across all
solids/edges, and resolve against that one, instead of stopping at the first match.

---

### 4. `Solids`' static list is only initialized by an unrelated, order-dependent side effect

**Where:** [`Solids.java:12-24`](../core/src/main/java/bob/platformer/engine/objects/solids/Solids.java#L12-L24), [`Particle.java:24-32`](../core/src/main/java/bob/platformer/engine/objects/particles/Particle.java#L24-L32), [`Main.java:44-48`](../core/src/main/java/bob/platformer/engine/Main.java#L44-L48)

`Solids.createSolid()`, `clearSolids()`, `logic()`, and `draw()` all touch the static field
`private static List<Solid> solids;` directly, without ever calling `getInstance()`. That field is only
ever assigned inside the private `Solids()` constructor, which only runs the first time `getInstance()` is
called. Today this works only because `Main.create()` happens to call `Player.getInstance()` (line 44)
*before* constructing `EditorMenu` (line 48, whose constructor calls `Solids.createSolid()`), and
`Player`'s superclass constructor (`Particle()`) happens to call `Solids.getInstance()` as a side effect
(to cache a `Solids solids` field it doesn't strictly need). Reorder those two lines in `Main.create()` —
or add any new code path that calls `Solids.createSolid()`/`logic()`/`draw()` before `Player` is ever
constructed — and `solids` is `null`, throwing an immediate `NullPointerException`.

**Suggested direction:** initialize `solids` at field-declaration time (`= new ArrayList<>()`) instead of
inside the lazily-invoked constructor, removing the hidden ordering dependency entirely.

---

### 5. `Particle.onSolid` is `static`, but conceptually per-instance

**Where:** [`Particle.java:21`](../core/src/main/java/bob/platformer/engine/objects/particles/Particle.java#L21)

```java
public static Solid onSolid;
```

This represents "what solid is *this particle* currently standing on," but it's declared `static`, so it's
shared across every `Particle` instance that will ever exist. It's harmless today only because `Player` —
the sole `Particle` subclass ever instantiated — is itself a singleton. Elsewhere it's referenced via the
subclass name (`Player.onSolid` in [`Solid.java:30`](../core/src/main/java/bob/platformer/engine/objects/solids/Solid.java#L30)), which is legal Java but a well-known lint smell (static member accessed through a subtype), and a
readable hint that the field's "static-ness" wasn't a deliberate choice about *this* usage.

**Suggested direction:** make `onSolid` (and `onSolidEdge`, which is already correctly instance-level) a
plain instance field.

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

### 9. `Solid.getShape()` deep-copies and re-transforms the polygon on every call, with no caching

**Where:** [`Solid.java:35-37`](../core/src/main/java/bob/platformer/engine/objects/solids/Solid.java#L35-L37), called from [`Particle.java:47-48`](../core/src/main/java/bob/platformer/engine/objects/particles/Particle.java#L47-L48) and [`Solids.java:50-52`](../core/src/main/java/bob/platformer/engine/objects/solids/Solids.java#L50-L52) via `drawDebug`

`getShape()` always does `baseShape.cpy().transform(position)` — a fresh `ArrayList<Vector2>` plus a fresh
`Vector2` per vertex. It's called once per solid per particle in `physicsStep()` *and again, independently,*
by `drawDebug()` every frame — so each solid's full shape is rebuilt from scratch twice per frame per
particle, none of it reused. Fine at the current scale (a handful of solids, one particle), but it's an
avoidable per-frame allocation that will show up in GC pressure as solid/particle counts grow.

### 10. `OscillatingSquare`'s motion is frame-rate dependent

**Where:** [`OscillatingSquare.java:21`](../core/src/main/java/bob/platformer/engine/objects/solids/OscillatingSquare.java#L21)

```java
frameTime = (frameTime + .01f) % 2;
```

Every other moving thing in the engine (`Particle.physicsStep`, `Player.controls`) scales its motion by
`Gdx.graphics.getDeltaTime()`. `OscillatingSquare` instead advances by a fixed `0.01` **per logic tick**,
so its oscillation speed changes with frame rate — faster on a high-refresh-rate display, slower under
load — unlike the delta-time-scaled physics it's meant to interact with (including carrying the player,
per `Solid.logic()`'s `Player.onSolid == this` check).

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
