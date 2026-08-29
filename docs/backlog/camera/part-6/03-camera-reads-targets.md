# C6-03 — The camera follows targets, not the player

**Stage:** 6 · **Blocks:** nothing ·
**Depends on:** [02](02-camera-target-component.md),
[part-1/04](../part-1/04-player-camera-wiring.md)

## Context

[02](02-camera-target-component.md) put a `CameraTarget` on the player and changed nothing. This item
makes the camera actually read it: the focus point becomes the weighted centroid of every active
`CameraTarget` in the world, instead of `Player.getX()` / `Player.getY()`.

With one target of weight `1f` and zero offsets — which is exactly what the game has today — the
centroid reduces to the player's position. That is the property that makes this item safe: parts 1
through 5 keep working without modification, and every camera test written before it keeps passing.

This is the last item in the backlog and the payoff for the user's ECS question. After it, framing a
second entity is a matter of adding a component to that entity, with no camera code involved.

## Scope

### In scope

- Replacing the focus computation's direct `Player` reads with a weighted centroid over
  `CameraTarget`s.
- Applying each target's `offsetX` / `offsetY` and skipping inactive ones.
- Handling zero targets.

### Out of scope

- Zooming to fit all targets in view. It is the obvious next feature and is deliberately left out: it
  makes the target set a third writer to the zoom damper alongside player input and zone overrides, and
  that arbitration deserves its own design pass. The proposal records it as an open question.
- Per-target damping or priority beyond `weight`.
- The vertical bias, look-ahead, free-look, deadzone, confiner, and zone layers. All of them consume the
  focus point and are unaffected by where it comes from — this item changes one expression, not the
  pipeline.

## Definition of done

- With only the player carrying a target, the camera behaves **identically** to before, including at
  floating-point precision. Every camera test from parts 1–5 passes unmodified; this is the primary
  acceptance criterion.
- Two targets of equal weight place the focus at their midpoint; unequal weights bias it proportionally.
- A target with `active = false` contributes nothing.
- Offsets shift a target's contribution before weighting.
- With no active targets, the focus holds its previous value rather than snapping to the origin. A
  camera that flies to `(0, 0)` for the one frame between a player despawning and respawning is a
  visible glitch, and the origin is not a meaningful position.
- Nothing allocates per frame — the query buffer from [01](01-non-allocating-query.md) is a field, and
  the accumulation uses scalars or a reused `Vector2`.
- `CameraTargetFollowTest` pins: single target matching the old behaviour; midpoint of two equal
  targets; weighted split; inactive target ignored; offsets applied; all-inactive holding position; zero
  targets holding position; a target added mid-frame being picked up on the next update.
- `docs/architecture.md` states that the camera's focus is defined by `CameraTarget` components.

## Implementation details

```java
targets = world.entitiesWithInto(CameraTarget.class, targets);

float sumX = 0f;
float sumY = 0f;
float sumWeight = 0f;

for (int i = 0; i < targets.size; i++) {
    CameraTarget target = world.get(targets.get(i), CameraTarget.class);
    if (!target.active || target.weight <= 0f) {
        continue;
    }
    sumX += (positionX(targets.get(i)) + target.offsetX) * target.weight;
    sumY += (positionY(targets.get(i)) + target.offsetY) * target.weight;
    sumWeight += target.weight;
}

if (sumWeight > 0f) {
    focus.set(sumX / sumWeight, sumY / sumWeight);
}
```

The `sumWeight > 0f` guard covers zero targets, all-inactive targets, and the degenerate all-zero-weight
case in one line, and gives the hold-position behaviour for free by simply not writing `focus`.

Skipping non-positive weights matters: a target with `weight = 0f` would otherwise contribute nothing to
the sums but also nothing to the divisor, which is harmless — but a *negative* weight would drag the
focus away from itself and could zero the divisor entirely. Rejecting it at the loop is cheaper than
validating at attach time.

`focus.y` still has the vertical bias added after this, per
[part-4/05](../part-4/05-anticipatory-fall-pan.md); that expression is untouched.

### Getting a target entity's position

The player's position still comes from `Player`, since [02](02-camera-target-component.md) deliberately
left physics state out of the ECS. So `positionX` / `positionY` above need a way to resolve an entity id
to a world position. For a single-entity world the honest implementation is to check whether the entity
is the player's and read `Player`; when a second target type appears, that method is the one place that
changes. Keep it a single small method for exactly that reason, and do not scatter the resolution across
the loop.

### Rejected alternative

Keeping `Player` as a special primary target and treating components as additive secondary targets. It
avoids the position-resolution problem above and would be less code today. It is rejected because it
preserves the special case the user asked to remove — the moment the camera should follow a vehicle
*instead* of the player, the special case has to be unwound anyway, and unwinding it later means
touching code that parts 1–5 have since built on.
