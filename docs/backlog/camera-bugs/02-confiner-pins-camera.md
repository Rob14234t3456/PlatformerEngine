# B-02 — The hard-coded confiner pins the camera near the level start

**Blocks:** [B-03](03-free-look-dead.md) · **Depends on:** nothing

## Context

Reported as *"the camera doesn't move at all near the starting area"*, and very likely the larger half
of *"free look does not work at all"* too.

`PlayerCamera.populateConfiner()` does this:

```java
confiner.set(0f, 0f, CONFINER_WIDTH, CONFINER_HEIGHT);
```

with `CONFINER_WIDTH = 40f` and `CONFINER_HEIGHT = 24f`. The rectangle has no relationship to the
level that is actually loaded. [part-5/03](../camera/part-5/03-confiner.md) landed the clamping
machinery, but the bounds themselves were left as a placeholder, and the original proposal's
requirement — *"confiner rectangle size should be global config with sensible defaults"* — is not
implemented.

Work the arithmetic through and the symptom falls straight out. `Main` builds `ExtendViewport(12, 8)`;
at 16:9 that extends to a world of **14.222 × 8**. At zoom 1 the half-extents are 7.111 × 4, so
`clampToBounds` permits the camera centre only within:

- x ∈ [7.111, 32.889]
- y ∈ [4, 20]

`Main.create()` places the player at **(1, 5)**. The camera's focus is therefore around x = 1, roughly
six units left of the smallest x the clamp will allow. `MathUtils.clamp` pins it at 7.111 and *nothing*
can move it — not follow, not look-ahead, and not free-look, whose `MAX_OFFSET` of 4 cannot bridge a
six-unit gap. The camera is frozen until the player walks right past roughly x = 8.3.

`snapToTarget()` runs the same clamp, so a teleport into the starting area is pinned identically.

## Scope

### In scope

- Deriving the confiner from the level rather than hard-coding it, with a sensible default when the
  level says nothing. The level properties file added by
  [part-5/01](../camera/part-5/01-level-properties-format.md) is the natural home for explicit bounds;
  `LevelProperties` and `LevelLoader` already exist and already carry `verticalBias`.
- A defined fallback when a level has no bounds. Decide between the loaded solids' bounding box and a
  default rectangle, justify the choice in your report, and make it a class-owned constant either way.
- Keeping the existing degenerate-case behaviour: when the view is wider or taller than the confiner,
  the camera centres on the confiner instead of clamping to an inverted range. That branch is already
  correct and its tests must keep passing.
- Whatever `Main` needs so the shipped starting area is not pinned.

### Out of scope

- Per-zone confiners, or smoothing the transition between confiners.
- Authoring bounds in the editor.
- Free-look's own behaviour beyond confirming the clamp no longer blocks it — that is
  [B-03](03-free-look-dead.md).
- Look-ahead tuning — that is [B-04](04-camera-trails-player.md).

## Definition of done

- **A failing test first.** `ConfinerPinTest` (or similar) reproducing the report: a viewport sized as
  `Main` sizes it, a player at the shipped start position of (1, 5), the camera updated over several
  seconds while the player moves — and an assertion that the camera position **does not change**.
  That test must go red only once the fix lands. Convert it into the positive assertion afterwards
  rather than deleting it, so the regression stays pinned.
- A level whose bounds are declared in its properties file produces a confiner matching those bounds.
- A level with no declared bounds produces the documented fallback.
- The camera follows the player normally at the shipped start position.
- The existing degenerate cases (view wider than the confiner, view taller than the confiner) still
  centre rather than clamp, and `part-5/03`'s tests pass unmodified.
- `snapToTarget` lands on the player, not on a clamp corner, at the start position.
- `docs/level-format-and-io.md` documents the bounds property if you add one.
- The whole existing suite passes unmodified.

## Implementation details

Be careful with viewport arithmetic in tests. `new ExtendViewport(12, 8)` then `update(1280, 720,
true)` gives a world of 14.222 × 8, **not** 12 × 8, because `ExtendViewport` extends the short axis to
fill the aspect ratio. `update(1200, 800, true)` gives exactly 12 × 8. Several existing camera tests
depend on knowing which of those they are using.

`PlayerCamera` holds an `OrthographicCamera`, not a `Viewport`, so world extents inside it come from
`camera.viewportWidth` / `camera.viewportHeight` scaled by `camera.zoom` — that is what `clampToBounds`
already does.

Note the interaction with zoom: at `MAX_ZOOM = 2.5` the view is 35.55 × 20, so on a 40 × 24 confiner
the legal box shrinks to x ∈ [17.78, 22.22], y ∈ [10, 14]. Whatever bounds you derive, a zoomed-out
camera will be clamped much harder than a zoomed-in one, and a small level will hit the degenerate
branch at high zoom. Make sure that is deliberate rather than a surprise.

### Rejected alternative

Removing the clamp near level edges, or shrinking it. The clamp is the feature — it is what stops the
camera showing the void outside the level. The bug is the bounds being fiction, not the clamping.
