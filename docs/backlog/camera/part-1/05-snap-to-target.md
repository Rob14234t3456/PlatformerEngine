# C1-05 — `snapToTarget` for teleports

**Stage:** 1 · **Blocks:** [part-3/02](../part-3/02-rmb-binding.md) ·
**Depends on:** [04](04-player-camera-wiring.md)

## Context

`DebuggerMenu.bringPlayerToCursor()` teleports the player to the mouse position. With a damped camera
and nothing else, the camera then sails across the level over the following second — which is both
useless as a debug tool and a poor experience for anything else that teleports (respawns, doors,
checkpoints, level load).

A teleport is not motion; it is a discontinuity. The camera should be somewhere sensible on the very
next frame, with no travel.

This is small, but it is called out separately from [04](04-player-camera-wiring.md) because it has a
real design decision in it — what "somewhere sensible" means with a deadzone — and because
[part-3/02](../part-3/02-rmb-binding.md) needs to state that free-look explicitly does *not* go
through it.

## Scope

### In scope

- `PlayerCamera.snapToTarget()`.
- Calling it from `DebuggerMenu.bringPlayerToCursor()` and after level load.

### Out of scope

- Clearing the free-look offset. Free-look is independent of teleporting — see
  [part-3/02](../part-3/02-rmb-binding.md). `snapToTarget` must not touch it.
- A "snap on next update" deferred flag. Snap immediately; the camera has no dependency on the physics
  step having run.
- Any easing or "fast catch-up" mode. A teleport gets zero frames of travel, not a few.

## Definition of done

- `snapToTarget()` sets the camera position to the fully solved target with no damping applied, and
  calls `camera.update()`.
- `DebuggerMenu.bringPlayerToCursor()` calls it after moving the player.
- `PlayerCameraTest` pins:
  - After a teleport followed by `snapToTarget`, the camera is at the target immediately — before any
    `update(delta)` call.
  - A subsequent `update(delta)` does not move it further (it is already at rest).
  - The vertical bias is applied by the snap, so a snap followed by settling does not drift
    vertically.
  - The snapped position respects the bounds clamp once
    [part-5/03](../part-5/03-confiner.md) lands — assert it goes through the same `clampToBounds` path
    rather than duplicating the arithmetic.
  - `snapToTarget` does nothing when `Player` has no instance.

## Implementation details

The snap must reuse the same pipeline as `update`, minus the damper. Duplicating the focus and bias
arithmetic is how the two drift apart the first time part-4 adds a vertical rule.

```java
public void snapToTarget() {
    if (!Player.hasInstance()) {
        return;
    }
    computeFocus(focus);
    target.set(focus);
    clampToBounds(target);
    Camera camera = viewport.getCamera();
    camera.position.set(target.x, target.y, 0f);
    camera.update();
}
```

Note the deliberate difference from `update`: the snap sets the target to the **focus point itself**,
bypassing `deadzone.solve`. Running the deadzone solve here would leave the player sitting at the
deadzone edge immediately after a teleport, so the very next small movement would push the camera —
the player would arrive somewhere and the camera would then drift. Bypassing it re-centres the player
in the box, which is what "arrive somewhere sensible" means.

Extract the shared focus computation so `update` and `snapToTarget` cannot disagree. As later parts
add look-ahead and vertical rules, the decision each one has to make is whether it belongs in the
shared focus (and so applies to snaps too) or only in `update`; the split above forces that decision
to be made explicitly.

### Rejected alternative

Detecting teleports inside `update` by watching for a large frame-over-frame jump in the player's
position, and snapping past some threshold. It needs a magic threshold, it misfires on genuinely fast
movement, and it silently does the wrong thing for a slow teleport. An explicit call from the code
that actually knows a teleport happened is both simpler and correct.
