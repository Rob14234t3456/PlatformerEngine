# C1-04 — `PlayerCamera` and its wiring into `Main`

**Stage:** 1 · **Blocks:** [05](05-snap-to-target.md), [06](06-debug-readout.md),
[part-2/01](../part-2/01-zoom-state.md), [part-4/01](../part-4/01-smoothed-velocity.md),
[part-4/03](../part-4/03-vertical-rules.md), [part-5/03](../part-5/03-confiner.md),
[part-6/03](../part-6/03-camera-reads-targets.md) ·
**Depends on:** [part-0/01](../part-0/01-hud-viewport.md), [02](02-damping-utility.md),
[03](03-deadzone.md)

## Context

This is the item that makes the camera exist. The two preceding part-1 items and the HUD split are
deliberately dependency-free building blocks; this one assembles them and puts the result in the game
loop.

It is the widest fan-out node in the backlog — six later items wait on it — so it should be kept as
small as it can be while still producing a camera that visibly follows the player. Every behaviour
that can be deferred is deferred.

## Scope

### In scope

- A `PlayerCamera` class in `bob.platformer.engine.camera` owning the world `Viewport`.
- The two constants this class owns: `private static final float FOLLOW_STIFFNESS = 6f` and
  `public static final float VERTICAL_BIAS = .75f`. `VERTICAL_BIAS` is `public` because
  [part-5/01](../part-5/01-level-properties-format.md) seeds a level-property default from it;
  `FOLLOW_STIFFNESS` is only read here and stays private.
- The focus → deadzone → damp → write pipeline, with the extension points later parts plug into left
  as no-ops or obvious seams.
- `Main` constructing it and calling `update(delta)` in `logic()`.

### Out of scope

- Zoom ([part-2](../part-2/)), free-look ([part-3](../part-3/)), look-ahead and the vertical rules
  ([part-4](../part-4/)), bounds clamping ([part-5/03](../part-5/03-confiner.md)), ECS focus targets
  ([part-6](../part-6/)).
- `snapToTarget` — that is [05](05-snap-to-target.md), immediately after.
- Any debug drawing — [06](06-debug-readout.md).
- The constant vertical bias is applied here, from `VERTICAL_BIAS`, because leaving it
  out would make the initial camera feel obviously wrong and invite a "fix" in the wrong place. It
  becomes a level property in [part-5/02](../part-5/02-vertical-bias-property.md).

## Definition of done

- `PlayerCamera` exists and `Main.logic()` calls `playerCamera.update(delta)` using the same delta it
  passes to `PhysicsWorld.step`.
- `PlayerCameraTest` (extending `testsupport.AcceptanceTest`) pins:
  - A camera constructed at the player's position stays put when the player does not move.
  - Moving the player less than the deadzone half-extent leaves the camera position exactly unchanged
    across many updates — the deadzone does not leak.
  - Moving the player far right and updating for two simulated seconds brings the camera to within a
    small epsilon of the solved target, and it approaches monotonically without overshoot.
  - The camera's `y` settles at the player's `y` plus `VERTICAL_BIAS`, not at the player's `y`.
  - Frame-rate independence again, at the assembled level: 60 steps of `1/60f` and 240 of `1/240f`
    land within `1e-3` of each other.
  - `update` does not move the camera when `Player` has no instance.
- No allocation in `update` — the scratch vectors are fields.
- [architecture.md](../../../architecture.md)'s loop description gains the camera update.

## Implementation details

### Shape

```java
public class PlayerCamera {

    private final Viewport viewport;
    private final Deadzone deadzone;
    private final Vector2 focus = new Vector2();
    private final Vector2 target = new Vector2();

    public PlayerCamera(Viewport viewport) { … }

    public void update(float delta) {
        if (!Player.hasInstance()) {
            return;
        }
        computeFocus(focus);
        deadzone.solve(position(), focus.x, focus.y, target);
        clampToBounds(target);
        Camera camera = viewport.getCamera();
        Vector2 next = Damping.towards(
                position(), target, FOLLOW_STIFFNESS, delta);
        camera.position.set(next.x, next.y, 0f);
        camera.update();
    }
}
```

`clampToBounds` is a no-op method in this item, existing so
[part-5/03](../part-5/03-confiner.md) is a body change rather than a pipeline change.

### Pipeline order is load-bearing

The order is **focus (+ bias) → deadzone → clamp → damp → write**, and later parts insert into it at
fixed points: look-ahead and free-look between focus and deadzone, zoom before the deadzone rescale.

Damping is **last**. If the camera were damped and then clamped, the clamp would fight the damper at
a bound and produce a visible per-frame jitter; clamping the target first means the damper eases into
a stationary target and simply stops.

### The camera position round-trip

`Camera.position` is a `Vector3` and `Damping.towards` takes `Vector2`. Keep a `Vector2` field
mirroring the camera position rather than allocating a `Vector2` per frame from the `Vector3`;
`position()` above returns that field, refreshed from the camera at the top of `update`. `z` stays
`0` throughout — this is an `OrthographicCamera` and nothing here has any business changing it.

### Where it lives in `Main`

`Main` gains a `private PlayerCamera playerCamera;`, constructed in `create()` after `viewport`, and
updated in `logic()` **after** `physicsWorld.step(delta)`. Ordering matters: stepping first means the
camera reacts to the position the player will be drawn at this frame, not the previous one, which
removes a one-frame lag between the sprite and the camera.

`logic()` should hoist `Gdx.graphics.getDeltaTime()` into a local and pass it to both `step` and
`update` so the two cannot drift.

### Rejected alternative

A static `Camera` manager mirroring `Solids` and `Menus`. The singleton registries in this codebase
exist because many unrelated call sites need them; the camera has exactly one owner (`Main`) and one
consumer (the viewport it already holds). A plain field keeps it constructible in tests with an
arbitrary viewport, which the acceptance tests above depend on.
