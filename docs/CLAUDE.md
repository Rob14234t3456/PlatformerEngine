# docs

Documentation is part of the change, not a follow-up. A commit that changes documented behaviour
updates the matching file under `docs/` in the same commit.

When a change lands, check whether these went stale: the doc for the area you touched, the tables and
mermaid diagrams in [architecture.md](architecture.md), and any backlog item that just became done or
impossible. Say what you checked.

## House formats

Match the file you are editing. The established shapes:

**Reference docs** (`physics-and-collision.md`, `data-model.md`, ...) - `#` title, prose that explains
*why* the design is the way it is, mermaid `graph LR` with a `subgraph` per module and labelled edges
(`Lwjgl3Launcher -->|"new Main()"| Main`), and relative links into the source.

**Proposals** (`ideas/<topic>/proposal.md`) - `#` title, then a status blockquote giving
`**Status: proposal / not implemented.**` followed by "Decisions taken" and "Left open" lines; then a
`## Contents` anchor list, `---` between sections, `## Motivation`, and `## Decisions` with `###`
sub-decisions. Sub-decisions argue the trade-off and price the cost honestly rather than selling the
idea.

**Backlog items** (`backlog/part-N/NN-slug.md`) - `# P<N>-<NN> — <title>`, then `**Stage:**`,
`**Fixes:**`, `**Blocks:**`, then `## Context`, `## Scope` (with `### In scope` and
`### Out of scope`), `## Definition of done`, `## Implementation details`, and where relevant
`### Rejected alternative`. `LE1`-`LE10` refer to the editor findings in the curve-solids proposal;
`#n` refers to [code-review-report.md](code-review-report.md).

**Review reports** - see [.claude/agents/rubber-duck.md](../.claude/agents/rubber-duck.md) for the
severity buckets and finding format. Resolved findings are struck through and marked `(resolved)`,
never deleted - the report doubles as a history of what was wrong.
