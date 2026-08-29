# B-04 — The camera trails the player instead of leading them

**Blocks:** nothing · **Depends on:** nothing

## Context

Reported as *"seems to follow behind the player not ahead of it"*.

This one is real, separate from the confiner, and the numbers say so. At a steady run the camera
reaches a steady state where three effects compose:

| Effect | Constant | Signed contribution at full run speed |
|---|---|---|
| Look-ahead | `LOOK_AHEAD_DISTANCE = 2f` | **+2.00** ahead |
| Deadzone slack | `Deadzone.HALF_WIDTH = 1.2f` | −1.20 behind |
| Damping lag | `FOLLOW_STIFFNESS = 6f` | −1.67 behind |

The damping lag term is the interesting one. Exponential damping converges when the per-second
correction equals the player's speed, i.e. when `(target − camera) × FOLLOW_STIFFNESS = speed`. With
`Player.MOVE_SPEED = 10f` that is a standing error of 10 / 6 ≈ **1.67 world units**, and it is not
transient — it persists for the whole run.

Sum them and the camera centre sits about **0.87 units behind the player** while running flat out,
when the entire point of look-ahead was to put it ahead. Across a 14.2-unit-wide view that is enough
to be felt, and it is exactly what was reported.

There is a second, compounding problem. `LOOK_AHEAD_SPEED_REFERENCE` is 8 while `Player.MOVE_SPEED` is
10, so `speedRatio` saturates at 1 during any normal run. Look-ahead is therefore a constant +2 the
entire time the player is moving, and the "proportional in between" behaviour the original item
designed never happens at ordinary speeds.

## Scope

### In scope

- Making the camera genuinely lead the player at a sustained run.
- Re-tuning the constants that cause it. All three are candidates and they trade off against each
  other: `LOOK_AHEAD_DISTANCE`, `LOOK_AHEAD_SPEED_REFERENCE` (which should relate to `MOVE_SPEED`, not
  sit below it), and `FOLLOW_STIFFNESS` (a higher value cuts the lag but makes the camera stiffer and
  more prone to reading as jittery).
- Deciding whether look-ahead should compensate for the standing damping lag explicitly rather than
  being tuned to out-run it by luck. A lead expressed as *"the camera should settle N units ahead of a
  player running at `MOVE_SPEED`"* is a far more stable thing to tune than three interacting constants,
  and it stays correct if `MOVE_SPEED` changes later.
- Keeping the anti-seasickness property from
  [part-4/02](../camera/part-4/02-look-ahead.md): across a direction reversal, no single frame moves
  the camera more than a small threshold.

### Out of scope

- Vertical behaviour: bias, fall pan, landing settle. Untouched.
- Free look. Untouched.
- Making look-ahead depend on input direction rather than velocity — explicitly rejected in
  [part-4/02](../camera/part-4/02-look-ahead.md) and still rejected.
- The confiner ([B-02](02-confiner-pins-camera.md)). Site your test fixture well inside the legal
  camera box so the clamp cannot contaminate the result — the confiner centre (20, 12) is legal at
  every zoom.

## Definition of done

- **A failing test first.** `LookAheadLeadTest` (or similar): run a player rightwards at
  `Player.MOVE_SPEED` for long enough to reach steady state, well inside the confiner, and assert the
  camera's x is **greater** than the player's x. That must fail today, by roughly 0.87 units. Assert
  the mirrored case running left too.
- After the fix, the steady-state lead at full run speed is positive and asserted with a stated
  target, not merely "not negative".
- Look-ahead still varies with speed at speeds below a full run — pin at least one intermediate speed,
  so a fix that just saturates earlier is caught.
- The reversal-smoothness assertion from [part-4/02](../camera/part-4/02-look-ahead.md) still holds
  with the new constants.
- Frame-rate independence still holds: the same simulated time lands in the same place at 1/60 and
  1/240.
- Any constant you change is justified in your report with the arithmetic, not just "felt better" —
  you cannot see the game, so the numbers are all you have.
- The existing look-ahead tests either pass unmodified or their changed assertions are listed
  individually with the reasoning. Some of them encode the *current* tuning and may legitimately need
  to move; silently rewriting them is not acceptable.
- The whole existing suite passes unmodified otherwise.

## Implementation details

The steady-state derivation, since you will need it to write the assertions:

For exponential damping `x += (target − x) × (1 − exp(−k·dt))`, a target moving at constant speed `v`
settles at a constant error `e` where `e·k = v`, so `e = v / k`. With the deadzone in the path, the
target the damper chases is the focus point pulled back by `HALF_WIDTH`, so the camera's steady-state
offset from the player is:

```
lead = LOOK_AHEAD_DISTANCE − Deadzone.HALF_WIDTH − (MOVE_SPEED / FOLLOW_STIFFNESS)
```

Today: `2 − 1.2 − 1.667 = −0.867`. Use that expression in the test rather than a magic number, so the
test explains itself and stays honest if a constant moves.

Relevant player constants: `MOVE_SPEED = 10f`, `JUMP_SPEED = 9f`, `WIDTH = 1f`, `HEIGHT = 1f`.

Note the airborne trap when building a fixture: `Player.isGrounded()` is false unless
`updateGroundContact` has run, which happens only inside `player.controls()`, so a fixture that never
calls it is permanently airborne — and an airborne camera scales the vertical deadzone by
`RISING_DEADZONE_SCALE`/`FALLING_DEADZONE_SCALE` according to vertical velocity. Use `testsupport.Grounding.ground(player)`, and zero the velocity before grounding.

### Rejected alternative

Simply raising `LOOK_AHEAD_DISTANCE` until the sum comes out positive. It works arithmetically at full
speed but overshoots badly at low speed and on stops, because the lag term shrinks with speed while a
raised distance does not shrink with it. The lag is speed-proportional; the compensation should be too.
