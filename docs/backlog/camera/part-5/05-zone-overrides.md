# C5-05 — Zone overrides, and arbitration with player zoom control

**Stage:** 5 · **Blocks:** [06](06-zone-editor-tool.md) ·
**Depends on:** [04](04-camera-zone-entities.md), [02](02-vertical-bias-property.md),
[part-2/01](../part-2/01-zoom-state.md)

## Context

[04](04-camera-zone-entities.md) put zones in the world and can tell which one the player is in.
Nothing reads them yet. This item makes them take effect.

Two overrides ship: `verticalBias`, completing the cascade the user asked for
(`PlayerCamera.VERTICAL_BIAS` → level property → zone), and `zoom`.

Zoom is the interesting one, because the player also controls it. The user's answer to that was
explicit: both coexist, with an option on the authored zone to **override** or **uphold** player
control. This item implements that arbitration.

## Scope

### In scope

- Extending `verticalBias()` with the zone layer.
- Applying a zone's `zoom` according to its `ZoomControl`.
- Damped transitions on both entering and leaving a zone.

### Out of scope

- New override fields beyond bias and zoom. The pattern here makes adding one cheap.
- Blending values across overlapping zones — first match wins, per
  [04](04-camera-zone-entities.md).

## Definition of done

- `verticalBias()` resolves zone → level property → constant, taking the first that is present.
- `ZoomControl.OVERRIDE`: the zone's zoom is imposed while the player is inside, and the player's own
  zoom keys are ignored, or rather deferred — see below.
- `ZoomControl.UPHOLD`: the zone's zoom is applied on entry, and the player may then freely zoom away
  from it and keep that choice for as long as they remain inside.
- Entering and leaving a zone changes the camera smoothly. Both values already flow through dampers, so
  this should require no new code — assert it rather than build it.
- `ZoneOverrideTest` pins:
  - Bias cascade: zone value wins over level value wins over constant.
  - A zone with only a zoom override does not disturb the bias, and vice versa. This is the `hasX` flag
    behaviour from [04](04-camera-zone-entities.md) and is the likeliest thing to break.
  - `OVERRIDE`: player zoom input inside the zone does not change the zoom.
  - `OVERRIDE`: leaving the zone restores the zoom the player had before entering.
  - `UPHOLD`: player zoom input inside the zone does change the zoom, from the zone's value.
  - `UPHOLD`: re-entering the zone re-applies the zone's zoom.
  - Walking a boundary back and forth does not accumulate drift in either mode.
  - No zone → behaviour identical to before this item.

## Implementation details

### The bias cascade

```java
protected float verticalBias() {
    CameraZone zone = activeZone();
    if (zone != null && zone.hasVerticalBias) {
        return zone.verticalBias;
    }
    return levelProperties.verticalBias;
}
```

Three layers, one expression, and still the same accessor signature introduced back in
[part-4/03](../part-4/03-vertical-rules.md).

### Zoom arbitration

The mechanism that makes both modes fall out cleanly is to remember the player's own zoom target
separately from the effective one:

```java
CameraZone zone = activeZone();
boolean entering = zone != previousZone;

if (zone != null && zone.hasZoom) {
    if (zone.zoomControl == ZoomControl.OVERRIDE) {
        zoomTarget = zone.zoom;
    } else if (entering) {
        zoomTarget = zone.zoom;
    }
} else if (entering && previousZone != null) {
    zoomTarget = playerZoomTarget;
}
previousZone = zone;
```

`UPHOLD` writes the zone's zoom **once, on entry**, and then leaves `zoomTarget` alone so
[part-2/02](../part-2/02-keyboard-zoom.md)'s input can move it. `OVERRIDE` writes it every frame, which
is what makes player input inside the zone have no lasting effect — the input still updates
`playerZoomTarget`, so the player's preference is preserved and restored on exit rather than being
discarded. That restoration is why `OVERRIDE` is tolerable at all: a player who had zoomed out for a
tricky jump does not get silently reset by walking through a scripted zone.

Route player zoom input into `playerZoomTarget` and let this block decide `zoomTarget`. Doing it the
other way round — having the input check the zone — spreads the arbitration across two files and is
how the "walking a boundary accumulates drift" test starts failing.

`entering` compares zone identity, not position, so a zone whose rectangle moves does not spuriously
re-trigger.

### Rejected alternative

A stack of zone effects, pushed on entry and popped on exit. It handles nesting properly, but nesting
is already ruled out by first-match-wins, and a stack survives level unloads badly — a missed pop
leaves the camera permanently wrong with no obvious cause.
