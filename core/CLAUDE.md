# core - engine and game logic

Everything below is load-bearing. These are the invariants that past sessions actually broke.

## Collision invariants

- **Solids are wound clockwise.** The sweep only accepts a hit from the clockwise side, so a
  counter-clockwise solid cannot be collided with from outside - it is invisible to the player while
  still being drawn. `EditorMenu` surfaces the winding of the solid under construction for this
  reason. See `NearestHitSearch`, `Solid`, and [docs/physics-and-collision.md](../docs/physics-and-collision.md).
- **Resolution uses the nearest hit, not the first one iterated.** Any change to the search must
  preserve "collect all candidates, then pick the closest". First-hit-wins is a bug that only shows
  up on geometry where edge order and distance order disagree.
- **All edges are treated uniformly.** No special-casing floors, walls, or ceilings.
- **`EdgeMath` and `util.geometry.Line2` must stay in exact lockstep** - same formulas, same
  `DEFAULT_INTERSECTION_FORWARDS_TOLERANCE` (`.05f`), same hit/miss verdict, same intersection point.
  `EdgeMathTest` exists solely to pin this and is the safety net for the data-model refactor. If you
  change one, change the other and check that test.
- **`Solid.velocity` is a per-frame displacement, not a velocity.** It is not scaled by delta.

## NaN discipline

A NaN reaching the sweep is *silently* discarded - `fraction < bestFraction` is false for NaN - and
then poisons particle state, so the symptom appears far from the cause. `CubicSegment` and
`CubicSolver` guard every return with `Float.isFinite` and document that no method returns NaN for
finite control points. A cusp returns a zero vector, never `(NaN, NaN)`. Preserve this when touching
`util/geometry`, and note that `acos` arguments can land a few ulps outside `[-1, 1]`.

Geometry that needs precision computes in `double` and narrows back to `float` at the boundary.

## Hot path

`PhysicsSystem.step` and everything it calls must not allocate per edge, and must not run validation
per frame. `EdgeHit` and `Vector2` instances are reused deliberately. Validation belongs at
construction or load time. This is the one place where the "no premature optimisation" rule does not
apply - see [Where validation runs](../docs/ideas/curve-solids/proposal.md#where-validation-runs).

## Menus

`AbstractMenu` splits rendering into `drawShapes(viewport, shapeRenderer, font)` and
`drawText(batch, viewport, font)` and this split is mandatory: `ShapeRenderer` and `Batch` cannot be
interleaved, and each needs its own projection matrix set from the viewport. Drawing text from
`drawShapes` (or shapes from `drawText`) produces silent visual corruption, not an exception.

Tunable constants belong in the `PhysicsConstants` enum, not as literals at the use site.

## Tests

Live in `core/src/test/java`, in the package matching the code under test.

**Anything touching global registries extends `testsupport.AcceptanceTest`**, which resets `Solids`,
`PhysicsWorld`, `Menus` and `Player`, mocks `Gdx.input`, and re-roots `Gdx.files.local()` at a JUnit
`@TempDir`. The singleton surface is wide - `getInstance()` appears in `Main`, `DebuggerMenu`,
`EditorMenu`, `FilesIOMenu`, `Particle`, `Player`, `Solids` and `PhysicsWorld` - so leaked state
between tests shows up as order-dependent failures. **When you add a new static or singleton, reset
it in `resetSharedState()` in the same change.**

`test.workingDir` is redirected to `build/testRun` in `core/build.gradle`. This is deliberate: it
keeps level-saving tests from writing into the developer's `assets/`. Do not remove it.

House style, matching the existing test files:

- Package-private test classes and methods; no `public`.
- Static imports: AssertJ `assertThat`, `within`, `assertThatCode`, `assertThatThrownBy`; Mockito
  `mock`, `when`, `verify`, `never`.
- Sentence-style method names - `theConstructorIntegratesTheWholeFrameUpFront`. An older
  `method_doesThing_notOtherThing` style survives in places; prefer the sentence style for new tests.
- Float comparisons use `within(...)` against a `private static final float DELTA` or `TOLERANCE`.
- Small private factory helpers for fixtures.
- No `@DisplayName`, no `@Nested` - the codebase does not use them.
- Test doubles live in `testsupport` (`FakeAnimationSource`, `RecordingFont`, `MenuRendering`).

Headless libGDX is available via `HeadlessApplication` for anything needing a real `Gdx` lifecycle.

## Hygiene

Main sources currently have zero `TODO`/`FIXME`, zero `System.out` and zero `printStackTrace`. Keep
it that way. Lombok is used sparingly - `@Getter`, `@AllArgsConstructor` - not as a default.
