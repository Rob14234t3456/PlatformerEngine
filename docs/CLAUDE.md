# docs

A commit that changes documented behaviour updates the matching file under `docs/` in the same
commit. Documentation is part of the change, not a follow-up.

Afterwards check for staleness and say what you checked: the doc for the area you touched, the tables
and mermaid diagrams in [architecture.md](architecture.md), and any backlog item that just became
done or impossible.

## House formats

Match the file you are editing.

**Reference docs** (`physics-and-collision.md`, `data-model.md`, ...) - `#` title; prose explaining
*why* the design is the way it is; mermaid `graph LR` with a `subgraph` per module and labelled
edges; relative links into the source.

**Proposals** (`ideas/<topic>/proposal.md`) - `#` title; a status blockquote giving
`**Status: proposal / not implemented.**` then "Decisions taken" and "Left open"; `## Contents`
anchor list; `---` between sections; `## Motivation`; `## Decisions` with `###` sub-decisions that
argue the trade-off and price the cost honestly rather than selling the idea.

**Backlog items** (`backlog/part-N/NN-slug.md`) - `# P<N>-<NN> — <title>`; `**Stage:**`,
`**Fixes:**`, `**Blocks:**`; `## Context`; `## Scope` with `### In scope` and `### Out of scope`;
`## Definition of done`; `## Implementation details`; where relevant `### Rejected alternative`.
`LE1`-`LE10` refer to the editor findings in the curve-solids proposal; `#n` refers to
[code-review-report.md](code-review-report.md).

**Review reports** - severity buckets and finding format per
[.claude/agents/rubber-duck.md](../.claude/agents/rubber-duck.md). Strike through resolved findings
and mark them `(resolved)`; never delete them, the report doubles as a history of what was wrong.
