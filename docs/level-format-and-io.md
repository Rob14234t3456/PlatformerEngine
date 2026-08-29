# Level Format & I/O

## Directory layout

Levels are internal assets living under `assets/levels/<level-name>/`. Each subdirectory of
`assets/levels/` is one level. A level directory holds a required `solids.csv` and an optional
`properties.json`:

```
assets/levels/
├── fragments/solids.csv
├── simple_ladder/solids.csv
└── wall-bouncin/solids.csv
```

None of the shipped levels carries a `properties.json` today; see
[`properties.json` format](#propertiesjson-format) below.

`FilesIOMenu` lists these directories at startup (`LevelDirectory.levelsDirectory().list()`) and adds
one "loadLevel: `<name>`" menu option per entry.

The list is resolved from the **classpath** (`assets/` is on the desktop launcher's resource path;
`src/test/resources/levels` supplies the fixtures under test), falling back to
`Gdx.files.internal("levels")`. `Gdx.files.internal` alone is not enough because `FileHandle.list()`
is the one operation with no classpath fallback — it resolves against the process working directory,
so the list silently comes back empty whenever the JVM was not started from `assets/`. Note this read
root is still separate from the `Gdx.files.local` root that `LevelSaver` writes to; reconciling them
is [P1-10](backlog/part-1/10-level-list-refresh.md).

## `solids.csv` format

One **line per solid polygon**. Each line is a comma-separated list of vertices; each vertex is
`"<x> <y>"` (space-separated floats). Lines conventionally end with a trailing comma, which is harmless
(`String.split(",")` drops trailing empty tokens by default).

```csv
4.01 0.98,8.559999 3.55,7.5299997 1.3299999,
0.5 0.5,0.5 1.5,3.5 1.5,3.5 0.5,
```

This describes two polygons: a triangle and a rectangle. Vertex order defines the polygon's edges
(`vertex[i] -> vertex[(i+1) % count]`) and — per the collision algorithm's requirements — **must be
clockwise** for collision to behave correctly (see [physics-and-collision.md](physics-and-collision.md)).
`EditorMenu` enforces this at authoring time: it reports the winding on the status line while a
polygon is being drawn and reverses a counter-clockwise one on commit. Nothing in `LevelLoader` or
`LevelSaver` validates it, though, so **counter-clockwise solids already in existing level files are
not corrected on load** — they remain non-collidable from the outside until redrawn.

Coordinates are stored as **world-space, post-transform** vertices (`Solid.getShape()`, not
`Solid.getBaseShape()`) — i.e. for a moving solid, whatever position it happens to be at when "Save Level"
is pressed is what gets written to disk.

## `properties.json` format

`assets/levels/<level-name>/properties.json` holds that level's scalar configuration — the per-level
knobs that are not geometry. It is **optional**: a level directory with no `properties.json` loads
with every value at its default, and nothing is logged. Every level shipped today is in exactly that
state, and saving such a level does not create the file — see [Save flow](#save-flow).

`LevelLoader.loadLevel(FileHandle)` reads it before the solids and hands the result to
`LevelLoader.getLevelProperties()`. `LevelProperties` is a plain-data object whose public fields are
the schema; its field initialisers *are* the defaults, so a key absent from the file simply leaves the
initialiser in place.

```json
{
  "verticalBias": 0.75,
  "zones": []
}
```

### `verticalBias` — camera vertical bias

| Key | Type | Default | Meaning |
|---|---|---|---|
| `verticalBias` | float | `PlayerCamera.VERTICAL_BIAS` (`0.75`, world units) | Offset between the camera focus and the player along the Y axis |

A **positive** `verticalBias` moves the camera **up** relative to the player, so the player sits
**below** screen centre and more of the level above is visible — the right default for a level built
around ascending jumps. A **negative** value does the reverse, keeping the camera below the player so
more of the level beneath is visible — this is the descending-into-a-pit case, and it is a supported
value, not an edge case. A level with no `properties.json`, or one that omits the key, uses
`PlayerCamera.VERTICAL_BIAS`.

The value is in world units, deliberately not a fraction of the viewport: `ExtendViewport` changes
the world height with the window's aspect ratio, so a fraction would place the camera differently on
different monitors.

Changing levels at runtime picks up the new bias without a restart. The bias feeds the camera focus
point, which passes through the deadzone and position damping, so a mid-play level change produces a
smooth drift rather than a jump; a level *load* additionally calls `PlayerCamera.snapToTarget()`,
which places the camera correctly straight away.

### `zones` — camera zones

`zones` is an ordered array of authored rectangles. Each becomes an entity in `PhysicsWorld`'s ECS
`World` carrying a `CameraZone` component (`bob.platformer.engine.camera`), created by
`CameraZones.loadZones` during `LevelLoader.loadLevel` and destroyed again on the next load — so a
reload replaces a level's zones rather than accumulating them. The key is optional; a level without it
loads with no zone entities and behaves exactly as one that predates the feature.

```json
{
  "zones": [
    { "x": 0, "y": 0, "width": 32, "height": 18, "verticalBias": 1.5 },
    { "x": 24, "y": 0, "width": 40, "height": 24, "zoom": 1.8, "zoomControl": "OVERRIDE" }
  ]
}
```

| Key | Type | Default | Meaning |
|---|---|---|---|
| `x`, `y` | float | `0` | World-space position of the rectangle's lower-left corner |
| `width`, `height` | float | `0` | World-space extent from that corner |
| `verticalBias` | float | *absent* | Overrides `PlayerCamera.VERTICAL_BIAS` while the player is inside |
| `zoom` | float | *absent* | Zoom level applied while the player is inside |
| `zoomControl` | `"UPHOLD"` \| `"OVERRIDE"` | `"UPHOLD"` | Whether the player may zoom away from the zone's `zoom` |

`verticalBias` and `zoom` are **overrides, not a full replacement**: a zone that names only
`verticalBias` must not silently force the zoom to a default-initialised `0`. Presence in the file is
therefore recorded separately, as the `hasVerticalBias` / `hasZoom` flags on `CameraZone`, and the
camera reads those flags rather than the values alone. An unknown key inside a zone object is warned
about and skipped, exactly as at the top level; an unrecognised `zoomControl`, a `zones` value that is
not an array, and a zone entry that is not an object are all hard failures.

Containment is **inclusive on all four edges**, matching `Deadzone.contains`, and zones may overlap.
When a point falls in more than one, **the first zone in level-file order wins** — file order is
preserved by creating the zone entities in that order, and `CameraZones.zoneAt` sorts the query result
by entity id (which `World` hands out monotonically) because `World.entitiesWithInto` does not itself
promise an iteration order. Nothing blends between overlapping zones.

Zones are hand-written today; authoring them in the editor is
[C5-06](backlog/camera/part-5/06-zone-editor-tool.md). What the camera does with the values is
described in [C5-05](backlog/camera/part-5/05-zone-overrides.md) and implemented in `PlayerCamera`:
a zone's `verticalBias` overrides the level property, and its `zoom` is either imposed for as long as
the player is inside (`OVERRIDE`) or applied once on entry and then freely adjustable (`UPHOLD`).

**Format choice: libGDX `Json`**, not a second CSV. Camera zones
([C5-04](backlog/camera/part-5/04-camera-zone-entities.md)) are nested, repeated, heterogeneous
records with optional fields, which CSV encodes badly; `Json` is already on the classpath via libGDX,
reads straight into an annotation-free Java object, and leaves field initialisers alone for keys the
file omits.

Parsing is strict in one direction and lenient in the other:

- A **malformed** file is a hard failure. `LevelProperties` throws a `RuntimeException` naming the
  level and the offending detail (the parser's line number, or "the file is empty"). A silently
  ignored typo in a camera tuning value is far more expensive to debug than a startup crash.
- An **unknown key** is not a failure. It is skipped, and a line is printed naming the key and the
  level, so a stale or misspelled property is visible without blocking the load.

## Save flow

```mermaid
sequenceDiagram
    participant User
    participant FilesIOMenu
    participant LevelSaver
    participant LevelPropertiesSaver
    participant Solids
    participant FileHandle as local file

    User->>FilesIOMenu: select "Save Level"
    FilesIOMenu->>LevelSaver: saveSolidsToFile("tmp.csv", Solids.getInstance().getSolids())
    LevelSaver->>FileHandle: Gdx.files.local("/levels/tmp.csv/solids.csv")
    LevelSaver->>FileHandle: mkdirs() + createNewFile() if missing
    loop for each Solid
        LevelSaver->>Solids: solid.getShape().getEdges()
        LevelSaver->>LevelSaver: join each edge's start vertex as "x y,"
    end
    LevelSaver->>FileHandle: writeString(joined lines, append=false)
    FilesIOMenu->>LevelPropertiesSaver: saveZonesToFile("tmp.csv", CameraZones.zones())
    alt no zones and no existing properties.json
        LevelPropertiesSaver-->>FilesIOMenu: return without writing
    else
        LevelPropertiesSaver->>FileHandle: read and re-parse the existing properties.json, if any
        LevelPropertiesSaver->>LevelPropertiesSaver: replace only the "zones" node
        LevelPropertiesSaver->>FileHandle: writeString(prettyPrint(json), append=false)
    end
```

`LevelPropertiesSaver` is the only write path for `properties.json`, and it is deliberately
**read-modify-write**: it re-parses whatever is already on disk as a raw `JsonValue` tree, swaps out
the `zones` node, and writes the tree back. Keys the editor does not model — `verticalBias`, `bounds`,
or anything added later — therefore survive a save untouched. A level with no zones **and** no
existing `properties.json` gets no file at all, so saving a level that never had properties does not
create an empty stub. Saving an empty zone list to a level that *does* have a properties file empties
its `zones` and leaves the rest alone.

Only `zones` is written today. `verticalBias` and `bounds` are load-only: there is no editor
affordance for them, so a hand-authored value round-trips but cannot be changed from inside the game.

Note that despite the `.csv`-looking name, `"tmp.csv"` is used as a **directory name**
(`LEVEL_PATH + levelName + SOLIDS_FILENAME` → `/levels/tmp.csv/solids.csv`), following the same
one-directory-per-level convention as the shipped levels. `FilesIOMenu.DEFAULT_SAVE_FILENAME` is a
misleading name for what's really a level/directory name.

## Load flow (per-level menu buttons — works correctly)

```mermaid
sequenceDiagram
    participant User
    participant FilesIOMenu
    participant LevelLoader
    participant Solids
    participant FileHandle as internal file

    User->>FilesIOMenu: select "loadLevel: wall-bouncin"
    FilesIOMenu->>LevelLoader: loadLevel(directoryFileHandle)
    LevelLoader->>FileHandle: exists()?
    LevelLoader->>Solids: clearSolids()
    LevelLoader->>FileHandle: directoryFileHandle.child("solids.csv").readString()
    loop for each non-empty line
        LevelLoader->>Solids: createSolid().getBaseShape()
        loop for each "x y" token
            LevelLoader->>LevelLoader: parseFloat, parseFloat -> Vector2
            LevelLoader->>LevelLoader: newSolidShape.addVertex(vertex)
        end
    end
```

This path works because `file` (from `levelsFile.list()`) is already a **directory** handle, so
`.child("solids.csv")` correctly resolves to `.../wall-bouncin/solids.csv`.

## Load flow (`"Load Level"` button — ⚠️ broken)

```mermaid
sequenceDiagram
    participant User
    participant FilesIOMenu
    participant LevelLoader

    User->>FilesIOMenu: select "Load Level"
    FilesIOMenu->>LevelLoader: loadLevel("tmp.csv")
    Note over LevelLoader: filePath = "/levels/" + "tmp.csv" + "/solids.csv"<br/>= "/levels/tmp.csv/solids.csv"  (already points AT the file)
    LevelLoader->>LevelLoader: loadLevel(FileHandle for that file)
    LevelLoader->>LevelLoader: loadSolids(levelFile)
    Note over LevelLoader: levelFile.child("solids.csv")<br/>= "/levels/tmp.csv/solids.csv/solids.csv" ❌ does not exist
    LevelLoader--xUser: GdxRuntimeException on readString()
```

`LevelLoader.loadLevel(String)` builds a path that already includes `solids.csv`, then hands it to
`loadLevel(FileHandle)` → `loadSolids(FileHandle)`, which appends `.child("solids.csv")` **again** — the
same helper that works correctly for directory handles double-appends the filename for this call path.
See [code-review-report.md](code-review-report.md) for the full write-up (this is the most user-visible
bug found).

## A second, independent way to corrupt a save

`EditorMenu`'s constructor unconditionally seeds `currentSolid = Solids.createSolid()` — an **empty,
0-vertex** `Solid` — into the global registry as soon as the editor menu is constructed (i.e. at app
startup), before the user has placed anything. If that empty solid is still in the list when "Save Level"
runs (which it will be, unless the user happens to discard it first), `LevelSaver` writes it out as a
**blank line** in `solids.csv`. Reloading that file crashes with `NumberFormatException` when the loader
tries to `Float.parseFloat("")` on the empty line. See
[code-review-report.md](code-review-report.md) for details and reproduction steps.
