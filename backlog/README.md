# Backlog — `CurveSolid` and level-editor groundwork

Work breakdown for [docs/ideas/curve-solids/proposal.md](../docs/ideas/curve-solids/proposal.md).
Each file below is one independently deliverable, independently reviewable piece of work with its own
context, scope, definition of done, and implementation notes.

Folders map onto the proposal's three parts. The proposal's **stages** cut across them slightly, so
each item states its stage explicitly.

| Folder | Proposal section | Status |
|---|---|---|
| [part-1/](part-1/) | [Part 1 — Level editor groundwork](../docs/ideas/curve-solids/proposal.md#part-1--level-editor-groundwork) | Approved — stages 0 and 1 |
| [part-2/](part-2/) | [Part 2 — Curve physics](../docs/ideas/curve-solids/proposal.md#part-2--curve-physics) | Approved — stages 2 and 3 |
| [part-3/](part-3/) | [Part 3 — Moving curve solids](../docs/ideas/curve-solids/proposal.md#part-3--moving-curve-solids-approval-open) | **Approval open** — do not start without a decision |

## Dependency order

```mermaid
flowchart TD
    subgraph P1["part-1 — editor"]
        A["01 contact identity"]
        B["02 solid lifecycle"]
        C["03 destroySolid"]
        D["04 tool modes"]
        E["05 delete tool"]
        F["06 rubber-band preview"]
        G["07 winding"]
        H["08 discard"]
        I["09 menu status line"]
        J["10 level list"]
        K["11 save base shape"]
    end
    subgraph P2["part-2 — curves"]
        L["01 trajectory fraction"]
        M["02 cubic primitives"]
        N["03 CurveSolid"]
        O["04 validator"]
        P["05 pen tool"]
        Q["06 curves.csv"]
        R["07 tessellation"]
        S["08 CurveTable + bake"]
        T["09 curve sweep"]
        U["10 contact advection"]
        V["11 broad phase"]
    end
    A --> C
    B --> C
    C --> E
    D --> E
    D --> F
    D --> G
    D --> H
    I --> E
    M --> N --> O --> P
    N --> R
    R --> Q
    A --> S
    L --> T
    S --> T --> U
    O --> S
    P1 --> P2
```

## Conventions for every item

- **Tests.** New behaviour is pinned by a test in the matching package under
  `core/src/test/java`. Anything touching global registries extends
  [`testsupport.AcceptanceTest`](../core/src/test/java/testsupport/AcceptanceTest.java), which resets
  `Solids`, `PhysicsWorld`, `Menus`, `Player` and mocks `Gdx.input` before each test.
- **Hot path.** Nothing new gets added to `PhysicsSystem.step` that allocates per edge, and no
  validation runs per frame. See
  [Where validation runs](../docs/ideas/curve-solids/proposal.md#where-validation-runs).
- **Docs.** An item that changes documented behaviour updates the matching file under `docs/`
  in the same change. `docs/README.md`'s `ideas/` row currently points at the pre-move path
  `ideas/curve-solids.md` and should be corrected to `ideas/curve-solids/proposal.md` by whoever
  picks up the first item.
- **Bug references.** `LE1`–`LE10` are the editor findings in
  [Existing editor bugs](../docs/ideas/curve-solids/proposal.md#existing-editor-bugs). `#n` refers to
  [docs/code-review-report.md](../docs/code-review-report.md).
