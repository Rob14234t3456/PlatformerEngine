# core - engine and game logic

Invariants past sessions have actually broken. Test conventions live in
[src/test/java/CLAUDE.md](src/test/java/CLAUDE.md).

## Collision

Rationale: [docs/physics-and-collision.md](../docs/physics-and-collision.md).

- **Solids wind clockwise.** The sweep accepts a hit only from the clockwise side, so a
  counter-clockwise solid is still drawn but cannot be collided with. `EditorMenu` surfaces the
  winding of the solid under construction for this reason.
- **Resolve the nearest hit, not the first iterated.** Collect every candidate, then pick the
  closest. First-hit-wins breaks only where edge order and distance order disagree.
- **Treat all edges uniformly.** No special-casing floors, walls or ceilings.
- **Keep `EdgeMath` and `util.geometry.Line2` in exact lockstep** - same formulas, same
  `DEFAULT_INTERSECTION_FORWARDS_TOLERANCE` (`.05f`), same hit/miss verdict, same intersection point.
  Change one, change the other, and run `EdgeMathTest`, which exists solely to pin this.
- **`Solid.velocity` is a per-frame displacement, not a velocity.** Never scale it by delta.

## NaN

A NaN reaching the sweep is *silently* discarded (`fraction < bestFraction` is false for NaN) and
then poisons particle state, so the symptom appears far from the cause. Guard every `util/geometry`
return with `Float.isFinite`; return a zero vector at a cusp, never `(NaN, NaN)`; expect `acos`
arguments a few ulps outside `[-1, 1]`. Geometry needing precision computes in `double` and narrows
to `float` at the boundary.

## Hot path

`PhysicsSystem.step` and everything below it must not allocate per edge and must not validate per
frame - `EdgeHit` and `Vector2` instances are reused deliberately, and validation belongs at
construction or load time. This is the one place the no-speculative-optimisation rule does not apply;
see [Where validation runs](../docs/ideas/curve-solids/proposal.md#where-validation-runs).

## Menus

`AbstractMenu` splits rendering into `drawShapes(viewport, shapeRenderer, font)` and
`drawText(batch, viewport, font)`. The split is mandatory: `ShapeRenderer` and `Batch` cannot
interleave and each needs its own projection matrix set from the viewport. Crossing them corrupts
rendering silently rather than throwing.

Tunable constants belong in the `PhysicsConstants` enum, not as literals at the use site.

## Hygiene

Main sources have zero `TODO`/`FIXME`, zero `System.out` and zero `printStackTrace`. Keep it that
way. Lombok is used sparingly - `@Getter`, `@AllArgsConstructor` - not as a default.
