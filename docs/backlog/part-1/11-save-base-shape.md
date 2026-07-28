# P1-11 — Save the base shape plus position, not the transformed shape

**Stage:** 0 · **Fixes:** LE10 (#13) · **Blocks:** [part-2/06](../part-2/06-curves-csv-io.md)

## Context

[`LevelSaver`](../../../core/src/main/java/bob/platformer/engine/files/LevelSaver.java) serialises
`solid.getShape()` — the **position-transformed** polygon — and `LevelLoader` reads those vertices
straight back into a fresh `Solid` whose position is `(0, 0)`.

For a static solid that round-trips, because the transform is the identity. For an
`OscillatingSquare` it does not: whatever offset the square happened to have at the instant of the
save is baked into the vertices, and the reloaded square then oscillates about a shifted centre. Save
twice at different moments and get two different levels from the same authored content.

It gets worse for curves. A moving curve solid would have its world-space control points frozen
mid-orbit, which changes the shape's relationship to its own pivot — and the pivot is what
[part-3](../part-3/) rotation is defined against. The format needs to be right *before* a second file
is added alongside it.

## Scope

### In scope

- Serialise base vertices, and the solid's position, separately.
- Load them back into base shape + position.
- Keep the existing file readable (a level with no position column loads at position `(0, 0)`, which
  is exactly today's behaviour).
- Reject degenerate solids on save.

### Out of scope

- A solid *type* tag (`Solid` vs `OscillatingSquare`). Today's loader creates a plain `Solid` for
  every line and `Main.create()` hardcodes the oscillating square; making solid type persistent is a
  real feature and a separate item.
- Friction, velocity, or any other per-solid property. `friction` is `final` and always
  `DEFAULT_FRICTION`.
- The curves file — [part-2/06](../part-2/06-curves-csv-io.md).

## Definition of done

- Saving an `OscillatingSquare` mid-oscillation and reloading produces a solid whose **base**
  vertices match the original's base vertices exactly.
- Saving and reloading a static solid produces a byte-identical file on a second save (round-trip
  stability).
- Existing `assets/levels/*/solids.csv` files still load, unchanged, at position `(0, 0)`.
- Solids with fewer than three vertices are dropped on save, with the count reported. This
  supersedes the current `getEdges().isEmpty()` filter, which only catches the zero-vertex case — a
  one-vertex polygon yields one zero-length edge and a two-vertex one yields two opposite degenerate
  edges that the sweep will collide with from one side.
- `LevelSaverTest` and `LevelLoaderTest` cover the above, including the backward-compatible read.
- `docs/level-format-and-io.md` documents the new line format.

## Implementation details

### Format

Current line: `"x y,"` repeated, one line per solid.

Minimal backward-compatible extension — a leading position token separated from the vertex list by a
`;`:

```
px py;x0 y0,x1 y1,x2 y2,
```

On load: if the line contains `;`, split on it and parse the head as the position; otherwise the
whole line is vertices and position is `(0, 0)`. That is a two-line change in the loader and keeps
every existing file valid.

Rejected alternative: adding position as a fourth-and-fifth field of each vertex, or as a separate
`positions.csv`. Both are more invasive for the same information.

### Saver

```java
String output = solids.stream()
    .filter(solid -> solid.getBaseVertices().size() >= 3)
    .map(solid -> solid.getPosition().x + " " + solid.getPosition().y + ";"
        + solid.getBaseVertices().stream()
            .map(v -> v.x + " " + v.y + ",")
            .reduce("", String::concat))
    .reduce((a, b) -> a + "\n" + b)
    .orElse("");
```

Note the switch from `getShape().getEdges().stream().map(line -> line.vector1)` to
`getBaseVertices()`. The old expression reconstructed the vertex list by taking the first endpoint of
each edge — which is the same list, via a polygon copy and an edge-list allocation. Going direct is
both correct for this item and simpler.

`getBaseVertices()` returns an unmodifiable view of the live `Vector2`s — read-only use here, so no
copying needed, but do not hand the list to anything that mutates.

### Loader

```java
Solid newSolid = Solids.createSolid();
String[] parts = fileLine.split(";", 2);
String vertexPart = parts.length == 2 ? parts[1] : parts[0];
if (parts.length == 2) {
    String[] pos = parts[0].trim().split(" ");
    newSolid.setPosition(parseFloat(pos[0]), parseFloat(pos[1]));
}
```

`Solid` has no `setPosition` — `position` is a `final Vector2` exposed by Lombok's `@Getter`, so
`solid.getPosition().set(x, y)` works today but mutating through a getter is exactly the kind of thing
`getBaseVertices()`'s javadoc argues against. Add an explicit `setPosition(float, float)` on `Solid`
rather than reaching through the getter, and note that it does **not** need to set `shapeDirty` —
`syncSolids`'s `positionChanged` path handles position changes without a rebuild, which is the whole
reason that path exists.

### Trailing comma

The existing format emits a trailing `,` after the last vertex, and the loader survives it because
`String.split(",")` drops trailing empty strings. Keep it — changing it churns every checked-in level
file for no gain.
