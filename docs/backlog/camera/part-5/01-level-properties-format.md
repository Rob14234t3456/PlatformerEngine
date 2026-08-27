# C5-01 — Level properties file and format refactor

**Stage:** 1 · **Blocks:** [02](02-vertical-bias-property.md), [04](04-camera-zone-entities.md) ·
**Depends on:** nothing

## Context

A level today is a directory under `assets/levels/<name>/` containing exactly one file, `solids.csv`.
The loader hardcodes the string `"solids.csv"` inside `LevelLoader.loadSolids` even though
`Paths.SOLIDS_FILENAME` exists for the purpose.

The camera work needs somewhere to put per-level configuration — starting with `verticalBias`, and
later the camera zones. There is nowhere to put it. This item creates that place, and takes the
opportunity to fix the hardcoded filename while the loader is open.

This has no dependencies and touches no camera code, so it is one of the backlog's parallel starters
and should be picked up early — [02](02-vertical-bias-property.md) and
[04](04-camera-zone-entities.md) both wait on it.

## Scope

### In scope

- A per-level properties file alongside `solids.csv`, loaded by `LevelLoader`.
- A `LevelProperties` value object holding the parsed result.
- Replacing the hardcoded `"solids.csv"` with `Paths.SOLIDS_FILENAME`.
- Levels with **no** properties file loading successfully with defaults. Every existing level under
  `assets/levels/` is in this state and none may break.

### Out of scope

- Any actual property. This item ships the mechanism with an empty or near-empty schema;
  [02](02-vertical-bias-property.md) adds the first real one.
- Camera zones, which are entities in the level rather than scalar properties —
  [04](04-camera-zone-entities.md).
- Writing properties back out from the editor. Loading only.

## Definition of done

- `LevelLoader` exposes a way to obtain a level's `LevelProperties`.
- A level directory with no properties file yields a `LevelProperties` populated entirely with
  defaults, and logs nothing alarming.
- A malformed properties file fails loudly with a message naming the level and the offending line,
  rather than silently falling back to defaults. A typo'd bias that silently does nothing is far worse
  to debug than a startup failure.
- `Paths.SOLIDS_FILENAME` is used; no `"solids.csv"` literal remains in the loader.
- `LevelPropertiesTest` pins: missing file → defaults; present file → parsed values; malformed file →
  a clear exception; unknown keys → ignored with a warning, not a failure.
- `docs/level-format-and-io.md` documents the new file, its location, and its optionality.

## Implementation details

### Choosing the format

The proposal leaves this open between a `properties.csv` — matching `solids.csv` and needing no new
dependency — and libGDX's built-in `Json`.

**Recommendation: libGDX `Json`.** The deciding factor is [04](04-camera-zone-entities.md): zones are
nested, repeated, heterogeneous records with optional fields, which CSV represents badly. Committing
to CSV now means either a second format later or a painful zone encoding. `Json` is already on the
classpath via libGDX, reads into a plain Java object with no annotations, and tolerates missing fields
by leaving the object's initialisers in place — which is exactly the "defaults" behaviour required
above.

The implementer may overrule this if they find a concrete reason, but should record the reason in
`docs/level-format-and-io.md` rather than leaving it implicit.

```java
public class LevelProperties {
    public float verticalBias = CameraConstants.VERTICAL_BIAS.getValue();
}
```

Public mutable fields, plain-data, matching the ECS component style already used in the engine. The
field above is shown for orientation; it is [02](02-vertical-bias-property.md) that actually adds and
wires it.

`Paths.PROPERTIES_FILENAME` is added here alongside the existing `SOLIDS_FILENAME`.

### Optionality is the hard requirement

The existing levels ship without this file and must keep working. Structure the load as: check for the
file; if absent, return `new LevelProperties()` — defaults from the field initialisers, no parsing at
all. Do not create the file on load, and do not write one out; a level with no camera configuration
should stay a level with no camera configuration.

### Rejected alternative

Putting the properties as a header block at the top of `solids.csv`. It avoids a second file, but it
means the solids parser has to handle two grammars, and it makes hand-editing a level's solids riskier
than it is today.
