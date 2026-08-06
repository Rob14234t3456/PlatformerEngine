# Part 2 — Curve physics

Covers proposal [stage 2](../../ideas/curve-solids/proposal.md#staging) (authoring, format and
validation, with **no physics at all**) and
[stage 3](../../ideas/curve-solids/proposal.md#part-2--curve-physics) (the exact sweep and
parameter-space contact — the actual mechanic).

The split matters. Stage 2 is the bulk of the calendar time and carries almost no physics risk: by
the end of it a `CurveSolid` can be drawn, saved, loaded, validated and *seen*, with the whole
authoring stack exercised before any curve math exists. Stage 3 then makes that known-good geometry
collidable, against the exact curve.

The proposal originally staged an intermediate step — flatten curves into `EdgeTable` and collide
them as line segments, for a playable curve several items earlier. That was dropped. Those rows have
to be withdrawn again the moment [09](09-curve-sweep.md) lands, and a curve present in both tables
fails silently rather than loudly (see [07](07-tessellation.md)'s context). The cost of dropping it
is honest and worth stating: **there is no walkable curve until 08, 09 and 10 have all landed.**
That is a real stretch of calendar with nothing to playtest, bought against never standing up a
second collision representation and then having to take it down correctly.

It is also a reversible decision. The `EdgeTable` wiring is nothing's dependency, so if feel
feedback turns out to be worth more mid-way than the plan assumes, it can be spiked in and binned
without disturbing anything.

| # | Item | Stage | Depends on |
|---|---|---|---|
| [01](01-trajectory-fraction.md) | Real time-of-impact fraction | 2 | — |
| [02](02-cubic-primitives.md) | `CubicSegment` + cubic root solver | 2 | — |
| [03](03-curve-solid.md) | `CurveSolid` authoring object | 2 | 02 |
| [04](04-curve-validator.md) | Invariant validator C1–C6 | 2 | 03, [part-1/07](../part-1/07-winding-indicator.md) |
| [05](05-pen-tool.md) | Pen tool | 2 | 03, 04, [part-1/05](../part-1/05-delete-tool.md) |
| [06](06-curves-csv-io.md) | `curves.csv` save/load | 2 | 03, 04, [part-1/10](../part-1/10-level-list-refresh.md), [part-1/11](../part-1/11-save-base-shape.md) |
| [07](07-tessellation.md) | Tessellate curves for rendering | 2 | 03 |
| [08](08-curve-table-and-bake.md) | `CurveTable` + the bake seam | 3 | 04, [part-1/01](../part-1/01-contact-identity.md) |
| [09](09-curve-sweep.md) | Trajectory ∩ curve in `PhysicsSystem` | 3 | 01, 02, 07, 08 |
| [10](10-contact-advection.md) | Parameter-space contact + detachment | 3 | 09 |
| [11](11-broad-phase.md) | Convex-hull AABB reject | 3 | 08 (optional) |

## The one decision still open inside this part

Whether `CurveTable` stores **cubics or baked quadratics**. See
[the bake seam](../../ideas/curve-solids/proposal.md#the-bake-seam-authoring-degree--table-degree).
Authoring is cubic either way and is settled; the table degree is decided in
[08](08-curve-table-and-bake.md), and every item before it is written to be degree-agnostic. The
recommendation is quadratics, on the strength of the
[degree table](../../ideas/curve-solids/proposal.md#circle-versus-curve-the-degree-question).

## Landing order

01 and 02 are independent of everything and can start immediately, in parallel with Part 1.
03 → 04 → 05/06 fan out, and 07 hangs off 03 alone — it touches no physics, so it can land as soon
as there is a `CurveSolid` to draw, and getting it in early is what makes the rest of stage 2
observable. 08 is the gate into stage 3; nothing after it should start before the table-degree
decision is made.
