# Proposal: `CurveSolid` — curved surfaces with momentum-preserving slide

> **Status: proposal / not implemented.** Nothing in this document exists in the codebase. It describes
> a proposed extension to the physics core documented in [physics-and-collision.md](../../physics-and-collision.md)
> and [data-model.md](../../data-model.md), plus the level-editor groundwork it depends on.
>
> **Decisions taken** (see [Decisions](#decisions)): cubic segments for authoring; closed loops only,
> no one-sided rails; editor work lands before physics work.
> **Left open:** [moving curve solids](#part-3--moving-curve-solids-approval-open), and whether
> `CurveTable` stores cubics or baked quadratics.

## Contents

- [Motivation](#motivation)
- [Decisions](#decisions)
- [Staging](#staging)
- [Part 1 — Level editor groundwork](#part-1--level-editor-groundwork)
- [Part 2 — Curve physics](#part-2--curve-physics)
- [Part 3 — Moving curve solids](#part-3--moving-curve-solids-approval-open)
- [Interaction with the rest of the engine](#interaction-with-the-rest-of-the-engine)
- [Remaining open questions](#remaining-open-questions)

An interactive prototype of the editor described in Part 1 is in
[`editor-mockup.html`](editor-mockup.html) — open it in a browser.

---

## Motivation

The engine currently collides a swept trajectory against straight line segments only. Every surface is
faceted, so a ramp redirects momentum in one discrete step and a "curve" built from many small solids
redirects it in a visible staircase of discrete steps. The gameplay goal here is the opposite: a
surface the player can **ride**, where velocity is continuously rotated by the surface tangent, speed
is preserved modulo friction, and leaving the surface at the right moment converts accumulated
horizontal speed into height (or vice versa). Halfpipes, loops, banked turns, launch ramps.

That mechanic is mostly *not* about the collision test. It is about what happens after the hit — see
[Resolve](#resolve-the-part-that-actually-produces-the-slide), which is where the design has the most
new work and the most risk.

---

## Decisions

These were open questions in the first draft and are now settled.

### Cubic segments, not quadratic — for authoring

Cubics give two independent handles per anchor, which is what makes a pen-tool workflow feel right and
what lets a single segment carry an inflection. Fewer segments per shape means fewer things to place,
fewer joints to get wrong, and a level file that reads closer to the author's intent.

The cost is real and is priced honestly in [What costs](#what-costs): the cubic root solve is the
single most GPU-hostile piece of the hot loop, and it is the one place fp32 conditioning bites.

**This decision is about the authoring representation only.** See
[the bake seam](#the-bake-seam-authoring-degree--table-degree) — the degree stored in `CurveTable`
is a separate, deferrable choice, and the engine already has exactly this pattern (`Solid`'s
`Polygon2` is authored, `EdgeTable`'s rows are baked from it).

### Closed loops only — no one-sided rails

A rail with free endpoints would drop the entire Jordan/validation apparatus, but it would also mean
the surface normal is undefined at the endpoints and ambiguous in the neighbourhood of them: a particle
arriving at a free end has no well-defined side to be on. Requiring a **well-defined outward normal at
every point the player can reach** is the stronger guarantee, and it is what makes the orientation
filter — and therefore `Player.jump()`, and therefore the detach condition — total rather than partial.

A rail can still be authored as a closed loop that is thin. A long flat loop is visually a rail and is
rideable on both sides, with the normal well-defined throughout.

### Editor first, physics second

See [Staging](#staging). The concrete reason is a dependency, not a preference:
[the delete tool cannot be built correctly until stale contact rows are fixed](#le1--stale-contact-row-survives-an-edgetable-rebuild),
and curve authoring cannot be built at all until there is a way to remove a shape you drew wrong.

### A maximum pick distance for the delete tool

The first draft left the delete tool's pick unbounded — a click anywhere in the level targets the
nearest solid, however far away. That is now settled the other way: the pick is bounded at
`MAX_PICK_DISTANCE = 2f` world units.

The bound was first set at `10f`, derived from screen coverage: the viewport is
`ExtendViewport(12, 8)`, half the diagonal of that minimum world size is `sqrt(6² + 4²) ≈ 7.21`, and
`10f` covers everything visible plus a margin. Using it showed that reasoning to be backwards — `10f`
is most of the visible world, so nearly every click still lands on *something* and the bound never
bites. `2f` makes the pick a proximity requirement instead: you click near what you mean to delete,
and a click in empty space is a no-op with a status message. Compared as squared distance against the
vertex-mean centroid, so no per-frame `sqrt` is needed.

What this costs: a solid placed more than 10 units from wherever the cursor currently is cannot be
deleted until the camera (or the solid) is closer. That is the intended trade — see
[Picking](#picking) for the rest of the reasoning, which previously argued the opposite. The mockup in
`editor-mockup.html` still implements the unbounded pick and is now behind the spec on this point.

### Circle-versus-curve: the degree question

> *"Would the circle–quadratic intersection then be a quartic? If so, and that wouldn't be too
> computationally heavy to solve, we could go that route instead."*

Yes — and the picture is better than that, because the degree that matters is not the one for
circle-versus-curve intersection.

**Direct answer.** A static circle of radius `r` centred at `C` meets `B(t)` where `|B(t) − C|² = r²`.
For a quadratic `B` that is degree 4 — a **quartic**, closed-form via Ferrari. For a cubic `B` it is
degree 6, a sextic, with no closed form. So the intuition is right.

**But that is not the test a circle particle needs.** The static-circle equation answers "does this
circle, sitting here, overlap the curve". A moving circle needs the *first* time of contact along its
trajectory, and the clean formulation of that is the **closest point on the curve** to a moving centre:
minimise `|B(t) − P|²`, i.e. solve `(B(t) − P) · B'(t) = 0`. Degrees:

| Test | Quadratic segment | Cubic segment |
|---|---|---|
| Line ∩ curve (today's sweep, generalised) | quadratic — 2 roots | cubic — 3 roots, Cardano |
| Static circle ∩ curve | **quartic** — Ferrari | sextic — no closed form |
| **Closest point on curve** (what a circle model actually needs) | **cubic** — Cardano | quintic — no closed form |
| Arc length `s(t)` | closed form | numerical quadrature |
| Curvature `κ(t)` | `const / \|B'(t)\|³` | full `\|B'×B''\| / \|B'\|³` |

The closest-point row is the operative one, and it lands on **the same Cardano solver the line-vs-cubic
sweep already needs**. That is a strong result: with quadratic segments in the table, adding the circle
model costs no new numerical machinery at all. With cubic segments it is a quintic — Abel–Ruffini, so
iterative, so exactly the unbounded data-dependent loop the whole design has been avoiding for GPU
reasons.

**Quadratics also collapse most of the validation work.** Two facts, both easy to prove:

- `B''` is constant for a quadratic, so writing `B'(t) = c₀ + c₁t` gives `B' × B'' = c₀ × c₁` — a
  **constant**. The signed curvature therefore never changes sign: a quadratic Bézier segment is
  always convex, and can never contain an inflection.
- A non-degenerate quadratic Bézier is an affine image of a parabola arc, and affine maps preserve
  simplicity, so **a quadratic segment can never self-intersect**.

Together those delete the intra-segment half of invariant [C2](#the-invariants) and the entire
loop/cusp/serpentine classification. What remains is a degenerate-collinear check for
[C3](#the-invariants), and `max κ` reduces to minimising the quadratic `|B'(t)|²` — closed form.

### The bake seam: authoring degree ≠ table degree

The two decisions above pull in opposite directions — cubics author better, quadratics compute better.
They do not have to be the same representation, and the engine already demonstrates the pattern:
`Solid` authors a `Polygon2`, and `PhysicsWorld.syncSolids` **bakes** it into `EdgeTable` rows that the
sweep reads. Nothing on the hot path ever sees the authored form.

```mermaid
flowchart LR
    A["CurveSolid<br/>authored cubics<br/><i>pen tool, level file</i>"]
    B["CurveTable<br/>baked segments<br/><i>swept by PhysicsSystem</i>"]
    C["tessellated polyline<br/><i>rendering, and stage 3's test oracle</i>"]
    A -->|"syncSolids: subdivide to tolerance"| B
    A -.->|"flatten to tolerance"| C
```

So: **author cubic, bake quadratic.** Cubic→quadratic subdivision is standard and well-understood — it
is what font rasterisers do to render PostScript cubics through a TrueType quadratic pipeline.
Subdividing a cubic into `n` quadratic pieces scales the cubic term by `1/n³` per piece, so the
approximation error falls as `O(n⁻³)`: doubling the split count cuts error roughly eightfold. At level
scale (a curve spanning a few world units, tolerance well under the player's size) that should be
**two to four quadratics per authored cubic** — against 8–32 line segments for comparable smoothness
from tessellation. The exact single-quadratic error bound should be checked against the reference
literature before implementation rather than taken from this document.

What this costs, stated plainly:

- One authored segment is no longer one table row, so `nextRow` chains are longer and the contact
  parameter `t` is in baked-segment space, not authored space. Mechanically fine; it is an extra
  indirection when debugging.
- Subdivision points lie *on* the curve with matching tangents, so `G¹` is preserved — the bake
  introduces no new corners.
- The bake runs in `syncSolids`, so it is on the topology-change path, not the per-frame path.

**This decision does not have to be made now.** No curve is collidable until the table exists, and
the bake seam is what makes the table degree cheap to change later. It is recorded here so the
authoring choice is not accidentally read as constraining the physics representation.

---

## Staging

Reordered from the first draft to put the editor work first, per the decision above.

| Stage | What lands | Why here |
|---|---|---|
| **0** | [Fix the existing editor bugs](#existing-editor-bugs) | Delete depends on the contact-row fix; everything depends on winding being visible |
| **1** | [Delete tool](#the-delete-tool) | The first destructive editor operation; establishes `Solids.destroySolid` and the pick/highlight machinery the pen tool reuses |
| **2** | [Pen tool](#the-pen-tool), curves tessellated for rendering | All the authoring, format, and validation work — the bulk of the calendar time — with **zero new physics code** |
| **3** | [Exact curve sweep + parameter-space contact](#part-2--curve-physics) | The actual mechanic, running on geometry that is already known-good |
| **4** | [Moving curve solids](#part-3--moving-curve-solids-approval-open) | Approval open |

> **Superseded, and recorded rather than rewritten.** This document's first draft had stage 2 flatten
> curves into `EdgeTable` and collide them as line segments, so a curve would be walkable several
> items earlier. The backlog dropped that — see
> [part-2/README](../../backlog/part-2/README.md) and
> [part-2/07](../../backlog/part-2/07-tessellation.md). Those rows must be withdrawn again the
> moment the exact sweep lands, and a curve present in both tables fails *silently*: nearest-hit-wins
> means the chord wins on concave arcs, leaving the particle resting a tolerance above the real
> surface. The backlog is authoritative where the two differ.

Stage 2 is still not a throwaway, but for narrower reasons than the first draft claimed. The
tessellation is needed permanently for debug draw and as the broad phase's fallback, and it makes an
excellent differential test oracle for stage 3 — a fine tessellation and the exact solve should agree
to within tessellation error, the same way `EdgeMathTest` pins `EdgeMath` against `Line2`. All three
want the flattening *algorithm*; none of them want edge rows. Its validation is also a *discrete*
simple-polygon test, far easier to get right than curve/curve intersection, so the validator can be
written and tested before it has to be correct on curves.

What stage 2 no longer buys is a playable curve. Nothing is walkable until the whole of stage 3 —
table, sweep, and contact advection — has landed.

---

## Part 1 — Level editor groundwork

The editor today is [`EditorMenu`](../../../core/src/main/java/bob/platformer/engine/menu/levelEditor/EditorMenu.java):
one boolean mode, one operation (append a vertex to the current solid at the cursor), and right-click
to stop. There is no delete, no undo, no vertex editing, and no feedback beyond the polygon-so-far
being drawn. Curves need a substantially richer tool, so this is the right moment to fix what is
already broken.

### Existing editor bugs

Findings against the current working tree. This is *not* the same list as
[code-review-report.md](../../code-review-report.md) — that report's #1 and #2 (the empty-solid seeding
and the double-appended `solids.csv` path) have since been fixed in the working tree. What follows is
what remains, plus what is newly visible.

#### LE1 🟠 Stale contact row survives an `EdgeTable` rebuild

**Where:** [`ParticleTable.contactEdgeRow`](../../../core/src/main/java/bob/platformer/engine/physics/ParticleTable.java),
[`PhysicsWorld.rebuildAllEdges`](../../../core/src/main/java/bob/platformer/engine/physics/PhysicsWorld.java)

`contactEdgeRow` is an **absolute row index** into `EdgeTable`. `rebuildAllEdges` calls
`edges.clear()` and re-appends every solid's edges from scratch, and never touches any particle's
contact row. Every editor action that changes topology — placing a vertex, creating a solid, loading a
level — triggers exactly that rebuild.

**It does not fire today, and the reason is ordering luck.** In `Main.logic()`:

```java
Solids.logic();                                              // reads contact, via Player.getContactSolid()
physicsWorld.syncSolids(Solids.getInstance().getSolids());   // may rebuild, invalidating indices
physicsWorld.step(Gdx.graphics.getDeltaTime());              // writes contact, valid against the new table
```

The only reader runs *before* the rebuild (against the still-intact old table) and the only writer runs
*after* it, so a stale index is always overwritten before anyone reads it against the new table. That
is an unstated invariant with no test pinning it, and it is one reordering away from `IntArray.get`
throwing out of range — `EdgeTable.ownerEntity(row)` has no bounds guard of its own.

**Why it matters here:** delete is precisely the operation that makes row indices shift, and it makes
the table *shrink*, which is the case where a stale index goes out of range rather than merely
pointing at the wrong solid.

**Suggested direction:** stop storing an absolute row. Contact identity should be
`(ownerEntity, indexWithinBlock)`, which is stable across a rebuild and resolves to a row through the
existing `EdgeBlockRef`. That also generalises directly to curves, where contact is
`(ownerEntity, segmentIndex, t)`. The cheap alternative — clearing every particle's contact on rebuild —
works, but costs the player a frame of "airborne", and so a lost jump, every time a vertex is placed.

#### LE2 🟠 `lastSyncedPosition` is never pruned

**Where:** [`PhysicsWorld.lastSyncedPosition`](../../../core/src/main/java/bob/platformer/engine/physics/PhysicsWorld.java),
[`Solids.clearSolids`](../../../core/src/main/java/bob/platformer/engine/objects/solids/Solids.java)

`clearSolids()` destroys every solid entity but leaves its entry in `lastSyncedPosition`, so the map
grows by one entry per solid ever created, for the process lifetime — every level load leaks the
previous level's entries. On its own that is a small leak.

The sharper edge is that this map is what decides whether `rewriteBlock` runs. `World.clear()` resets
`nextEntity` to `0`, so entity ids **are** reused; a reused id inheriting a stale remembered position
makes `positionChanged` wrongly return `false`, and the solid's edge rows never get written. Today
`PhysicsWorld.clear()` clears both together so the aliasing cannot happen, and `clearSolids()` clears
neither — but any per-solid delete path has to get this right deliberately.

#### LE3 🟡 Right-click "discard" does not discard

**Where:** [`EditorMenu.controls`](../../../core/src/main/java/bob/platformer/engine/menu/levelEditor/EditorMenu.java)

```java
if (Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)) {
    // discard the in-progress (possibly still empty) solid rather than
    // registering another empty placeholder solid
    currentSolid = null;
}
```

The comment describes discarding; the code drops a reference. `addVertexAtCursor` already registered
the solid with `Solids` on the *first* click, so right-clicking after one or two vertices leaves a
degenerate solid in the level permanently, with no way to remove it — there is no delete.

Those degenerates get saved. `LevelSaver` filters on `getEdges().isEmpty()`, which is true only for a
**zero**-vertex solid; a one-vertex `Polygon2` yields one zero-length edge (`(i+1) % 1 == 0`) and
serialises as a single point, and a two-vertex solid yields two opposite degenerate edges that the
sweep will happily collide with from one side.

#### LE4 🟠 Winding is invisible and unenforced

**Where:** [`PhysicsSystem.step`](../../../core/src/main/java/bob/platformer/engine/physics/PhysicsSystem.java)'s
`determinant <= 0` early-out, versus the editor, which says nothing about it

The sweep accepts a hit only from the correctly-wound side, and the engine's convention is clockwise.
The editor gives no feedback about winding whatsoever. **A polygon drawn counter-clockwise is silently
non-collidable from the outside** — and collidable from the inside — while looking identical in debug
draw to a correct one. Nothing warns, nothing corrects it, and the symptom ("the player falls through
this one platform") reads as a physics bug rather than as invalid authoring.

This is the largest usability defect in the editor as it stands, and it is the exact polygon analogue
of curve invariant [C4](#the-invariants) — so fixing it now builds the affordance curves will need.

**Suggested direction:** compute the signed area on commit and **auto-reverse** if counter-clockwise
(unambiguous for a simple closed loop, and friendlier than refusing), plus a live winding indicator
while drawing — direction arrowheads on each committed edge and a `CW ✓` / `CCW — will be reversed`
readout.

#### LE5 🟡 No preview of the in-progress edge

`Solids.draw` renders the committed vertices, so the polygon-so-far is visible, but there is no
rubber-band line from the last vertex to the cursor. Since the closing edge is implicit
(`(i+1) % size`), **the shape you get is not the shape you see** until you stop placing.

#### LE6 🟡 No delete, no undo, no vertex editing

The only edit operation is "append a vertex". A misplaced vertex is permanent for the session. This is
the feature request; see [The delete tool](#the-delete-tool).

#### LE7 ⚪ Saved levels are invisible to the level list

**Where:** [`FilesIOMenu`](../../../core/src/main/java/bob/platformer/engine/menu/levelEditor/FilesIOMenu.java)

Two compounding problems, one of which is [code-review-report.md](../../code-review-report.md) #19.
`LevelSaver` writes to `Gdx.files.local(...)`; `FilesIOMenu` builds its per-level buttons from
`Gdx.files.internal("levels")` — different roots. And it builds them **once, in the constructor**, so
even a matching root would not show a level saved this session without a restart.

#### LE8 ⚪ Menu actions have no error handling

[code-review-report.md](../../code-review-report.md) #17, still true, and it becomes load-bearing here:
delete wants to report "nothing near the cursor", and curve commit wants to report "this loop
self-intersects". Neither has anywhere to say so, and an exception thrown from a `MenuOption`'s
`clickAction` takes down the render loop. A status line on `AbstractMenu` plus a try/catch around
`runAction()` covers both.

#### LE9 ⚪ Menu width is hardcoded

`AbstractMenu.getDisplayWidth()` returns `4f` ([code-review-report.md](../../code-review-report.md) #14).
Adding tool modes and a status line makes rows longer; they will overflow the background box.

#### LE10 🟡 Saved levels capture transformed state

[code-review-report.md](../../code-review-report.md) #13, still true: `LevelSaver` serialises
`getShape()` (position-transformed) rather than the base shape plus position. Harmless for a static
solid, wrong for an `OscillatingSquare`, and **worse for curves** — a moving curve solid would have its
world-space control points frozen mid-orbit, which changes the shape's relationship to its own pivot.

### The delete tool

Per the requested design: pick the solid whose **mean vertex point** is nearest the cursor, show it,
remove it on click.

#### Picking

```
centroid(solid) = mean of solid.getShape().getVertices()
target          = argmin over solids of |centroid − cursor|
```

Note this is the **vertex mean**, not the area centroid — they differ for a polygon with unevenly
distributed vertices (a long edge subdivided into many short ones pulls the vertex mean towards it).
The vertex mean is cheaper, is what was specified, and is arguably more predictable for a hand-drawn
polygon since it tracks where the author actually clicked.

The pick recomputes every frame while the tool is active, so the highlight tracks the cursor
continuously rather than only resolving on click.

The pick is bounded at a **maximum pick distance** of `2f` world units, beyond which nothing is
targeted — see
[the Decisions entry](#a-maximum-pick-distance-for-the-delete-tool) for the rationale. Without a bound,
a click anywhere in the level would delete *something* — the nearest solid might be off-screen. The
mockup in `editor-mockup.html` still implements the unbounded pick this document originally specified
and is now behind the spec on this point; the highlight line remains useful regardless, since it makes
an in-range-but-off-screen-ish target unambiguous before the click lands.

#### Visual feedback

While the delete tool is active:

- the target solid's edges redraw in **red** instead of white;
- a **red line** runs from the cursor to the target's centroid;
- a small red cross marks the centroid itself.

All three update every frame. The line is the important one — it is what makes an off-screen or
visually ambiguous target legible before you commit.

#### Removal

The missing plumbing is a per-solid destroy. `Solids` has `clearSolids()` (all) and `createSolid()`
(one), but nothing in between:

```java
public static void destroySolid(Solid solid) {
    PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
    physicsWorld.forgetSolid(solid.getEntity());           // prune lastSyncedPosition - LE2
    physicsWorld.world().destroyEntity(solid.getEntity()); // drops SolidRef and EdgeBlockRef
    physicsWorld.markTopologyDirty();                      // next syncSolids does a full rebuild
}
```

**Do not compact `EdgeTable` in place.** `markTopologyDirty()` plus the existing `rebuildAllEdges` is
already the correct implementation: it clears the table and re-appends from the now-shorter solid list,
recomputing every solid's `EdgeBlockRef` as it goes. In-place compaction would mean shifting every
later block, patching every `EdgeBlockRef`, and patching every particle's `contactEdgeRow` — all of
[LE1](#le1--stale-contact-row-survives-an-edgetable-rebuild) and
[LE2](#le2--lastsyncedposition-is-never-pruned) at once, for no benefit at editor-time scale. The
rebuild path is already exercised by every vertex placement.

The player's contact resolves correctly for free once the entity is gone: `getContactSolid()` already
returns `null` when `world.get(ownerEntity, SolidRef.class)` misses. But the *row index* is the problem
— which is why **LE1 must be fixed before delete ships**, not after. Deleting a solid is the one
operation that reliably makes the table shorter.

```mermaid
sequenceDiagram
    participant U as User
    participant E as EditorMenu
    participant S as Solids
    participant W as PhysicsWorld
    U->>E: move cursor, delete tool active
    E->>S: getSolids&#40;&#41;
    E->>E: nearest centroid; draw red highlight + line
    U->>E: left click
    E->>S: destroySolid&#40;target&#41;
    S->>W: forgetSolid, destroyEntity, markTopologyDirty
    Note over W: next syncSolids does a full rebuild:<br/>EdgeBlockRefs recomputed,<br/>contact re-resolved per LE1 fix
```

### The pen tool

Modelled on Photoshop's path tool, as requested: **click to place an anchor, drag to shape the curve.**

#### Interaction

| Input | Result |
|---|---|
| Press on empty space | Place anchor `Aₙ` at the press point |
| Drag while held | Set `Aₙ`'s outgoing handle to `cursor − Aₙ`; the incoming handle mirrors to `Aₙ − (cursor − Aₙ)` |
| Release without dragging (below threshold) | **Corner point** — zero-length handles |
| Press+drag on the **first** anchor | Close the loop, setting the first anchor's incoming handle |
| Modifier + drag a handle | Break the mirror — independent handles, i.e. a `G⁰` corner |
| `Backspace` | Remove the last anchor |
| Right-click / `Esc` | Discard the whole in-progress loop |

The corner-point case is worth calling out: a cubic with `P₁ = P₀` and `P₂ = P₃` **is exactly the
straight segment `P₀ → P₃`**. So click-without-drag reproduces the current polygon tool precisely, and
the pen tool subsumes it — one tool, and a level can mix straight and curved sections within a single
shape without any special-casing. Whether to keep the polygon tool as a separate mode then becomes
purely a UX question, not a capability one.

Nothing is registered with `Solids` until the loop closes, which fixes
[LE3](#le3--right-click-discard-does-not-discard) by construction: right-click genuinely discards,
because there was never anything to discard.

#### Visual language

Colours are consistent across both tools so the meaning is learnable:

| Colour | Meaning |
|---|---|
| **White** | Live, in-progress geometry — the handle being dragged, its mirror, the handle lines, the rubber-band curve from the last anchor to the cursor |
| **Grey** | Committed anchors and handles of the loop being built |
| **Green** | Closing affordance — shown on the first anchor when the cursor is near enough to close the loop |
| **Amber** | Validation warning on a specific segment — cusp, self-intersection, curvature below `r_min` |
| **Red** | Delete-tool target: highlighted edges, centroid cross, cursor-to-centroid line |

White for the live drag was requested specifically, and it is the right choice: it reads as
"provisional" against both the grey committed geometry and the white-on-grey world rendering, and it is
the only element that moves with the cursor.

The rubber-band curve ([LE5](#le5--no-preview-of-the-in-progress-edge)) is the highest-value single
addition. With cubics it matters more than it does for polygons, because the segment shape depends on
*two* handles that were set at different times — you cannot predict it from the anchor positions alone.

#### Live validation

The per-segment checks are cheap enough to run on every mouse-move while dragging, so an offending
segment can be tinted amber as it is created rather than rejected at commit time. The expensive
pairwise inter-segment test runs once on close. See [Where validation runs](#where-validation-runs).

Winding is displayed continuously (arrowheads plus a `CW`/`CCW` readout) and auto-corrected on close,
per [LE4](#le4--winding-is-invisible-and-unenforced).

---

## Part 2 — Curve physics

### Authoring model

A `CurveSolid` is a sibling of [`Solid`](../../../core/src/main/java/bob/platformer/engine/objects/solids/Solid.java):
an authoring object registered in `Solids`, bound to an ECS entity, holding a `position`/`velocity`
and a base shape, with the same `shapeDirty` invalidation protocol. The base shape is a **closed
piecewise cubic Bézier loop**: a cyclic sequence of segments, segment *i* defined by control points
`P₀ P₁ P₂ P₃`, with `P₃(i) == P₀(i+1)` and the last segment closing back onto the first.

```mermaid
classDiagram
    class Solid {
        -Polygon2 baseShape
        +getShape&#40;&#41; Polygon2
    }
    class CurveSolid {
        -List~CubicSegment~ baseLoop
        -boolean validityChecked
        -boolean valid
        +addSegment&#40;CubicSegment&#41;
        +getLoop&#40;&#41; List~CubicSegment~
        +validate&#40;&#41; ValidityReport
    }
    class CubicSegment {
        +Vector2 p0
        +Vector2 p1
        +Vector2 p2
        +Vector2 p3
        +at&#40;t&#41; Vector2
        +derivativeAt&#40;t&#41; Vector2
        +curvatureAt&#40;t&#41; float
    }
    class CurveTable {
        +addSegment&#40;...&#41; int
        +ownerEntity&#40;row&#41; int
        +nextRow&#40;row&#41; int
    }
    Solid <|.. CurveSolid : sibling, not subclass
    CurveSolid --> CubicSegment : baseLoop
    CurveTable ..> CubicSegment : baked from
```

`CurveSolid` should be a **sibling** of `Solid`, not a subclass. `Solid` is defined by having a
`Polygon2` and by being flattened into `EdgeTable`; a curve is baked into a different table and swept
by different math. Making it a subclass would mean every `EdgeTable` consumer has to ask "but is it
really a polygon?".

### Data model

`CurveTable` mirrors [`EdgeTable`](../../../core/src/main/java/bob/platformer/engine/physics/EdgeTable.java)
exactly — a `FloatTable` of fixed-stride rows, world-space coordinates already transformed by the
owning solid's position, with parallel `int` side-arrays:

| Column | 0–7 | 8 |
|---|---|---|
| Meaning | `P0x P0y P1x P1y P2x P2y P3x P3y` | `FRICTION` |

(Stride 7 if the [bake](#the-bake-seam-authoring-degree--table-degree) targets quadratics: six control
floats plus friction.)

Parallel arrays: `ownerEntity` (as `EdgeTable` has), plus **`nextRow`** — the row of the next segment
around the loop. `nextRow` is what makes the slide work; see below. `PhysicsWorld.syncSolids` gains the
same two-path treatment (full rebuild on topology change, in-place block rewrite on move) with a
`CurveBlockRef` component alongside `EdgeBlockRef`.

`ParticleTable` gains two things: a `contactCurveRow` int parallel array (mirroring `contactEdgeRow`,
`-1` when not on a curve) and a `COL_CONTACT_T` float column — the curve parameter at which the
particle is currently resting. Contact against a curve is *(row, t)*, not just a row. Per
[LE1](#le1--stale-contact-row-survives-an-edgetable-rebuild) this should be
*(ownerEntity, segmentIndex, t)* rather than a raw row index.

### Collision: trajectory versus curve

Write the segment in monomial form, `B(t) = a·t³ + b·t² + c·t + d`, with

```
a = -P₀ + 3P₁ - 3P₂ + P₃
b =  3P₀ - 6P₁ + 3P₂
c = -3P₀ + 3P₁
d =  P₀
```

The trajectory is the segment `S → E`, `D = E - S`. Its implicit line form is `N·(X - S) = 0` where
`N = perp(D) = (-Dy, Dx)`. Substituting `B(t)` gives a **scalar cubic in t**:

```
(N·a)t³ + (N·b)t² + (N·c)t + N·(d - S) = 0
```

This is the single most important property of the whole proposal: line-versus-cubic-Bézier is a cubic
root-find with a **closed form** (Cardano). No subdivision, no Newton iteration, no unbounded loop —
a fixed instruction count per primitive, which is what keeps the door open for the GPU (see
[GPU offload](#effect-on-gpu-offload-prospects)). With quadratic segments it degrades further, to a
plain quadratic.

For each real root `t* ∈ [0,1]`:

1. `X = B(t*)`; the trajectory fraction is `u = ((X - S)·D) / |D|²`. Accept if `u ∈ [-tol, 1+tol]`,
   using the existing `EdgeMath.DEFAULT_INTERSECTION_FORWARDS_TOLERANCE`.
2. Tangent `T = B'(t*) = 3a·t*² + 2b·t* + c`; outward normal `n̂ = normalize(rot90(T))`, matching
   `Line2.getNormal()`'s `rotate90(1)` under the clockwise-winding convention.
3. **Orientation filter:** accept only if `D·n̂ < 0`.

Step 3 is the generalisation of the existing `determinant > 0` test, and it is exactly equivalent for
a straight edge: with `n = rot90(v) = (-vy, vx)`, `D·n = -(Dx·vy - Dy·vx) = -determinant`, so
`determinant > 0 ⟺ D·n̂ < 0`. The difference that matters is **where** it runs. Today the determinant
is a *per-edge* early-out hoisted out of the intersection, because a straight edge has one normal.
A cubic's normal varies along the curve and one trajectory can cross one segment up to **three** times
with different orientations at each crossing (twice for a quadratic), so the filter must move *inside*
the root loop and run per root. Hoisting it would be silently wrong.

Nearest-hit-wins is unchanged in spirit: keep the smallest `u` across all curve rows *and* all edge
rows, so the two primitive types resolve into one shared "best hit" — a level can mix them freely.

#### Prerequisite: fix the trajectory fraction

`PhysicsSystem.step` currently computes `fraction = candidatePoint.dot(displacement) / displacement.len2()`,
omitting the trajectory origin — the true fraction is `((X - S)·D)/|D|²`. Because the omitted term
`(S·D)/|D|²` is the same constant for every candidate within one particle-step, the *ordering* is
preserved and today's nearest-hit-wins is correct. But the value is not a real time-of-impact, and
this design needs a real one: for sub-stepping, for comparing hits across successive resolve
iterations within a frame, and for mixing curve hits with edge hits on a common scale. This should be
corrected before any of the below is built.

### Resolve: the part that actually produces the slide

Today's resolve is: snap to the hit point, `parallelize` the frame's displacement onto the edge
direction, scale by `(1 - friction)`, then advance `x += vx·delta`. On a straight edge this keeps the
particle on the surface. **On a curve it does not** — it advances along the straight tangent line, so
the particle flies off a convex arc and sinks into a concave one, every frame. Re-running the sweep
would catch the concave case as another collision, but the result is chattering, not sliding.

The fix is to resolve **in the curve's own parameter space** while in contact. Given contact at
`(row, t)` and tangential speed `s = v·T̂`:

```
Δt = s · Δτ / |B'(t)|        (arc length ds = |B'(t)| dt)
t' = t + Δt                  (roll into nextRow / prevRow when t' leaves [0,1])
position ← B(t')
velocity ← T̂(t') · (|v| · (1 - friction))
```

This is a first-order arc-length reparameterisation. It keeps the particle exactly on the surface,
and — this is the whole point — it rotates the velocity to follow the tangent as `t` advances, which
*is* the momentum-redirection mechanic, falling straight out of the representation rather than needing
to be bolted on.

With quadratic segments the arc length `s(t)` is closed-form, so this first-order step can be upgraded
to an exact one for the price of a small root-find on a monotone function — which removes the
accumulated drift the approximation carries. Another entry on the quadratic side of the ledger.

`nextRow` is what makes roll-over work across segment joins, and it is why the loop must be closed and
`G⁰` continuous: if consecutive segments' endpoints do not coincide, rolling from one to the next
teleports the particle. `G¹` (collinear tangent handles across the joint) is *desirable* but not
required — a tangent discontinuity is just a corner, which the engine already handles for polygons.

#### Leaving the surface

On a convex arc the particle should detach when the surface can no longer supply the centripetal
acceleration. The surface can only push outward, so contact requires `N ≥ 0`, giving

```
detach when   v² / r  >  -(g · n̂)        where r = 1/κ(t) is the radius of curvature
```

With `GRAVITY = -12` and a particle at the top of a hill (`n̂ ≈ (0,1)`), that is `v² / r > 12`. Fast
over a tight crest launches; slow over a broad one stays glued. This condition is the difference
between a curve that feels like a skate ramp and one that feels like a rail, and it is worth getting
right early — it is cheap, since `κ(t) = |B'×B''| / |B'|³` is a few flops from values already in hand
(and reduces to `const / |B'(t)|³` for a quadratic).

```mermaid
flowchart TD
    A[integrate gravity + air resistance] --> B{in contact?}
    B -->|no| C[sweep trajectory vs EdgeTable + CurveTable]
    C --> D{hit?}
    D -->|no| E[free flight: advance by velocity]
    D -->|yes| F[snap to hit, set contact row + t]
    B -->|yes| G[advance t in parameter space by arc length]
    G --> H{detach condition<br/>v squared over r exceeds g dot n?}
    H -->|yes| E
    H -->|no| I{t left segment range?}
    I -->|yes| J[roll into nextRow, carry remainder]
    I -->|no| K[write position from B of t, velocity along tangent]
    J --> K
    F --> K
```

### Restrictions on the region the curve induces

This is the question of whether the interior needs to be constrained to stay open and path-connected.
Short answer: **those two properties are free, and are not the constraint you need to state.** What you
need is *simplicity*, from which they follow — and then, separately, a **metric** strengthening of it,
because the engine works in `float` over discrete timesteps and topology alone does not survive either.

#### Topology comes free from one constraint

If the loop is closed and **simple** (no self-intersections), the Jordan curve theorem gives that
`ℝ² \ C` has exactly two components. `C` is compact, hence closed, so `ℝ² \ C` is open, so its
components are open; and components of an open subset of `ℝ²` are path-connected. Jordan–Schoenflies
further gives that the bounded component is homeomorphic to an open disc. So openness,
path-connectedness, and simple-connectedness are all *consequences* of simplicity, not independent
requirements. There is nothing extra to enforce.

Note also that the engine never performs a point-in-region test — it only ever asks "did this
trajectory cross the boundary, and which way does the boundary face there". So the interior matters
only insofar as it is what makes a **consistent outward normal field on the boundary** well-defined.
That reframing is what identifies the actual failure mode:

**On a self-intersecting loop the outward normal field is inconsistent, and the orientation filter
inverts.** On a figure-eight, the two lobes carry opposite induced winding. One lobe's "outward"
normal points into the other lobe. The `D·n̂ < 0` filter therefore rejects real entries into one lobe
(the particle falls straight through) and accepts exits from the other (the particle is trapped
inside, snapped back in every frame). Neither is recoverable at runtime, and neither produces a NaN or
an exception — it just silently behaves wrongly, in a way that will read as "the physics is buggy"
rather than "this level's geometry is invalid".

Note that simple-*connectedness* of the interior is **not** required. A solid with a hole works fine —
an annulus is two disjoint simple loops with the outer wound clockwise and the inner counter-clockwise,
and the normal field stays consistent. The constraint is about orientation and disjointness, not about
the interior being disc-like.

#### Topology is necessary but not sufficient

A simple curve can still be pathological for a discrete-time engine:

- A **near-pinch** — the curve approaching itself to within ε without touching — leaves the interior
  topologically connected through a channel narrower than one frame's displacement. The particle
  tunnels across it, or gets snapped alternately onto the two facing walls.
- A **high-curvature** region rotates the velocity by a large angle within a single step, and the
  first-order arc-length advance above accumulates error proportional to `κ·s·Δτ`.

So the constraints that matter operationally are quantitative:

#### The invariants

| # | Invariant | Why |
|---|---|---|
| C1 | Closed, `G⁰` at every joint | Roll-over across `nextRow` must not teleport |
| C2 | **Simple** — no self-intersection, between segments *or within* one segment | Jordan hypothesis; makes the outward normal field well-defined |
| C3 | **Regular** — `B'(t) ≠ 0` on `[0,1]` | A cusp has no defined tangent; `normalize(0)` is NaN |
| C4 | Consistent winding (clockwise, per the engine's convention) | The orientation filter's sign |
| C5 | **Reach `≥ δ`** — no two boundary points closer than `δ` except along the curve | Metric form of C2; `δ` must exceed max per-frame displacement |
| C6 | **Curvature radius `≥ r_min`** | Metric form of C3; bounds per-step tangent rotation |

C1–C4 are correctness. C5–C6 are stability, and are the ones that will actually bite in practice.

A note on C3: a *single* cubic segment can both self-intersect and cusp on its own, independent of its
neighbours. Both fall out of the standard cubic classification by the discriminant of the canonical
form (the loop/cusp/serpentine trichotomy), which is a closed-form test on the control points — cheap
enough to run on every segment on every edit. As noted in [Decisions](#decisions), **both of those
concerns vanish for quadratic segments**, which is a substantial argument for baking to quadratics even
though authoring stays cubic — the validator then only has to handle inter-segment intersection plus a
degenerate-collinear check.

C3 also carries a nasty runtime hazard worth calling out on its own. If a NaN reaches the sweep, the
comparison `fraction < bestFraction` is **false** for NaN, so a NaN candidate is silently discarded —
and if the NaN reaches the particle's position or velocity instead, every subsequent comparison also
fails and the particle stops colliding with anything, permanently, with no error. Curves make NaN much
easier to produce than straight edges do (degenerate root solves, zero tangents, division by `|B'|`).
Explicit `Float.isFinite` guards on the resolve outputs are worth adding regardless of whether the
validator is perfect.

#### Where validation runs

Validation is **edit-time and load-time, never per-frame**. The [pen tool](#the-pen-tool) runs the
cheap per-segment checks live while dragging and the full pairwise check on close, flagging the
offending segment in amber; `LevelLoader` runs it on load and rejects the level with a diagnostic
rather than admitting geometry that will misbehave silently. The result is cached as a flag on the
`CurveSolid`, invalidated by the existing `shapeDirty` protocol. The hot loop assumes validity and
checks nothing.

This placement is not incidental — pairwise curve/curve intersection testing is `O(n²)`, irregular, and
recursive (Bézier clipping / hull subdivision). It is the single most GPU-hostile piece of this whole
proposal, and keeping it out of the per-frame path is what makes the next section come out favourably.

### Effect on GPU offload prospects

The honest headline: **roughly neutral, plausibly positive for the hot loop.** Nothing in this
proposal closes a door that is currently open, and one of the changes meaningfully helps. The one
genuine new risk is numerical, not structural.

#### What is unchanged

The data model is the thing that determines whether offload is feasible, and it does not change shape.
`CurveTable` is a `FloatTable` of fixed-stride rows exactly like `EdgeTable`, allocated through the
same [`FloatBufferAllocator`](../../../core/src/main/java/bob/platformer/engine/physics/store/FloatBufferAllocator.java)
seam — `DIRECT_NATIVE` uploads it identically. Still SoA-ish flat float rows, still no pointer chasing,
still no `Solid`/`Polygon2`/`Sprite` on the hot path, still embarrassingly parallel over
`particles × primitives`. A curve kernel is a second kernel over a second buffer, not a restructuring.

#### What helps

- **Closed-form root solve.** Line-vs-cubic is a fixed-instruction-count scalar cubic solve. Had the
  design required iterative subdivision or Newton refinement — as a general curve-curve intersection
  would — it would be a genuinely bad GPU fit (unbounded, data-dependent loop trip counts). Cubic
  Béziers specifically avoid this. Quintics would not — which is the whole substance of the
  [circle-model question](#circle-versus-curve-the-degree-question).
- **Fewer primitives.** One cubic replaces roughly 8–32 tessellated segments for comparable visual
  smoothness. The sweep is bandwidth-bound long before it is ALU-bound, so trading a wider row
  (9 floats vs 5) for an order of magnitude fewer rows is a clear win on the dominant cost. Baking to
  2–4 quadratics per cubic keeps most of that win (7-float rows, 2–4× the count, still far below
  tessellation).
- **A natural broad phase.** The convex-hull property gives a free conservative bound: the curve lies
  within the convex hull of its control points, so the control-point AABB is a valid reject box, cheap
  and uniform to evaluate. The engine currently has *no* broad phase at all (every particle tests every
  edge). This would be a strict improvement, and it applies to edges too.

#### What costs

- **Branch divergence in the root solver.** Cardano branches on the discriminant sign (one real root
  vs three) and on the degenerate leading-coefficient cases (cubic → quadratic → linear). Lanes in a
  warp taking different branches serialise. This is the real and unavoidable cost. It is mitigable by
  computing both the trigonometric and hyperbolic forms unconditionally and selecting, trading ALU for
  uniformity — the standard trade, and the right one here since we are bandwidth-bound. **Baking to
  quadratics removes this cost entirely**, since a quadratic solve has no discriminant-dependent branch
  beyond a sign test.
- **Variable hits per primitive.** An edge yields 0 or 1 hit; a cubic yields 0–3 (a quadratic, 0–2).
  The reduction stops being "min over one scalar per primitive" and becomes "min over up to three".
  Slightly wider per-lane state, not a structural problem.
- **Register pressure.** 8 control floats plus 8 monomial coefficients versus 4 endpoint floats. Lower
  occupancy. Modest and measurable.
- **fp32 conditioning near double roots — the one to actually worry about.** Cubic root-finding is
  ill-conditioned when two roots nearly coincide, which happens exactly when the trajectory is nearly
  **tangent** to the curve. That is not a rare edge case here: it is the *dominant* case, because
  sliding along a surface means the trajectory is nearly tangent every single frame. GPUs are fp32 by
  default and lack the incidental higher-precision intermediates a CPU path might get, so this is worse
  on GPU than on CPU.

  The mitigation is already in the design for unrelated reasons: **parameter-space contact advection
  means a grounded particle does not re-solve the cubic at all.** It advances `t` directly. The root
  solver only runs for particles in free flight, arriving at the surface transversally — the
  well-conditioned case. The ill-conditioned regime is structurally avoided rather than numerically
  fought. This is a good argument for building the contact-advection resolve properly rather than
  approximating it with repeated sweeps.

- **Less uniform work per particle.** Grounded lanes (advect `t`) and airborne lanes (full sweep) do
  different work. With `P = 1` particle today this is irrelevant, and it stays a per-particle branch
  over a tiny domain — the natural split is to keep contact advection on the CPU and offload only the
  broad sweep, which is where all the `P × E` work is anyway.

#### The caveat worth stating plainly

With one particle and a handful of solids, the collision sweep is nowhere near being the frame's
bottleneck, and GPU offload is not a real constraint on this design today — the `DIRECT_NATIVE`
allocator is a deliberately-preserved option, not a plan. This section is about whether curves would
*foreclose* that option later. They would not. The thing that would foreclose it is putting geometry
validation in the per-frame path, which is precisely why it belongs in the editor.

---

## Part 3 — Moving curve solids (approval open)

> **Not approved.** Written out here for evaluation, per request. Nothing below is committed to, and
> the rest of the proposal does not depend on it — a static-only `CurveSolid` is a complete feature.

### What exists today, and why it is a hack

[`Solid.logic()`](../../../core/src/main/java/bob/platformer/engine/objects/solids/Solid.java):

```java
public void logic() {
    position.add(velocity);
    if (Player.hasInstance() && Player.getInstance().getContactSolid() == this) {
        Player.getInstance().translate(velocity.x, velocity.y);
    }
}
```

Three problems, all of which get worse with curves:

1. **Not delta-scaled.** `position.add(velocity)` advances per *tick*, not per second — the same defect
   as [code-review-report.md](../../code-review-report.md) #10. For a platform you stand on, frame-rate
   dependence is a mild annoyance. For a surface whose whole purpose is to *accumulate momentum into
   the player*, it means the height of your launch depends on your monitor's refresh rate.
2. **Translation only.** There is no rotation, and no notion of the surface having a velocity that
   varies from point to point along it.
3. **It reaches into a singleton.** Every solid asks the global `Player` whether it happens to be
   standing on it. It does not generalise past one particle.

### Translation is free for curves

This is the genuinely nice part. A curve contact is `(row, t)` — and `t` is a parameter in the curve's
*own* frame, not a world position. So translating a `CurveSolid` requires nothing at all: re-evaluate
`B(t)` against the moved control points and the particle is exactly where it should be, still exactly
on the surface. No translate-the-player hack, no accumulated drift, and it is correct for any number of
particles for free.

That is strictly better than the polygon case, where contact is a world-space point on a world-space
edge and carrying the particle means explicitly adding the platform's displacement.

### Rotation is where the real design question is

Rotation is the interesting case — a spinning wheel, a rotating halfpipe — and it is where the mechanic
gets genuinely fun, because a rotating surface can *do work on* the particle.

The surface has a velocity that varies along it:

```
v_surface(t) = v_translation + ω × (B(t) − pivot)
```

The clean formulation is to **do all contact work in the surface's frame**:

```
v_rel = v_particle − v_surface(t)            relative velocity at the contact point
        ... advect t, apply friction, test detachment, all on v_rel ...
v_particle ← v_rel' + v_surface(t')          back to the world frame
```

This makes static, translating, and rotating curves one code path, with the static case falling out as
`v_surface = 0`. It also gives the right behaviour on detachment for free: leaving a spinning surface
carries the surface velocity with you, which is the flinging-off-a-wheel behaviour you would want. And
the same formulation would fix the polygon hack, since an edge's contact point has a surface velocity
too.

### What rotation costs

- **`CurveTable` rows must be rewritten every frame.** Rows hold world-space control points (as
  `EdgeTable` does), so a rotating solid rewrites all 8 (or 6) floats per row per frame. That is
  exactly what `rewriteBlock` already does for a moving polygon, so the machinery exists — but the
  `positionChanged` check has to become a `transformChanged` check that includes rotation.
- **[C5](#the-invariants) has to be restated in relative terms.** The reach `δ` must exceed the maximum
  per-frame *relative* displacement — particle displacement **plus** surface displacement at the
  contact point. A fast-spinning tight loop can sweep past a particle within one frame even if the
  particle is barely moving. Practical mitigations: bound `|ω| · r_max`, or sub-step moving solids.
- **Friction becomes load-bearing.** On a static surface, friction is a small speed loss. On a rotating
  one it is the mechanism by which the surface transfers momentum, so its value stops being cosmetic
  and starts determining whether the wheel grips or slips. That is a gameplay-tuning surface, not a
  bug, but it is new.

### What rotation does *not* cost: validation

Rigid motion — translation plus rotation — is an isometry, so it preserves **every** invariant in
[the table](#the-invariants) exactly. Distances, reach, curvature, winding, and simplicity are all
invariant under a rigid transform. So a `CurveSolid` validated once at edit time stays valid forever
under rigid motion, and the validator never has to run at runtime.

**This is a strong argument for restricting moving curve solids to rigid motion only.** Scaling would
change reach and curvature radius linearly, so C5 and C6 would need rechecking against the current
scale; shape animation (moving control points over time) would invalidate everything and put the
`O(n²)` validator on the per-frame path — precisely the thing that
[forecloses GPU offload](#where-validation-runs). Rigid-only is a cheap constraint to state and it
protects the whole validation story.

### Suggested shape if this is approved

Fix the delta-scaling and the frame-relative velocity formulation for **polygons first**. It is a
standalone bug fix that stands on its own merits, it removes the `Player` singleton reach-in, and it
means the curve version is applying an already-working pattern rather than inventing one.

---

## Interaction with the rest of the engine

- **Level format.** `solids.csv` is one line per polygon of `"x y,"` vertices, with no type tag. Rather
  than extend it, add a sibling `curves.csv` in the same level directory — one line per closed loop,
  one `"x y"` token per control point in groups of three after the initial anchor. The existing loader
  is left completely untouched, and levels with no curves are byte-identical. Note that the I/O path
  still has [LE7](#le7--saved-levels-are-invisible-to-the-level-list) and
  [LE10](#le10--saved-levels-capture-transformed-state) open — worth fixing before adding a second file
  to the same flow.
- **Editor.** Covered in [Part 1](#part-1--level-editor-groundwork). This is the largest chunk of
  non-physics work in the proposal, which is why it is staged first — a curve nobody can draw is worth
  nothing.
- **`Player.jump()`** reads `getContactEdge().getNormal()`. It would need a contact abstraction that
  yields a normal from either an edge row or a `(curve row, t)` pair. This is the natural point to
  introduce a small `Contact` type rather than continuing to branch on `-1` sentinels in two parallel
  int arrays — and it is the same refactor
  [LE1](#le1--stale-contact-row-survives-an-edgetable-rebuild) wants.
- **The sharp-corner TODO** in `PhysicsSystem.step` (particles catching on triangle corners) is not
  fixed by curves, and joints between segments are still corners. Curves reduce how often it is hit;
  they do not remove it.
- **Debug draw.** `Solids.draw` walks `EdgeTable` rows and draws each via `ShapeRenderer.line`, so
  polygons render straight off the physics representation. Curves cannot: they are not in that table
  (and must not be — see the note under [Staging](#staging)), so they need a flattening pass of their
  own for *rendering* regardless. That pass is [stage 2](#staging)'s, and it is needed whether or not
  any physics exists.

---

## Remaining open questions

- **Does `CurveTable` store cubics or baked quadratics?** Deferred by design — see
  [the bake seam](#the-bake-seam-authoring-degree--table-degree). The recommendation is quadratics, and
  the decision can be made at stage 3 without touching the authoring model, the level format, or the
  editor. The deciding evidence should be a measurement of how many quadratics a typical authored curve
  actually needs at the tolerance the game requires.
- **Is the circle particle model in scope at all?** The `RADIUS` column is reserved but unread. The
  [degree analysis](#circle-versus-curve-the-degree-question) says quadratics keep it closed-form and
  cubics do not, so this question and the one above are really the same question — answering "yes,
  eventually" to the circle model answers "quadratics" to the bake.
- **Are moving curve solids in?** [Part 3](#part-3--moving-curve-solids-approval-open), approval open.
