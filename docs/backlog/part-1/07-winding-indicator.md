# P1-07 — Winding indicator and auto-reverse

**Stage:** 0 · **Fixes:** LE4 · **Depends on:** [04](04-editor-tool-modes.md) ·
**Blocks:** [part-2/04](../part-2/04-curve-validator.md)

**Implementation notes — two deviations from the DoD below.**

1. *The status line reads `CW - ok` / `CCW - will be reversed`, not `CW ✓`.* `assets/arial.fnt` has
   no glyph for U+2713 (it has the em-dash but not the tick), so the DoD's wording would have
   rendered as a missing-glyph box. ASCII also matches this menu's other status messages.
2. *`Solid.reverseWinding()` is called on the committed solid, not on the pending buffer.* [08](08-discard-in-progress-solid.md)
   landed first, as this item recommended, so the reverse hooks into `commitPolygon()` after
   `pendingVertices.forEach(solid::addVertex)` — no per-vertex reversal was needed. The
   `signedArea` shoelace is additionally exposed as a static taking a `List<Vector2>`, so the live
   readout can ask about the in-progress buffer without building a throwaway `Polygon2` per frame.

The arrowheads live in `Solids.draw`, which iterates `EdgeTable` rows — those *are* the committed
edges, already in world space. That means they render in the normal debug view, not only while the
editor is open; deliberate, since it is the same view the author is looking at.

## Context

[`PhysicsSystem.step`](../../../core/src/main/java/bob/platformer/engine/physics/PhysicsSystem.java)
accepts a hit only from the correctly wound side:

```java
float determinant = EdgeMath.determinant(ex1, ey1, ex2, ey2, x, y, trajectoryEndX, trajectoryEndY);
if (determinant <= 0) {
    continue;
}
```

The engine's convention is **clockwise**. The editor says nothing about winding whatsoever. A polygon
drawn counter-clockwise is therefore **silently non-collidable from the outside** — and collidable
from the inside — while looking identical in debug draw to a correct one. Nothing warns, nothing
corrects it, and the symptom ("the player falls through this one platform") reads as a physics bug
rather than as invalid authoring.

This is the largest usability defect in the editor as it stands. It is also the exact polygon
analogue of curve invariant [C4](../../ideas/curve-solids/proposal.md#the-invariants), so fixing
it now builds the affordance curves will need and gives the validator a tested primitive to start
from.

## Scope

### In scope

- A signed-area primitive on `Polygon2`.
- A live winding readout while drawing.
- Direction arrowheads on committed edges so the winding is visible, not just stated.
- **Auto-reverse** on commit when the polygon is counter-clockwise.

### Out of scope

- Validating self-intersection. A self-intersecting polygon has an ambiguous winding and the signed
  area is the difference of the lobes; that is [part-2/04](../part-2/04-curve-validator.md)'s
  problem, and this item should not pretend to catch it.
- Fixing existing counter-clockwise solids already saved in level files. A separate migration
  question — flag it, do not do it here.
- Changing the clockwise convention itself.

## Definition of done

- `Polygon2.signedArea()` exists, tested in `Polygon2Test`, with the sign convention documented
  against the engine's y-**up** world space: a **clockwise** polygon has **negative** signed area.
  (The [mockup](../../ideas/curve-solids/editor-mockup.html) uses the opposite comparison
  because canvas y is down — do not copy its `> 0` test without flipping it.)
- `Polygon2.isClockwise()` and `Polygon2.reverse()`.
- While the polygon tool has ≥3 vertices placed, the menu status line reads `CW ✓` or
  `CCW — will be reversed`.
- Each committed edge draws a small arrowhead at its midpoint pointing along the edge direction.
- On commit, a counter-clockwise polygon has its vertex order reversed before it is handed to the
  physics model, and the resulting solid collides correctly from the outside.
- Test: build a counter-clockwise square through the editor, commit, then drive
  `PhysicsWorld.step` with a particle falling onto it from above and assert it lands. This is the
  test that actually pins the bug — asserting the vertex order alone would pass on an
  implementation that reversed the wrong thing.
- Test: a clockwise square is **not** reversed (idempotence — reversing a correct polygon is exactly
  as broken as not reversing an incorrect one).
- `docs/physics-and-collision.md` gains a note that winding is enforced at authoring time.

## Implementation details

### Signed area

Shoelace:

```java
public float signedArea() {
    float sum = 0f;
    for (int i = 0; i < vertices.size(); i++) {
        Vector2 a = vertices.get(i);
        Vector2 b = vertices.get((i + 1) % vertices.size());
        sum += (a.x * b.y) - (b.x * a.y);
    }
    return sum / 2f;
}
```

Positive for counter-clockwise in a y-up right-handed frame, negative for clockwise. Fewer than three
vertices gives `0` — treat that as "no opinion" and neither warn nor reverse, since degenerate solids
are [08](08-discard-in-progress-solid.md)'s problem.

`reverse()` must reverse the *live* `vertices` list in place, or return a new `Polygon2` — but
`Solid.baseShape` is deliberately not exposed (see `Solid.getBaseVertices()`'s javadoc: handing out
the live polygon lets a caller change the edge count behind `shapeDirty`). So the reverse has to go
through `Solid`:

```java
/** Reverses the base shape's vertex order and marks it dirty. Used by the editor to enforce clockwise winding. */
public void reverseWinding() {
    baseShape.reverse();
    shapeDirty = true;
}
```

Setting `shapeDirty` is essential — without it `syncSolids` takes the position-only path and the
edge rows keep the old, wrong order.

### Where auto-reverse fires

On **commit**, meaning: when the polygon tool's in-progress solid is finished. Today "finished" is
implicit (the user just stops clicking), which is exactly the problem
[08](08-discard-in-progress-solid.md) addresses. Sequence the two so that after 08 there is a real
commit action to hang this off. If 07 lands first, fire the reverse on every vertex placement past
the third — correct, and slightly noisy in that the shape can flip orientation as it is drawn.
Prefer landing 08 first.

### Arrowheads

At each edge's midpoint, draw two short lines from `mid` back along the edge direction, rotated
`±150°`. Length on the order of `.1f` world units.

```java
Vector2 dir = edge.getVector().nor().scl(ARROW);
shapeRenderer.line(mid, mid.cpy().sub(dir.cpy().rotateDeg(20f)));
shapeRenderer.line(mid, mid.cpy().sub(dir.cpy().rotateDeg(-20f)));
```

Note `Vector2.rotateDeg` mutates in place — the `cpy()` calls are load-bearing.

### Why auto-reverse rather than reject

Reversing is unambiguous for a simple closed loop, and there is exactly one thing the author could
have meant. Refusing to commit would force them to redraw the whole shape backwards, which is a
worse outcome for a defect they cannot currently even see. The readout is what keeps it from being
surprising: they are told before they commit, and told again by the arrowheads afterwards.
