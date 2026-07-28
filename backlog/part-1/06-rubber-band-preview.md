# P1-06 — Rubber-band preview of the in-progress edge

**Stage:** 0 · **Fixes:** LE5 · **Depends on:** [04](04-editor-tool-modes.md)

## Context

`Solids.draw` renders the committed vertices, so the polygon-so-far is visible. But there is no
rubber-band line from the last placed vertex to the cursor, and the closing edge is *implicit* —
`Polygon2.getEdges()` wraps with `(i + 1) % vertices.size()`. So **the shape you get is not the shape
you see** until you stop placing: the final edge back to the first vertex appears only after the last
click, and the edge you are currently aiming does not appear at all.

For polygons this is an annoyance. For [the pen tool](../part-2/05-pen-tool.md) it is disqualifying,
because a cubic's shape depends on two handles set at different times and cannot be predicted from
anchor positions alone. Building the affordance now, against the simple case, means the pen tool
inherits a working preview rather than inventing one.

## Scope

### In scope

- A white line from the last committed vertex to the cursor while the polygon tool is active with at
  least one vertex placed.
- A white line from the cursor back to the *first* vertex, once there are at least two, showing the
  closing edge that will exist on commit.
- Vertex markers on the committed vertices so the placed points are individually visible.

### Out of scope

- Curve previews — [part-2/05](../part-2/05-pen-tool.md).
- Snapping, grid, or angle constraints.
- Changing `Solids.draw` or `Solid.drawDebug`. The preview is *editor* rendering, not solid
  rendering, and belongs in `EditorMenu.draw`.

## Definition of done

- With the polygon tool active and one vertex placed, a line follows the cursor from that vertex.
- With two or more placed, both the aiming line and the closing line render, so the enclosed shape is
  fully visible before the next click.
- No preview renders when the tool is `NONE` or `DELETE`, or when no vertex has been placed.
- Committed vertices are marked (small cross or circle) so a double-placed vertex is visible.
- Test coverage here is limited by `ShapeRenderer` being a rendering concern; pin the *decision*, not
  the pixels — extract the preview geometry into a pure method and test that:

```java
/** The preview segments to draw for an in-progress polygon, in world space. Empty when nothing to preview. */
List<Line2> previewSegments(List<Vector2> placedVertices, Vector2 cursor)
```

  Cases: empty → empty; one vertex → one segment `v0 → cursor`; three vertices → two segments
  `v2 → cursor` and `cursor → v0`.

## Implementation details

### Where the geometry comes from

`currentSolid.getBaseVertices()` is an unmodifiable view of the *untransformed* vertices. A
solid created by the editor has `position = (0, 0)`, so base and world coincide — but do not rely on
that. Use `currentSolid.getShape().getVertices()` for drawing, which applies the transform, and note
in a comment that this is why.

### Rendering

Override `draw` in `EditorMenu` (the same override [05](05-delete-tool.md) adds; they coexist, one
per tool). `ShapeRenderer` is already inside `begin(ShapeType.Line)`. White is the default colour set
by `Main.draw()`, so nothing needs setting for the preview lines — but set it explicitly anyway, since
the delete tool's override may have left it red on the previous frame if the branches are ever
reordered.

`ShapeType.Line` cannot draw filled circles; use `shapeRenderer.circle(x, y, r, segments)` with a
small segment count, or two crossed lines. Prefer the cross — it stays legible at any zoom and costs
two lines instead of a polyline.

### Colour language

White = live/provisional, per the
[visual language table](../../docs/ideas/curve-solids/proposal.md#visual-language). Committed
geometry stays whatever `Solids.draw` renders it as. The pen tool will add grey for committed
in-progress geometry and green for the close affordance; do not introduce those here, since with only
one preview colour in play the distinction has nothing to distinguish itself from.
