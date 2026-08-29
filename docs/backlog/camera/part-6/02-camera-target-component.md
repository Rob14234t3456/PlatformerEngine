# C6-02 — The `CameraTarget` component

**Stage:** 6 · **Blocks:** [03](03-camera-reads-targets.md) ·
**Depends on:** [01](01-non-allocating-query.md)

## Context

The camera follows `Player` directly. That is right for a platformer with one player and wrong for
everything that comes after it: a boss the camera should frame alongside the player, a vehicle the
player rides, a cutscene marker, a second player.

The user asked whether the camera could be part of the ECS so future entity types integrate easily. The
answer this backlog settled on is **yes for the camera's inputs, no for the camera itself** — the
camera stays a plain object on `Main`, but *what it looks at* becomes a component any entity can carry.

This item introduces the component and attaches one to the player. It deliberately does **not** change
where the camera looks; [03](03-camera-reads-targets.md) does that. Splitting them means this item
cannot break the camera at all, and lands the data model on its own.

## Scope

### In scope

- A `CameraTarget` plain-data component.
- Making the player an entity carrying one, if it is not already an entity.
- Removing targets on level unload.

### Out of scope

- The camera reading any of it — [03](03-camera-reads-targets.md).
- Attaching targets to anything other than the player. Nothing else needs one yet, and the point of the
  component is that doing so later requires no camera change.
- Authoring targets in the editor.

## Definition of done

- `CameraTarget` exists in `bob.platformer.engine.camera` with public mutable fields, matching the
  engine's component style.
- The player carries a `CameraTarget` with `weight = 1f`, zero offsets, and `active = true`.
- The component is registered and removed alongside the rest of the player's lifecycle, so a respawn or
  level change does not leave a stale target behind or lose the live one.
- Camera behaviour is **unchanged** by this item. Assert it: an existing camera test must pass
  untouched.
- `CameraTargetTest` pins: the player having exactly one target after load; the target's default values;
  no duplicate targets after a level reload; the query from [01](01-non-allocating-query.md) finding it.
- `docs/architecture.md` describes the component and what a future entity would set on it.

## Implementation details

```java
public final class CameraTarget {
    public float weight;
    public float offsetX;
    public float offsetY;
    public boolean active;
}
```

Four fields, each earning its place:

- `weight` is the centroid weight in [03](03-camera-reads-targets.md). The player at `1f` and a boss at
  `0.5f` frames both while keeping the player dominant.
- `offsetX` / `offsetY` shift the point being followed away from the entity's origin — useful for an
  entity whose visual centre is not its position, and for framing a target slightly off to one side.
- `active` lets a target be switched off without removing the component. Removing and re-adding a
  component is the kind of churn that makes a per-frame query's results jitter; a boolean does not.

`active = false` on *every* target is a state [03](03-camera-reads-targets.md) has to handle, so the
flag's existence is what forces that case to be thought about rather than discovered.

### Where the player's target lives

If the player is not currently an entity in the `World`, making it one is in scope, and is the larger
half of this item. Keep it minimal: an entity id held by `Player`, carrying `CameraTarget` and nothing
else. Do **not** move the player's position, velocity, or physics state into components as part of this
— that is a much bigger change with real risk, and the camera needs none of it.

The camera reads the target's *position* from the player as it does today, until
[03](03-camera-reads-targets.md) generalises it. This item only needs the component to be findable.

### Rejected alternative

A `CameraTarget` carrying its own `x` and `y`, updated each frame by whatever owns it. It would decouple
the camera from `Player` entirely and make the centroid a pure read. It is rejected because it
duplicates position into a second place that can drift out of sync by one frame, and the engine has no
system layer to guarantee the update order that would fix that.
