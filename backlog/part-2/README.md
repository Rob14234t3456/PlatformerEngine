# Part 2 — Curve physics

Covers proposal [stage 2](../../docs/ideas/curve-solids/proposal.md#staging) (authoring, format and
validation, with curves flattened into `EdgeTable` and **zero new physics code**) and
[stage 3](../../docs/ideas/curve-solids/proposal.md#part-2--curve-physics) (the exact sweep and
parameter-space contact — the actual mechanic).

The split matters. Stage 2 is the bulk of the calendar time and carries almost no physics risk: by
the end of it a `CurveSolid` can be drawn, saved, loaded, validated, and collided with — via
tessellation, on the existing `EdgeTable` sweep. Stage 3 then replaces the *how* on geometry that is
already known-good, with stage 2's tessellation surviving permanently as debug-draw and as a
differential test oracle.

| # | Item | Stage | Depends on |
|---|---|---|---|
| [01](01-trajectory-fraction.md) | Real time-of-impact fraction | 2 | — |
| [02](02-cubic-primitives.md) | `CubicSegment` + cubic root solver | 2 | — |
| [03](03-curve-solid.md) | `CurveSolid` authoring object | 2 | 02 |
| [04](04-curve-validator.md) | Invariant validator C1–C6 | 2 | 03, [part-1/07](../part-1/07-winding-indicator.md) |
| [05](05-pen-tool.md) | Pen tool | 2 | 03, 04, [part-1/05](../part-1/05-delete-tool.md) |
| [06](06-curves-csv-io.md) | `curves.csv` save/load | 2 | 03, 04, [part-1/10](../part-1/10-level-list-refresh.md), [part-1/11](../part-1/11-save-base-shape.md) |
| [07](07-tessellation.md) | Flatten curves into `EdgeTable` | 2 | 03 |
| [08](08-curve-table-and-bake.md) | `CurveTable` + the bake seam | 3 | 04, 07, [part-1/01](../part-1/01-contact-identity.md) |
| [09](09-curve-sweep.md) | Trajectory ∩ curve in `PhysicsSystem` | 3 | 01, 02, 08 |
| [10](10-contact-advection.md) | Parameter-space contact + detachment | 3 | 09 |
| [11](11-broad-phase.md) | Convex-hull AABB reject | 3 | 08 (optional) |

## The one decision still open inside this part

Whether `CurveTable` stores **cubics or baked quadratics**. See
[the bake seam](../../docs/ideas/curve-solids/proposal.md#the-bake-seam-authoring-degree--table-degree).
Authoring is cubic either way and is settled; the table degree is decided in
[08](08-curve-table-and-bake.md), and every item before it is written to be degree-agnostic. The
recommendation is quadratics, on the strength of the
[degree table](../../docs/ideas/curve-solids/proposal.md#circle-versus-curve-the-degree-question).

## Landing order

01 and 02 are independent of everything and can start immediately, in parallel with Part 1.
03 → 04 → 05/06/07 fan out. 08 is the gate into stage 3; nothing after it should start before the
table-degree decision is made.
