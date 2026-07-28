# P2-06 — `curves.csv` save and load

**Stage:** 2 · **Depends on:** [03](03-curve-solid.md), [04](04-curve-validator.md),
[part-1/10](../part-1/10-level-list-refresh.md), [part-1/11](../part-1/11-save-base-shape.md)

## Context

`solids.csv` is one line per polygon of `"x y,"` vertices, with **no type tag**. `LevelLoader` creates
a plain `Solid` for every line; `LevelSaver` writes every solid the same way. There is nowhere in that
format to say "this one is a curve", and retrofitting a discriminator column means touching every
existing level file and both ends of the round trip.

The alternative is a **sibling file**: `curves.csv` in the same level directory, one line per closed
loop. The existing loader is left completely untouched, levels with no curves are byte-identical, and
a level directory stays self-describing by the presence or absence of a file.

This depends on [part-1/10](../part-1/10-level-list-refresh.md) and
[part-1/11](../part-1/11-save-base-shape.md) because both are unresolved problems *in the same flow*:
saved levels are currently invisible to the level list (different `Gdx.files` roots), and saved
geometry is position-transformed rather than base + position. Adding a second file to a flow with
those two open is how you end up fixing them twice.

## Scope

### In scope

- `curves.csv` format, writer, and reader.
- Validation on load, with a diagnostic, rather than admitting bad geometry silently.
- Absence of `curves.csv` is normal and silent.

### Out of scope

- Merging the two files, or adding a type tag to `solids.csv`.
- A binary or versioned format. CSV matches what is there; a version header can be added when
  something needs it.
- Per-curve friction. `friction` is `final DEFAULT_FRICTION` on `CurveSolid`, as on `Solid`.

## Definition of done

- Format, documented in `docs/level-format-and-io.md`:

  ```
  px py;A0x A0y,c1x c1y c2x c2y A1x A1y,c1x c1y c2x c2y A2x A2y,...
  ```

  A leading `position` token (matching [part-1/11](../part-1/11-save-base-shape.md)'s convention for
  `solids.csv`), then the initial anchor, then **one group of three points per segment**: the two
  control points and the segment's end anchor. The closing segment wraps to the initial anchor
  implicitly, exactly as `Polygon2.getEdges()` wraps with `(i + 1) % size`.

  This encoding relies on G⁰ — each segment's `p0` **is** the previous segment's `p3`, so storing it
  twice would let a hand-edited file express a loop that `CurveSolid.addSegment` would reject. Not
  storing it makes that unrepresentable.

- Round trip: save a curve level, clear, load, and the resulting `CurveSolid`'s base loop equals the
  original's segment for segment, to float tolerance.
- A level with `solids.csv` and no `curves.csv` loads with no curves and no warning.
- A level with both loads both; polygons and curves coexist in one level.
- A `curves.csv` that fails [04](04-curve-validator.md) causes the **level load to be rejected** with
  the validator's diagnostic, rather than loading geometry that will behave wrongly with no error.
  Test this with a figure-eight fixture.
- A malformed line (wrong token count, unparseable float) is reported with the line number, not an
  `ArrayIndexOutOfBoundsException`.
- `LevelSaver` drops curve solids that are not closed, mirroring the ≥3-vertex filter for polygons.
- `LevelLoaderTest` and `LevelSaverTest` cover all of the above.

## Implementation details

### Writer

Mirror [part-1/11](../part-1/11-save-base-shape.md)'s structure. `getLoop()` returns the **base**
segments, which is what should be written — not `getWorldLoop()`. That is the same LE10 mistake, and
it matters more here: a moving curve solid saved mid-orbit would have its world-space control points
frozen, which changes the shape's relationship to its own pivot, and the pivot is what
[part-3](../part-3/) rotation is defined against.

Write only `p1`, `p2`, `p3` per segment after the initial `p0`.

### Reader

```java
private static void loadCurves(FileHandle levelFile) {
    FileHandle curvesFile = levelFile.child("curves.csv");
    if (!curvesFile.exists()) {
        return;   // levels without curves are the normal case
    }
    ...
}
```

The `exists()` check is the whole backward-compatibility story — do not wrap it in a try/catch and
call that equivalent, because a genuinely unreadable file should still be an error.

`LevelLoader.loadSolids` currently calls `Solids.clearSolids()` first. `loadCurves` must **not** clear
again, and `clearSolids()` must be extended to clear curve solids too (or a new
`Solids.clearAll()` introduced) — otherwise loading a second level leaves the first level's curves in
place. That is the single most likely bug in this item; put a test on it.

### Validation on load

```java
ValidityReport report = CurveValidator.validate(curve.getLoop());
if (!report.valid()) {
    throw new RuntimeException("curves.csv line " + lineNumber + ": " + report.message());
}
```

`LevelLoader` already throws `RuntimeException` for a missing file, so this matches the existing
convention — and [part-1/09](../part-1/09-menu-status-line.md) is what makes that survivable, routing
the message to the status line instead of killing the render loop. Without 09 this is a crash on a
bad file; sequence accordingly.

Validating on load rather than trusting the writer is deliberate: level files are hand-editable, and
[04](04-curve-validator.md)'s whole argument is that invalid geometry fails *silently and
unrecoverably* at runtime.

### Trailing separators

`solids.csv` emits a trailing `,`, and `String.split(",")` drops trailing empty strings, so it
round-trips. Match that rather than being tidier — consistency between the two files is worth more
than saving a byte, and a reader written against one will be pointed at the other.
