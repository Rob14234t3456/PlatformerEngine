# P3-01 — Delta-scale solid motion and remove the `Player` reach-in

**Approval:** not needed — standalone bug fix · **Fixes:** #10 · **Blocks:**
[02](02-transform-changed-sync.md)

## Context

[`Solid.logic()`](../../../core/src/main/java/bob/platformer/engine/objects/solids/Solid.java):

```java
public void logic() {
    position.add(velocity);
    if (Player.hasInstance() && Player.getInstance().getContactSolid() == this) {
        Player.getInstance().translate(velocity.x, velocity.y);
    }
}
```

Three problems, all of which get worse with curves:

1. **Not delta-scaled.** `position.add(velocity)` advances per *tick*, not per second. For a platform
   you stand on, frame-rate dependence is a mild annoyance. For a surface whose whole purpose is to
   *accumulate momentum into the player*, it means the height of your launch depends on your
   monitor's refresh rate.
2. **Translation only.** There is no rotation, and no notion of the surface having a velocity that
   varies from point to point along it.
3. **It reaches into a singleton.** Every solid asks the global `Player` whether it happens to be
   standing on it. It does not generalise past one particle — and `ParticleTable` already supports
   many, with independent contact state per row.

This item fixes 1 and 3 for **polygons**, which is worth doing on its own merits. Doing it first also
means the curve version in [03](03-rotating-curve-contact.md) applies an already-working pattern
rather than inventing one.

## Scope

### In scope

- `Solid.logic()` takes `delta` and scales by it.
- The platform-carry moves from `Solid` reaching into `Player` to the physics step consulting each
  particle's own contact.
- A surface-velocity concept that generalises: `v_surface` at a contact, currently constant across a
  polygon.

### Out of scope

- Rotation — [02](02-transform-changed-sync.md).
- Curves — [03](03-rotating-curve-contact.md).
- `OscillatingSquare`'s motion *shape*. Its trajectory changes visually as a consequence of correct
  delta scaling; that is the fix, not a regression. Retune the amplitude if it looks wrong, and say
  so.

## Definition of done

- `Solid.logic(float delta)` — `position.mulAdd(velocity, delta)`.
- `Main.logic()` passes `Gdx.graphics.getDeltaTime()` through `Solids.logic(delta)`.
- **No `Player` reference in `Solid`.** The import goes away entirely; this is the assertion to grep
  for.
- A particle resting on a moving platform is carried by it — verified at two different `delta` values
  producing the same *displacement per unit time*. That is the test that actually pins the bug; a
  single-delta test passes today.
- **Two** particles resting on the same moving platform are both carried. Today only the `Player`
  singleton is, and there is no test that would notice.
- A particle resting on a *static* solid is unaffected.
- `SolidTest` and `OscillatingSquareTest` updated for the new signature.
- `docs/physics-and-collision.md` updated.

## Implementation details

### The carry

Replace the reach-in with a per-particle step in `PhysicsSystem`. The contact already resolves to an
owning entity — that is what [part-1/01](../part-1/01-contact-identity.md) established — so the
surface velocity is available without asking any solid anything:

```java
// in step(), for a particle with an existing contact:
int owner = particles.contactOwnerEntity(row);
SolidRef ref = world.get(owner, SolidRef.class);
if (ref != null) {
    Vector2 v = ref.solid.getVelocity();
    x += v.x * delta;
    y += v.y * delta;
}
```

This is the degenerate case of the general formulation the rest of Part 3 wants:

```
v_surface(contact) = v_translation + ω × (contactPoint − pivot)
```

with `ω = 0` and the contact point irrelevant. Write it as a method
`Vector2 surfaceVelocityAt(int ownerEntity, float px, float py)` returning `v_translation` today, so
[02](02-transform-changed-sync.md) widens a body rather than restructuring callers.

### Ordering

`Main.logic()` currently runs `Solids.logic()` → `syncSolids` → `step`. The solid moves, its edge rows
are rewritten to match, then particles step against the new rows. That order is correct and should
not change — the carry moves *into* `step`, which is the last of the three, so it sees the solid's
already-updated position. Keep it that way and add a comment, because this is now load-bearing in a
way it was not before.

### Why not keep the carry in `Solid.logic()`

Because `Solid.logic()` runs before `syncSolids`, so it carries the particle to match a position the
edge table does not yet have. Today that is invisible: the particle is translated by `velocity` and
the edge is translated by `velocity` in the same frame, so they stay in agreement by luck of both
being the same constant. As soon as the surface velocity varies along the surface — which is the
entire point of [03](03-rotating-curve-contact.md) — that stops being true.

### `getVelocity()`

Lombok's `@Getter` on `Solid` exposes the live `Vector2`. Reading it here is fine; note that nothing
should mutate through it, and that `Solid` has no velocity setter — `OscillatingSquare` writes it
from inside the class. Leave that alone.
