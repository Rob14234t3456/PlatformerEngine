# P2-05 — Pen tool

**Stage:** 2 · **Depends on:** [03](03-curve-solid.md), [04](04-curve-validator.md),
[part-1/04](../part-1/04-editor-tool-modes.md), [part-1/05](../part-1/05-delete-tool.md),
[part-1/06](../part-1/06-rubber-band-preview.md)

## Context

The authoring half of the feature: **click to place an anchor, drag to shape the curve**, modelled on
Photoshop's path tool. A curve nobody can draw is worth nothing, which is why this is staged ahead of
any curve physics.

An interactive reference implementation exists at
[`docs/ideas/curve-solids/editor-mockup.html`](../../ideas/curve-solids/editor-mockup.html) —
open it in a browser. It is the specification for the interaction and the visual language; where this
document and the mockup disagree, the mockup is right about *feel* and this document is right about
*engine integration*.

One observation shapes the whole item: a cubic with `P₁ = P₀` and `P₂ = P₃` **is exactly the straight
segment `P₀ → P₃`**. So click-without-drag reproduces the polygon tool precisely, and the pen tool
subsumes it — one tool, and a level can mix straight and curved sections within a single shape with no
special-casing. Whether to keep `Tool: Polygon` as a separate mode is then purely a UX question, not
a capability one.

## Scope

### In scope

- `EditorTool.PEN` and its handler.
- Press/drag/release anchor placement with mirrored handles.
- Close-the-loop affordance on the first anchor.
- Live preview: the rubber-band cubic, handle lines, committed geometry.
- Live validation feedback (amber) via [04](04-curve-validator.md)'s `validateSegments`.
- Winding readout and auto-reverse on close.
- Commit to a `CurveSolid` via `Solids.createCurveSolid`.

### Out of scope

- Editing an existing curve — moving an anchor, re-dragging a handle, inserting a segment. Genuinely
  wanted, genuinely a separate feature with its own hit-testing and undo requirements. Deleting and
  redrawing is the workflow until then, which is why [part-1/05](../part-1/05-delete-tool.md) is a
  hard dependency.
- Undo.
- Retiring the polygon tool. Keep both until the pen tool has been used in anger.

## Definition of done

### Interaction

| Input | Result |
|---|---|
| Press on empty space | Place anchor `Aₙ` at the press point |
| Drag while held | Set `Aₙ`'s outgoing handle to `cursor − Aₙ`; the incoming handle mirrors to `Aₙ − (cursor − Aₙ)` |
| Release without dragging (below threshold) | **Corner point** — zero-length handles |
| Press+drag on the **first** anchor | Close the loop, setting the first anchor's incoming handle |
| Modifier + drag a handle | Break the mirror — independent handles, i.e. a `G⁰` corner |
| `Backspace` | Remove the last anchor |
| Right-click / `ESC` | Discard the whole in-progress loop |

- Nothing is registered with `Solids` until the loop closes. This fixes
  [LE3](../part-1/08-discard-in-progress-solid.md) by construction for the pen tool: right-click
  genuinely discards, because there was never anything to discard.
- Closing produces a `CurveSolid` whose loop is closed (`isClosed()`), clockwise, and passes
  [04](04-curve-validator.md).
- A loop drawn entirely with corner points produces a `CurveSolid` whose flattened polyline is
  exactly the equivalent polygon's vertices, under [07](07-tessellation.md)'s tessellation. Test
  this — it is the assertion that the degenerate-cubic equivalence actually holds in the
  implementation, not just on paper. The collision-level counterpart (same hit point, same normal as
  the equivalent `Solid`) is [09](09-curve-sweep.md)'s, since nothing collides with a curve until
  then.
- Closing an invalid loop is refused with the validator's diagnostic in the
  [status line](../part-1/09-menu-status-line.md), and the in-progress loop is **kept**, not
  discarded — losing the author's work because the last segment crossed an earlier one is the worst
  possible response.

### Visual language

| Colour | Meaning |
|---|---|
| **White** | Live, in-progress geometry — the handle being dragged, its mirror, the handle lines, the rubber-band curve from the last anchor to the cursor |
| **Grey** | Committed anchors and handles of the loop being built |
| **Green** | Closing affordance — shown on the first anchor when the cursor is near enough to close |
| **Amber** | Validation warning on a specific segment — cusp, self-intersection, curvature below `r_min` |
| **Red** | Delete-tool target (already established by [part-1/05](../part-1/05-delete-tool.md)) |

White for the live drag reads as "provisional" against both the grey committed geometry and the
white-on-grey world rendering, and it is the only element that moves with the cursor.

- Winding is displayed continuously (arrowheads plus `CW ✓` / `CCW — will be reversed`) and
  auto-corrected on close, exactly as [part-1/07](../part-1/07-winding-indicator.md) does.

## Implementation details

### Input model

This is the first editor tool that needs **press / drag / release** rather than
`isButtonJustPressed`. `Gdx.input.isButtonPressed(...)` gives held state; combine:

```java
boolean pressed  = Gdx.input.isButtonJustPressed(Input.Buttons.LEFT);
boolean held     = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
boolean released = wasHeldLastFrame && !held;
```

with `wasHeldLastFrame` a field updated at the end of `penControls()`. libGDX has no
`isButtonJustReleased`. Keep this state inside the pen handler, not on `EditorMenu` generally — it is
tool state and it must be reset by `discardInProgress()`.

Drag threshold: a small world-space distance from the press point, on the order of `.05f` (about a
quarter of a per-frame displacement). Below it, the release is a corner point. Compare in world
space, not screen pixels, so behaviour does not change with window size.

Mirror-break modifier: `Input.Keys.ALT_LEFT`, matching the mockup.

### In-progress state

```java
private final List<Vector2> anchors = new ArrayList<>();
private final List<Vector2> handlesIn = new ArrayList<>();   // relative to their anchor
private final List<Vector2> handlesOut = new ArrayList<>();
private Vector2 pressPoint;
private boolean mirrorBroken;
```

Anchors and handles are parallel lists, not `CubicSegment`s, because a segment needs *two* anchors and
the outgoing handle of anchor `n` is not known until the drag on anchor `n` finishes. Convert to
`CubicSegment`s only for preview and on commit:

```
segment i: p0 = A[i], p1 = A[i] + out[i], p2 = A[i+1] + in[i+1], p3 = A[i+1]
```

with the closing segment wrapping `i+1 → 0`.

Store **copies**. `viewport.unproject` mutates and returns its argument, and the tests mock it to
return a shared instance — the same trap called out in
[part-1/08](../part-1/08-discard-in-progress-solid.md).

### Live validation

Run `CurveValidator.validateSegments` on the provisional segment list on every frame where the cursor
moved, and tint the reported segment index amber. Do **not** run the `O(n²)` `validate` here — it
runs once, on close. If the close is refused, the report's segment index is what gets tinted, and the
tint persists until the offending anchor is removed with `Backspace`.

### Rendering a cubic with `ShapeRenderer`

`ShapeRenderer` has no Bézier primitive in `ShapeType.Line`. Draw a polyline by sampling
`CubicSegment.at(t)` at a fixed count — 16 subdivisions per segment is smooth at editor zoom and
costs nothing. Use `shapeRenderer.line(prev, next)` in a loop; do not build a `float[]` and call
`polyline`, which would need a fresh array per segment per frame.

This sampling is preview-only and is **not** the tessellation in [07](07-tessellation.md) — that one
is tolerance-driven and feeds the physics. Keeping them separate is deliberate: the preview wants
constant cost and the physics wants bounded error.

### Testability

`EditorMenuTest` can drive this the way it drives the existing tools — mocking
`Gdx.input.isButtonPressed`/`isButtonJustPressed` and `viewport.unproject` frame by frame. It is
verbose. Extract the pure part so most of the coverage does not need the mock:

```java
/** Builds the closed cubic loop implied by the current anchors and handles. */
static List<CubicSegment> buildLoop(List<Vector2> anchors, List<Vector2> in, List<Vector2> out);
```

and test that directly: three corner anchors produce three degenerate cubics equal to the triangle's
edges; mirrored handles produce `p1`/`p2` at the expected offsets; the closing segment wraps.
