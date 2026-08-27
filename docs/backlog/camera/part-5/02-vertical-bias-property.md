# C5-02 — Per-level vertical bias

**Stage:** 5 · **Blocks:** [05](05-zone-overrides.md) ·
**Depends on:** [01](01-level-properties-format.md), [part-4/03](../part-4/03-vertical-rules.md)

## Context

`VERTICAL_BIAS` places the player below screen centre so more of the level above is visible. That is
the right default for a level built around ascending jumps and a poor one for a level built around
descending into a pit, where the player wants to see below them.

The user's requirement is explicit: the bias must be variable per level, with a sensible default, and
it is the first global level property.

[01](01-level-properties-format.md) built the file; [part-4/03](../part-4/03-vertical-rules.md) left a
`verticalBias()` accessor with a single-line body. This item joins them.

## Scope

### In scope

- A `verticalBias` field on `LevelProperties`, defaulting to `CameraConstants.VERTICAL_BIAS`.
- `PlayerCamera.verticalBias()` returning the current level's value.
- Picking up the new level's value when a level is loaded.

### Out of scope

- Zone-level overrides — [05](05-zone-overrides.md), which extends the same accessor.
- Any other level property. This is the first one; more can follow the pattern without needing a
  backlog item each.
- Editing the bias from the editor UI.

## Definition of done

- A level whose properties file sets `verticalBias` uses it; a level with no properties file uses
  `CameraConstants.VERTICAL_BIAS`.
- A **negative** bias works and points the camera downward. This is not an edge case — it is the
  descending-level scenario the feature exists for, and it must be an explicit test.
- Switching levels at runtime picks up the new level's bias without a restart, and without the camera
  lurching: the change flows through the existing position damping rather than being applied to the
  camera's position directly.
- `VerticalBiasPropertyTest` pins: default when absent; parsed value when present; negative value;
  a level switch changing the effective bias; the bias reaching the focus computation via
  `verticalBias()` and not via a second read of the enum.
- `docs/level-format-and-io.md` gains `verticalBias` with its meaning, sign convention, and default.

## Implementation details

```java
protected float verticalBias() {
    return LevelLoader.currentProperties().verticalBias;
}
```

The accessor keeps its signature from [part-4/03](../part-4/03-vertical-rules.md), so nothing in the
focus computation changes. That is the whole point of having introduced the seam.

Whether the camera reads `LevelLoader` directly or holds a `LevelProperties` reference handed to it on
level load is the implementer's call. Holding a reference is slightly faster and makes the camera
testable without touching the loader; reading through the loader has one less thing to keep in sync
when a level changes. Prefer the reference, and set it from wherever level loading already notifies
the rest of the engine.

### The sign convention is worth pinning down

Positive bias moves the camera **up** relative to the player, so the player appears **below** centre.
Negative bias does the reverse. Write this into `docs/level-format-and-io.md` in those words — it is
the single thing a level author will get backwards, and the test for a negative value is what keeps
the code honest about it.

### No lurch on level change

The bias enters the focus point, which then passes through the deadzone and the position damper. So a
level whose bias differs from the previous one produces a smooth camera drift, not a jump. That is
correct behaviour for a mid-level change and slightly wrong for a level *load*, where the camera should
simply start in the right place — but [part-1/05](../part-1/05-snap-to-target.md)'s `snapToTarget()`
already handles that, and level loading should already be calling it. Verify that it does; if it does
not, calling it is in scope here.

### Rejected alternative

A per-level bias expressed as a fraction of the viewport height rather than in world units. It sounds
more portable, but `ExtendViewport` changes the world height with the window's aspect ratio, so the
same fraction would place the camera differently on different monitors — the same trap
[part-2/03](../part-2/03-deadzone-scales-with-zoom.md) avoids.
