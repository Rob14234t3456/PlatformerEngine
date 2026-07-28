# Part 1 — Level editor groundwork

Covers proposal [stage 0](../../docs/ideas/curve-solids/proposal.md#staging) (fix what is broken) and
[stage 1](../../docs/ideas/curve-solids/proposal.md#the-delete-tool) (the delete tool). No curve code
lands here — the point is that by the end of Part 1 the editor is a tool you can safely author with,
and the delete/pick/highlight machinery the pen tool reuses exists.

| # | Item | Fixes | Blocks |
|---|---|---|---|
| [01](01-contact-identity.md) | Stable contact identity | LE1 | 03, 05, part-2/08 |
| [02](02-solid-lifecycle-pruning.md) | Prune `lastSyncedPosition` on destroy | LE2 | 03 |
| [03](03-destroy-solid.md) | `Solids.destroySolid` | LE6 (partly) | 05 |
| [04](04-editor-tool-modes.md) | Tool modes in `EditorMenu` | — | 05, 06, 07, 08 |
| [05](05-delete-tool.md) | Delete tool + pick/highlight | LE6 | part-2/05 |
| [06](06-rubber-band-preview.md) | In-progress edge preview | LE5 | — |
| [07](07-winding-indicator.md) | Winding readout + auto-reverse | LE4 | part-2/04 |
| [08](08-discard-in-progress-solid.md) | Right-click actually discards | LE3 | — |
| [09](09-menu-status-line.md) | Status line, error handling, width | LE8, LE9 | 05 |
| [10](10-level-list-refresh.md) | Saved levels appear in the list | LE7 | part-2/06 |
| [11](11-save-base-shape.md) | Save base shape + position | LE10 | part-2/06 |

## Suggested landing order

01 → 02 → 09 → 04 → 03 → 05, then 08, 06, 07 in any order, then 10 and 11 together.

Items 06–08 and 10–11 are genuinely independent of the delete work and can be picked up in parallel
by anyone not touching `PhysicsWorld`.
