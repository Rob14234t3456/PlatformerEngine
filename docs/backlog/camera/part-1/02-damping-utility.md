# C1-02 — Frame-rate-independent damping utility

**Stage:** 0 · **Blocks:** [04](04-player-camera-wiring.md) · **Depends on:** nothing

## Context

Every smoothed quantity in this feature — position, zoom, free-look offset, look-ahead, smoothed
velocity — needs the same operation: move a value a fraction of the way toward a target, where the
fraction is derived from `delta` so the result does not change with frame rate.

The naive form, `current += (target - current) * .1f`, is the single most common defect in camera
code: at 144 Hz the camera is 2.4× snappier than at 60 Hz, and the behaviour is unreproducible
between machines. [code-review-report.md](../../../code-review-report.md) already flags per-frame
constants elsewhere in this codebase.

Making this a tested standalone utility before anything uses it means the correctness argument is made
once, in one place, rather than re-argued in five items by five agents.

## Scope

### In scope

- A `Damping` final class in `bob.platformer.engine.camera` with static float and `Vector2` overloads.
- Its tests.

### Out of scope

- Spring-damper (critically damped second-order) smoothing. Exponential damping has no overshoot and
  no velocity state to carry, which is what this camera wants. If overshoot is ever desired it is a
  separate item.
- Any caller. Nothing uses this in this item.

## Definition of done

- `Damping.factor`, `Damping.towards(float, float, float, float)` and
  `Damping.towards(Vector2, Vector2, float, float)` exist.
- `DampingTest` pins:
  - **Frame-rate independence.** Stepping one second as a single `delta = 1f` step, as 60 steps of
    `1/60f`, and as 240 steps of `1/240f` converges to the same value within `1e-4`. This is the test
    that gives the utility its reason to exist and it must not be dropped.
  - `delta == 0` leaves the value exactly unchanged.
  - `stiffness == 0` leaves the value exactly unchanged.
  - The result never overshoots the target, for large `delta` and large `stiffness` alike.
  - A target already equal to the current value is a no-op.
  - The `Vector2` overload mutates in place and returns the same instance — it must not allocate.

## Implementation details

```java
public final class Damping {

    private Damping() {
    }

    public static float factor(float stiffness, float delta) {
        return 1f - (float) Math.exp(-stiffness * delta);
    }

    public static float towards(float current, float target, float stiffness, float delta) {
        return current + (target - current) * factor(stiffness, delta);
    }

    public static Vector2 towards(Vector2 current, Vector2 target, float stiffness, float delta) {
        return current.lerp(target, factor(stiffness, delta));
    }
}
```

The correctness argument, worth stating once here since the rest of the backlog leans on it: the
continuous system `dx/dt = k(target - x)` has the exact solution
`x(t + d) = target + (x(t) - target) e^(-k d)`, so the factor `1 - e^(-k d)` is not an approximation
of the per-frame lerp — it is the closed-form solution, and composing two steps of `d1` and `d2` gives
exactly the same result as one step of `d1 + d2` because `e^(-k d1) e^(-k d2) = e^(-k (d1 + d2))`.
That identity is precisely what the frame-rate-independence test checks.

`factor` is naturally in `[0, 1)` for non-negative `stiffness` and `delta`, so no clamp is needed and
overshoot is structurally impossible. Do not add a `MathUtils.clamp` — it would hide a sign error
rather than prevent one.

The `Vector2` overload deliberately mutates. It is called several times per frame from the camera
update and the hot path must not allocate.

### Rejected alternative

Putting these as private methods on `PlayerCamera`. They would be untestable in isolation, and
`part-2`, `part-3` and `part-4` would each end up with their own copy — with their own chance of
regressing to a bare lerp.
