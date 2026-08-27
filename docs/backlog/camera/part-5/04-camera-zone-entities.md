# C5-04 — Camera zones as ECS entities

**Stage:** 5 · **Blocks:** [05](05-zone-overrides.md), [06](06-zone-editor-tool.md) ·
**Depends on:** [01](01-level-properties-format.md), [part-6/01](../part-6/01-non-allocating-query.md)

## Context

Global per-level settings are not enough. A level often has one section that wants a wider view and
another that wants the camera biased downward. That is a *region* property, not a level property.

Camera zones are authored rectangles in the level. When the player is inside one, it supplies
overrides for the camera's settings.

This item is the data and the containment test only. What the overrides actually *do* is
[05](05-zone-overrides.md) — splitting them keeps each item small and lets the zone data land and be
verified before any camera behaviour depends on it.

Zones are the concrete answer to the user's question about the camera and the ECS: they are entities
carrying a `CameraZone` component, so anything that can be an entity can carry one.

## Scope

### In scope

- A `CameraZone` plain-data component.
- Loading zones from the level into the ECS `World` as entities.
- Determining which zone, if any, contains the player, each frame, without allocating.

### Out of scope

- Applying any zone value to the camera — [05](05-zone-overrides.md).
- Authoring zones in the editor — [06](06-zone-editor-tool.md). Until then zones are hand-written into
  the level file, which is enough to test against.
- Blending between overlapping zones.

## Definition of done

- `CameraZone` exists in `bob.platformer.engine.camera` as public mutable fields, matching the engine's
  component style.
- Zones in a level's properties file become entities in the `World` on load, and are removed on unload.
- A method returns the zone containing a given point, or `null`, allocating nothing.
- Overlapping zones resolve deterministically — **first match in level file order wins**. Pin this in a
  test; "whichever the map iterates first" is not a specification and will produce a bug report the
  first time an author overlaps two zones.
- `CameraZoneTest` pins: a point inside one zone; a point in no zone; a point on a zone boundary
  (inclusive, matching `Deadzone.contains`); overlapping zones resolving by order; a level with no
  zones behaving exactly as before; zones surviving a level reload without duplicating.
- `docs/level-format-and-io.md` documents the zone schema.

## Implementation details

```java
public final class CameraZone {
    public float x;
    public float y;
    public float width;
    public float height;
    public float verticalBias;
    public float zoom;
    public ZoomControl zoomControl = ZoomControl.UPHOLD;
    public boolean hasVerticalBias;
    public boolean hasZoom;
}
```

The `hasX` flags are what make a zone an *override* rather than a full replacement — a zone that only
wants to change the bias must not also silently force the zoom to a default-initialised `0f`. If
[01](01-level-properties-format.md) chose `Json`, these can be derived from field presence at parse
time; if it chose CSV, they come from an empty column. Either way the flags are the camera's interface
and [05](05-zone-overrides.md) reads them.

### Zone shape

Rectangles, not `Polygon2`. The proposal left this open; rectangles win here because containment is
four comparisons with no allocation, the editor tool in [06](06-zone-editor-tool.md) becomes a drag
rather than a polygon session, and no camera behaviour so far needs a non-convex region. If a level
ever genuinely needs one, two overlapping rectangles with a defined precedence order — which this item
specifies — cover most of the cases.

### The non-allocating query

```java
for (int i = 0; i < zoneEntities.size; i++) {
    CameraZone zone = world.get(zoneEntities.get(i), CameraZone.class);
    if (contains(zone, x, y)) {
        return zone;
    }
}
```

`World.entitiesWith(Class)` allocates a fresh collection on every call, which is why this item depends
on [part-6/01](../part-6/01-non-allocating-query.md). Do not work around that dependency by caching
the result of `entitiesWith` at load time — a cached list goes stale the moment anything adds a zone
entity, and it is precisely the kind of shortcut that is invisible until it is a bug. Take the
dependency.

### Rejected alternative

Storing zones in a flat list on `LevelProperties` rather than as entities. It is less machinery and
would work today. It is rejected because the user asked specifically for the camera's inputs to live in
the ECS so future entity types can participate — a zone attached to a moving platform, or one enabled
by a trigger, costs nothing under the entity model and requires a rewrite under the list model.
