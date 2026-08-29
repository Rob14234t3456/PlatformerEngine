# Proposal: expressive player animation — clip selection, cadence, and a procedural pose layer

> **Status: proposal / not implemented.** No Java in this document exists in the codebase. It describes a
> replacement for the animation half of
> [`Player`](../../../core/src/main/java/bob/platformer/engine/objects/particles/player/Player.java),
> driven by the contact and velocity data the physics core already produces
> ([physics-and-collision.md](../../physics-and-collision.md), [data-model.md](../../data-model.md)).
>
> **Already on disk:** a complete 92-frame example art set at `assets/sprites/playerv3/`, generated for
> this proposal. It is real art, not a placeholder — see [The example art set](#the-example-art-set).
>
> **Decisions taken** (see [Decisions](#decisions)): a uniform 64×64 source canvas with a fixed feet
> baseline; clip *selection* separated from clip *drawing*; distance-phased cadence for locomotion;
> squash/stretch and surface rotation done procedurally at draw time rather than baked into frames.
> `PIXELS_PER_UNIT` is `100f`, doubling the player's current on-screen size; impact speed becomes a
> `ParticleTable` column; `AnimationStateSelector` is its own object; `bounce` outranks `land_*`; and
> ceiling contacts are covered by `bounce` rather than a dedicated clip. **Left open:** only the
> follow-on gameplay question of `MOVE_SPEED` versus the character's size — see
> [Settled decisions](#settled-decisions).

## Contents

- [Motivation](#motivation)
- [What is wrong today](#what-is-wrong-today)
- [Decisions](#decisions)
- [Architecture](#architecture)
- [Part 1 — The motion state](#part-1--the-motion-state)
- [Part 2 — The clip set and its display conditions](#part-2--the-clip-set-and-its-display-conditions)
- [Part 3 — Cadence](#part-3--cadence)
- [Part 4 — The procedural pose layer](#part-4--the-procedural-pose-layer)
- [Part 5 — Renderer and asset pipeline](#part-5--renderer-and-asset-pipeline)
- [The example art set](#the-example-art-set)
- [Staging](#staging)
- [Settled decisions](#settled-decisions)

A contact sheet of every generated frame is in [`contact-sheet.png`](contact-sheet.png) — 16 clips, one
per row, labelled and index-numbered.

---

## Motivation

The physics core already knows a great deal that never reaches the screen. It knows the exact surface
normal under the player, the tangential and normal components of velocity, the pre-impact relative
velocity of every collision, and whether a contact is a slide or a bounce. `Player` reads a little of
this to steer movement, and then throws all of it away at draw time: the sprite is one of four clips,
always upright, always the same size, always advancing at the same rate.

The goal is a character that visibly *feels* the world — squashing on impact in proportion to how hard
it hit, stretching along its own velocity vector, leaning into a run, tilting to stand square on a
slope, bracing when a surface is too steep to walk. Most of that expressiveness does not come from more
frames. It comes from a thin continuous layer that reads the physics every frame and modulates how the
current frame is drawn. More frames make the clips read better; the procedural layer is what makes them
feel *reactive*, and it is by far the cheaper half.

---

## What is wrong today

Eleven concrete problems, all of which the design below has to answer. Several are pre-existing bugs
rather than missing features, and are flagged here rather than fixed in passing.

1. **Source frames are not a uniform size, but are drawn into a fixed box.** The existing `playerv2`
   frames measure 25×31, 26×28, 27×30, 57×52, 63×58. `Player.draw` passes `1, 1` as width and height
   and `.3f, .3f` as scale, so every one of those is squeezed into the same world-space quad. Apparent
   proportions and outline weight therefore change frame to frame, and the character visibly changes
   size the instant it changes state. This is the single most damaging problem: no amount of animation
   craft survives a renderer that rescales each frame differently.

2. **One global `animationTime`, never reset.** It accumulates from process start and is shared by all
   clips, so switching state lands on whatever phase the shared clock happens to be at. A one-shot clip
   (a landing, a launch) is not expressible at all.

3. **A single `FRAME_DURATION = .15f` for every clip.** `TextureAtlasAnimationSource` hardcodes it, so
   a walk cycle cannot scale with walking speed and a landing cannot punch faster than an idle breath.

4. **The sprite is always upright.** `draw` passes `0f` as rotation. The engine supports arbitrary
   surface angles — that is the whole point of the edge-based collision — and the player ignores them.

5. **No squash or stretch.** Nothing in the render path responds to impact or launch force.

6. **State is derived from instantaneous velocity only.** `controls()` sets `WALKING` if a key is down,
   then overrides to `JUMPING`/`FALLING` on `getVy()`'s sign. There is no landing, takeoff, apex,
   skid, wall-slide, slide or bounce state, and the airborne split flips on the exact frame `vy`
   crosses zero, which is the least interesting moment of a jump.

7. **`currentFrame.flip(...)` mutates the shared atlas region.** `TextureAtlas.findRegions` returns the
   atlas's own `TextureRegion` instances; flipping one mutates it for every other reader of that
   region, and leaves it flipped after the player is gone. Facing belongs in a negative `scaleX` on the
   draw call, not in the region.

8. **Facing is taken from the raw sign of `getVx()`.** It jitters whenever horizontal velocity is near
   zero — which, for a bouncy player being nudged by friction, is often.

9. **libGDX `Animation` only supports a uniform frame duration.** A punchy landing wants to hold its
   key poses (`[0.035, 0.045, 0.05, 0.05, 0.06, 0.07]`), which `Animation` cannot express.

10. **The draw origin is outside the quad.** `draw(..., -(WIDTH * 0.3f), -HEIGHT + 1f, ...)` puts
    `originX` at `-0.3` and `originY` at `0`. Rotation and scale pivot about that point, which is
    off the sprite entirely — usable only because rotation is always zero and scale is always uniform.

11. **The sprite's scale is inconsistent with `MOVE_SPEED`.** The player is drawn 0.3 world units tall
    while `MOVE_SPEED` is `10f` and the test platform in `Main.create()` is a full 1 unit tall. That is
    roughly 33 body-heights per second, next to a platform three times the player's height. No leg
    cycle can sell that speed, and no art direction survives that proportion.

---

## Decisions

### One uniform source canvas, with a fixed feet baseline

Every frame is 64×64 with the character's feet resting 5px above the bottom edge and the body centred
horizontally on x=32. Nothing is trimmed to its bounding box.

This costs atlas space — a lot of each frame is transparent — and it is worth it. A uniform canvas with
a fixed contact point means the renderer can pick any frame from any clip and draw it at exactly the
same size with exactly the same anchor, so switching clips never pops. It also means the sprite's
ground-contact point is a *known constant* rather than something derived per-frame, which is what makes
surface-aligned rotation and ground-anchored squash possible at all: both need a pivot at the feet.

It also settles the [user constraint](#the-example-art-set) that all frames be the same size, and the
generator's validator enforces it mechanically rather than by convention.

### Selection and drawing are separate layers

*Which clip plays* is a discrete decision made by a priority-ordered state machine once per frame.
*How that clip's current frame is drawn* is a set of continuous values — squash, stretch, rotation,
lean — integrated every frame from the physics.

Keeping them apart is what makes the result feel responsive on a small budget. The discrete layer can
only change on clip boundaries and has to hold clips long enough not to flicker; the continuous layer
reacts on the same frame the force arrives. Landing hard reads as *hard* because the squash impulse is
proportional to the actual impact speed, not because a different clip was chosen.

### Squash, stretch and rotation are procedural, never baked

The art set contains no pre-rotated frames and no pre-squashed variants of the same pose (the squash
*within* `land_hard` is dramatic staging, not force response). Baking these would multiply the frame
count by the number of surface angles and impact strengths, and would still quantise a continuous
quantity.

The cost is that the drawn result is a rescaled bitmap, so at extreme squash the outline weight changes
slightly. At the amounts proposed here (±25%) this is invisible, and the anisotropy factor in
[Part 4](#part-4--the-procedural-pose-layer) exists to keep it that way.

### Locomotion cadence is phased by distance, not time

A walk cycle advances by *how far the player has travelled along the surface*, not by elapsed time. One
stride of animation corresponds to a fixed distance of world travel.

This makes footfalls land in the right place at every speed, for free, and — the reason it matters for
a bouncy player specifically — it means the animation stops exactly when the player stops, rather than
continuing to shuffle while velocity decays to zero under friction. Speed-scaled time is the fallback
for clips with no meaningful stride (skidding, sliding, falling fast).

### `PlayerStates` is replaced, not extended

The new enum carries a clip name, a play mode, a cadence rule and its hold behaviour. Extending the
existing four-constant enum in place would leave the cadence hardcoded in `TextureAtlasAnimationSource`,
which is the thing being fixed. `AnimationSource` stays as the seam, so `FakeAnimationSource` keeps
rendering testable without GL — its return type changes from `Animation<TextureRegion>` to the new
`AnimationClip`, and the fake is a one-line change.

---

## Architecture

Seven pieces, in dependency order. Everything below `PlayerMotionState` is pure and unit-testable
without GL.

```
PhysicsWorld ──► PlayerMotionState      per-frame physics snapshot (no libGDX)
                        │
                        ├──► AnimationStateSelector ──► AnimationState ──► AnimationClip
                        │                                     │
                        │                              AnimationPlayer      clock, phase, play mode
                        │                                     │
                        └──► ProceduralPose ──────────────────┤            squash, stretch, rotation
                                                              ▼
                                                        PlayerRenderer      one batch.draw
```

`Player` keeps `controls()` and its physics responsibilities. `draw()` shrinks to delegating to
`PlayerRenderer` with a `PlayerMotionState`.

---

## Part 1 — The motion state

One immutable-per-frame snapshot, built in `Player` where the contact data already lives. This is the
only place that touches physics; everything downstream reads this record and nothing else, which is
what makes the rest testable with plain values.

| Field | Meaning | Source |
| --- | --- | --- |
| `grounded` | sliding along a surface | existing `isGrounded()` |
| `hasContact` | touching anything, slide or bounce | existing `canJump()` |
| `groundNormal` | normal of the last slid surface | existing field |
| `contactNormal` | normal of the last touched surface | existing field |
| `surfaceAngleDeg` | angle of `groundNormal` from +Y; flat = 0, wall = 90 | derived |
| `gravityAlignment` | `groundNormal · up`; 1 = flat floor, 0 = wall, <0 = ceiling | derived |
| `tangentSpeed` | velocity projected on the ground tangent | derived |
| `normalSpeed` | velocity projected on the ground normal | derived |
| `speedRatio` | `abs(tangentSpeed) / MOVE_SPEED` | derived |
| `verticalVelocity` | `getVy()` | existing |
| `airTime` | seconds since last grounded | existing timer |
| `groundTime` | seconds continuously grounded | new timer |
| `impactSpeed` | closing speed of the most recent collision | see below |
| `inputDir` | −1 / 0 / +1 from the movement keys | `controls()` |
| `facing` | latched −1 / +1 with hysteresis | see below |

**`impactSpeed` is the one piece of data that does not exist yet.** `SurfaceResponse` receives
`hit.relativeVx/relativeVy` — the exact pre-impact relative velocity — and discards it after resolving.
Two options:

- *Preferred:* add an `impactSpeed` column to `ParticleTable`, written by `PhysicsSystem` as
  `abs(relativeVelocity · normal)` on each resolved hit and cleared at the start of each step. Exact,
  cheap, and useful to anything else that wants impact data (particles, sound, screen shake).
- *Fallback:* have `Player` remember its own velocity from the previous frame and take the delta on the
  frame a contact appears. Requires no physics change, but is wrong when a step resolves multiple
  collisions and wrong again when gravity has already been applied.

**`facing` needs hysteresis.** Latch it: change the latched value only when `abs(tangentSpeed)` exceeds
a threshold (≈`0.15 * MOVE_SPEED`) *or* when `inputDir` is non-zero and disagrees with the latch. Below
that, hold. This kills the jitter in problem 8 and makes the player face their input rather than their
drift, which is what a player expects while being pushed by a moving platform.

---

## Part 2 — The clip set and its display conditions

Sixteen clips, replacing four. All sixteen exist as art at `assets/sprites/playerv3/`.

### Grounded

| Clip | Frames | Condition | Notes |
| --- | --- | --- | --- |
| `idle` | 8 | grounded, `speedRatio < 0.05`, no input | Breath ±3.5%, 0.6px bob, blink on frame 6 |
| `idle_fidget` | 10 | `idle` held > 4s | One-shot, returns to `idle`. Look left/right, anticipation crouch, small hop |
| `walk` | 8 | grounded, `0.05 ≤ speedRatio < 0.55` | Distance-phased |
| `run` | 8 | grounded, `speedRatio ≥ 0.55` | Distance-phased, longer stride, 11° lean |
| `skid` | 6 | grounded, `inputDir` opposes `sign(tangentSpeed)`, `speedRatio > 0.4` | Lean back 16°, braced leg, dust |
| `slope_brace` | 5 | grounded, `surfaceAngleDeg > 32`, `speedRatio < 0.15` | Dug-in asymmetric legs, squint |
| `slide` | 6 | grounded, `surfaceAngleDeg > 32`, moving down-slope, no input | Legs out front, trailing speed marks |

### Transitions

| Clip | Frames | Condition | Notes |
| --- | --- | --- | --- |
| `land_soft` | 4 | became grounded, `impactSpeed < 7` | One-shot, `minHold` 0.10s |
| `land_hard` | 6 | became grounded, `impactSpeed ≥ 7` | One-shot, `minHold` 0.16s. Pancake frame, impact dust |
| `jump_launch` | 4 | `jump()` fired this frame | One-shot, `minHold` 0.12s. Crouch → extend, launch dust |
| `bounce` | 4 | contact resolved with `abs(normalSpeed) > MAX_SLIDE_NORMAL_SPEED` | One-shot, `minHold` 0.12s. Squash → overshoot stretch |

### Airborne

| Clip | Frames | Condition | Notes |
| --- | --- | --- | --- |
| `rise` | 4 | airborne, `verticalVelocity > 2` | Legs tucked, mouth open |
| `apex` | 3 | airborne, `abs(verticalVelocity) ≤ 2` | Ping-pong. Arms/legs spread, wide eyes |
| `fall` | 6 | airborne, `verticalVelocity < −2`, above fast threshold | Loose flail, wavy mouth |
| `fall_fast` | 4 | airborne, `verticalVelocity < −11` | Stretched, speed lines, wide-o mouth |
| `wall_slide` | 6 | `hasContact`, `gravityAlignment < 0.35`, `verticalVelocity < 0` | Pressed against the wall, friction marks |

### Selection

`AnimationStateSelector` evaluates once per frame, in strict priority order. First match wins:

1. **Held one-shot.** If a transient clip is playing and either `minHold` has not elapsed or nothing in
   its `interruptibleBy` set matches, keep it. This is what stops a landing being cancelled on frame 2.
2. **New transient.** `bounce`, `land_hard`, `land_soft`, `jump_launch` — triggered by an edge, not a
   level, so each fires once on the frame its condition first becomes true.
3. **Wall slide.**
4. **Airborne** — `fall_fast`, `fall`, `apex`, `rise`.
5. **Grounded** — `skid`, `slide`, `slope_brace`, `run`, `walk`, `idle_fidget`, `idle`.

Rule 1 is doing more work than it looks. `Player`'s own Javadoc on `GROUND_MEMORY_SECONDS` explains
that a bouncing player holds contact on a *minority* of frames; without a minimum hold, every clip
decision would flicker in sympathy with that. `interruptibleBy` is the escape hatch — a landing is
interruptible by `jump_launch` immediately, so buffered jumps stay responsive, but not by `idle`.

---

## Part 3 — Cadence

Three modes. `AnimationClip` names one; `AnimationPlayer` applies it.

**`FIXED`** — constant seconds per frame. For clips whose speed carries no information.

**`SPEED_SCALED`** — `frameDuration = base / clamp(driverRatio, 0.35f, 2.5f)`, where `driverRatio` is
`speedRatio` for surface clips and `abs(verticalVelocity) / JUMP_SPEED` for airborne ones. Faster
motion, faster cycle.

**`DISTANCE_PHASED`** — the phase itself advances with travel, not time:

```
phase += abs(tangentSpeed) * delta / strideLength;
frameIndex = floor(phase * frameCount) % frameCount;
```

The animation is a pure function of distance covered. Stop moving, and it stops on the frame it was on
— no drift, no shuffling in place. This is the mode that makes `walk` and `run` feel attached to the
ground.

### Per-clip cadence

| Clip | Mode | Parameter | Play mode |
| --- | --- | --- | --- |
| `idle` | FIXED | 0.11 | LOOP |
| `idle_fidget` | FIXED | 0.07 | NORMAL (one-shot) |
| `walk` | DISTANCE_PHASED | stride 1.1 units | LOOP |
| `run` | DISTANCE_PHASED | stride 1.6 units | LOOP |
| `skid` | SPEED_SCALED | base 0.05 | NORMAL, hold last |
| `slope_brace` | FIXED | 0.13 | LOOP |
| `slide` | SPEED_SCALED | base 0.09 | LOOP |
| `land_soft` | FIXED | 0.045 | NORMAL |
| `land_hard` | per-frame | `[.035, .045, .05, .05, .06, .07]` | NORMAL |
| `jump_launch` | per-frame | `[.03, .035, .045, .05]` | NORMAL |
| `bounce` | per-frame | `[.035, .04, .05, .06]` | NORMAL |
| `rise` | SPEED_SCALED | base 0.07 on `abs(vy)` | NORMAL, hold last |
| `apex` | FIXED | 0.08 | LOOP_PINGPONG |
| `fall` | FIXED | 0.09 | LOOP |
| `fall_fast` | SPEED_SCALED | base 0.05 | LOOP |
| `wall_slide` | SPEED_SCALED | base 0.1 | LOOP |

A global clamp of `[0.035, 0.20]` seconds per frame applies after every calculation, so a very fast
player never strobes and a nearly-stopped one never freezes mid-clip in a mode that should not freeze.

The three per-frame rows are why `AnimationClip` cannot be libGDX's `Animation` (problem 9). It is a
small class: a `TextureRegion[]`, a `float[] frameDurations`, a play mode, and a cadence rule. Uniform
clips get a `float[]` filled with one repeated value, so there is one code path.

### Clock policy on clip change

Each clip owns its own clock, and switching clips **restarts** it — except between `walk` and `run`,
which **phase-lock**: the incoming clip inherits the outgoing clip's normalised phase so the foot that
was forward stays forward. Without that, every speed threshold crossing is a visible stumble.

---

## Part 4 — The procedural pose layer

This is where the bounciness actually lives. Four continuous values, integrated every frame, applied to
one `batch.draw` call.

### Squash and stretch — a critically damped spring

```
squash    += squashVel * delta;
squashVel += (-STIFFNESS * squash - DAMPING * squashVel) * delta;
```

with `STIFFNESS ≈ 220f` and `DAMPING ≈ 2 * sqrt(STIFFNESS) * 0.55f` — deliberately *under*-damped, so
it overshoots once. That single overshoot is most of the perceived bounciness.

Impulses are applied on events, proportional to the force involved:

- **Landing:** `squash -= LAND_GAIN * min(impactSpeed, MAX_IMPACT)` — negative is compressed.
- **Jump / bounce:** `squash += LAUNCH_GAIN * launchSpeed` — positive is elongated.

Applied as scale, roughly volume-preserving:

```
scaleY = base * (1 + squash);
scaleX = base * (1 - squash * ANISO);      // ANISO ≈ 0.65f
```

**Pivot at the feet.** The origin is the sprite's baseline point, so a compressed character stays on
the ground instead of sinking through it, and a stretched one grows upward. This is precisely what the
fixed baseline in the art set buys.

### Airborne stretch along velocity

While airborne, a separate term stretches along the velocity vector:

```
stretch = clamp(speed / STRETCH_REF, 0f, MAX_STRETCH);   // MAX_STRETCH ≈ 0.22f
```

Strictly this wants to pivot at the body centre, not the feet, since an airborne body has no ground to
sit on. The honest tradeoff: using one pivot for both keeps the renderer to a single `draw` call and a
single origin, at the cost of a slight downward drift of the visual centre during fast falls. At
`MAX_STRETCH = 0.22` that is about 3px on a 64px sprite. Worth taking; revisit if it reads badly.

### Rotation

- **Grounded:** target is `atan2(groundNormal.y, groundNormal.x) - 90°`, i.e. stand square on the
  surface. Smoothed exponentially with a ~0.08s time constant and clamped to ±50°, so the character
  never goes fully sideways on a near-vertical face and never snaps between adjacent facets.
- **Airborne:** target is a *fraction* of the velocity angle (≈0.35), so the character leans into its
  trajectory without tumbling. Smoothed toward zero on the way to the apex.
- Rotation is applied about the same feet pivot.

### Lean and micro-bob

A small shear-free lean proportional to `inputDir * speedRatio` is folded into the rotation target
while grounded (≈8° at full run), and a sub-pixel vertical bob at the locomotion phase frequency is
added to the draw position. Both are cheap and both are noticeable by their absence.

### Tuning constants

All of the above live in an `AnimationConstants` holder mirroring the existing
[`PhysicsConstants`](../../../core/src/main/java/bob/platformer/engine/physics/PhysicsConstants.java)
pattern (Lombok `@Getter @AllArgsConstructor` enum), so they are in one place and can be surfaced in
`DebuggerMenu` for live tuning. Adding animation state, squash and rotation to that menu is a
half-hour of work and will save considerably more than that during tuning.

---

## Part 5 — Renderer and asset pipeline

### The draw call

One call, using the overload the code already uses — with every parameter now meaningful:

```java
batch.draw(region,
    x - originX, y - originY,
    originX, originY,
    FRAME_PX / PIXELS_PER_UNIT, FRAME_PX / PIXELS_PER_UNIT,
    scaleX * facing, scaleY,
    rotationDeg);
```

Facing is `facing = -1` folded into `scaleX` — never `region.flip(...)`, which fixes problem 7.

### Anchor arithmetic

The generator places the feet baseline 5px above the bottom of a 64×64 canvas with the body centred on
x=32. At `PIXELS_PER_UNIT = 100f` that makes the region-local origin exactly:

```
originX = 32 / 100 = 0.32
originY =  5 / 100 = 0.05
```

Draw at `x = getX() - 0.32`, `y = getY() - 0.05`, with `originX/originY` as above. The physics particle
point then sits precisely at the character's feet — which is the correct pivot for both squash and
surface rotation, and replaces the `(-0.3, 0)` fudge of problem 10.

### Scale, and the `MOVE_SPEED` problem

`PIXELS_PER_UNIT = 100f` makes a 64px frame **0.64 world units** tall — roughly double the current 0.3,
and comparable to the 1-unit platform in `Main.create()`. That is the recommendation.

It does not fully fix problem 11. At 0.64 units tall and `MOVE_SPEED = 10f`, the player still covers
~15 body-heights per second, which is fast but is at least within the range a run cycle can sell (the
reason `run` exists as a clip distinct from `walk`). Genuinely resolving it means lowering `MOVE_SPEED`
or scaling the world, which is a gameplay decision and out of scope here. Flagging it rather than
silently changing it.

### Atlas

The frames follow the existing naming convention exactly — `playerv3/<clip>/<clip>_N.png` — so
`TexturePacker` derives the region name from the subpath and the index from the `_N` suffix, the same
way `player/` and `playerv2/` already work. `findRegions("playerv3/walk/walk")` returns the eight walk
frames in order.

Two operational notes:

- **`Packer.main()` must be run by hand** to repack. It is not wired into the Gradle build —
  [`Packer`](../../../lwjgl3/src/main/java/bob/platformer/engine/lwjgl3/Packer.java) is a one-line main
  that calls `TexturePacker.process("assets/sprites", "assets/packs", "pack")`.
- Adding `playerv3` **does not disturb** the existing `player`/`playerv2` regions. Repacking may
  reshuffle pages and add one, but region names are stable, so the old clips keep working and rollback
  is a one-line change to the enum.

The existing atlas has `orig == size` and `offset: 0, 0` on every region, meaning whitespace stripping
is off. That must stay off, or the uniform-canvas guarantee is destroyed at pack time.

---

## The example art set

`assets/sprites/playerv3/` — **92 frames across 16 clips, every one 64×64**, generated procedurally to
match the existing hand-drawn style: a wobbly 2px black outline, transparent interior, two bar eyes, a
line mouth, two stick legs. See [`contact-sheet.png`](contact-sheet.png).

| | | | |
| --- | --- | --- | --- |
| `idle` 8 | `idle_fidget` 10 | `walk` 8 | `run` 8 |
| `skid` 6 | `slope_brace` 5 | `slide` 6 | `wall_slide` 6 |
| `jump_launch` 4 | `rise` 4 | `apex` 3 | `fall` 6 |
| `fall_fast` 4 | `land_soft` 4 | `land_hard` 6 | `bounce` 4 |

Three properties matter for the system above, and all three are mechanically verified rather than
assumed:

- **Uniform canvas.** All 92 frames are exactly 64×64, with at least 1px of clear margin on every side
  and no alpha touching an edge. A validator checks this over the whole set.
- **Fixed baseline.** Feet rest 5px above the bottom edge in every clip, including the airborne ones.
  Airborne poses tuck the *legs* rather than raising the *body*, so the character does not snap
  vertically on the frame it lands.
- **No baked transforms.** No frame is pre-rotated, and squash within a clip is staging (the pancake
  frame of `land_hard`) rather than force response. Everything force-driven is left to
  [Part 4](#part-4--the-procedural-pose-layer).

These are example assets, sized and posed to prove the system out — not a claim that they are final art.

---

## Staging

Each stage is independently useful and independently revertible.

1. **Fix the renderer against the existing four clips.** Uniform canvas, feet anchor, real `width`/
   `height`, facing via `scaleX`, and stop mutating atlas regions. Problems 1, 7, 10 — and the
   character stops changing size, which is the biggest single visual win available.
2. **`AnimationClip` + `AnimationPlayer`.** Per-clip clocks, per-frame durations, play modes. Replaces
   `Animation<TextureRegion>` behind the existing `AnimationSource` seam. Problems 2, 3, 9.
3. **`PlayerMotionState` + `AnimationStateSelector` + the 16 clips.** The state machine and the new
   enum. Problem 6.
4. **Cadence modes.** Distance-phasing and speed-scaling on top of stage 2. Problem 3 properly.
5. **`ProceduralPose`.** Spring squash, velocity stretch, surface rotation, lean. Problems 4, 5.
   This is the stage that delivers the actual brief and it depends on nothing but stage 1.
6. **`impactSpeed` in `ParticleTable`.** Upgrades landing from a threshold guess to a real measurement.
   Deliberately last: stages 3 and 5 work with the fallback estimate, just less precisely.

Stages 1 and 5 alone would get most of the requested feel. Stages 2–4 are what make it hold up.

---

## Settled decisions

These were the five questions this proposal left open. All are now decided.

**`PIXELS_PER_UNIT` is `100f`.** A 64px frame is 0.64 world units, roughly doubling the character's
current on-screen size and making it proportionate to the 1-unit platform in `Main`. This does not by
itself resolve problem 11 — at `MOVE_SPEED = 10f` the character still crosses about fifteen of its own
body-heights per second. That residue is a gameplay question about `MOVE_SPEED`, `JUMP_SPEED` and the
`ExtendViewport(12, 8)` framing, not an animation one, and stays out of scope here.

**`impactSpeed` is a `ParticleTable` column.** Written by `PhysicsSystem` as
`abs(relativeVelocity · normal)` on each resolved hit and cleared at the start of each step, taken from
the `hit.relativeVx/relativeVy` that `SurfaceResponse` already receives and currently discards. Exact
where the `Player`-side delta estimate is wrong on multi-collision steps, and immediately reusable for
impact particles, sound and screen shake. Sequenced last, in stage 6 — stages 3 and 5 run on the
estimate in the meantime, just less precisely.

**`AnimationStateSelector` is its own object.** `Player` is already a large singleton; keeping
selection outside it means the whole state machine is testable against plain `PlayerMotionState`
values with no GL context and no physics step. The cost is one more collaborator to construct and
thread through `createForTesting`, which is the same shape as the existing `AnimationSource` seam.

**`bounce` outranks `land_soft` / `land_hard`.** A fast contact satisfies both conditions on the same
frame, and they read as opposite poses: `land_*` compresses and settles, `bounce` compresses and
overshoots past rest height. The bounce reading is the correct one — the character is already moving
back up. `Player.updateGroundContact` agrees: it declines to set `groundNormal` when
`abs(v · normal) > MAX_SLIDE_NORMAL_SPEED`, so the physics itself does not treat a fast bounce as a
landing.

**Ceiling contacts stay on `bounce`; no dedicated clip.** `gravityAlignment < 0` — a normal pointing
downward, i.e. the player struck an overhang — is reachable, and without this rule the selector would
fall through to `rise`/`fall` and draw an ordinary airborne pose. A ceiling strike always exceeds
`MAX_SLIDE_NORMAL_SPEED`, so `bounce` fires there already and its squash-overshoot reads correctly
upside-down; the procedural squash in [Part 4](#part-4--the-procedural-pose-layer) carries most of the
impact regardless. A `ceiling_bonk` clip — flattened crown, eyes shut, impact marks above the head —
remains a cheap addition if it looks flat in play.
