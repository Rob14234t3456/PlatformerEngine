# PlatformerEngine

Java 21 / libGDX 2D platformer from gdx-liftoff. `core` holds the engine, the game logic and every
test; `lwjgl3` is the desktop launcher and holds no logic.

## Commands

| Task | Command |
|---|---|
| Run the game | `./gradlew lwjgl3:run` |
| Build, test, enforce the coverage floor | `./gradlew build` |
| Tests and coverage report only | `./gradlew :core:check` |
| Tests only | `./gradlew :core:test` |

Any run that reaches `check` prints a line/branch coverage summary and the path to the HTML report
(`core/build/reports/jacoco/test/html/index.html`); XML for tooling sits beside it.

`UnsupportedClassVersionError ... class file version 61.0` means the wrong JDK, never a broken build
script - check `JAVA_HOME`, not `java -version`. `BUILD SUCCESSFUL` with `test NO-SOURCE` means the
module has no tests; report that, not a green build.

## Where to look

Read the doc before answering a domain question. They are current and they explain the *why*.

| Doc | Covers |
|---|---|
| [docs/architecture.md](docs/architecture.md) | Module map, runtime component graph, game loop |
| [docs/physics-and-collision.md](docs/physics-and-collision.md) | The collision sweep and its invariants |
| [docs/data-model.md](docs/data-model.md) | `FloatTable`-backed particle/edge tables, the ECS join |
| [docs/menu-system.md](docs/menu-system.md) | `AbstractMenu`/`Menus`/`MenuOption`, debug and editor menus |
| [docs/level-format-and-io.md](docs/level-format-and-io.md) | The `solids.csv` format, save/load |
| [docs/code-review-report.md](docs/code-review-report.md) | Known bugs and smells, with severities |
| [docs/backlog/](docs/backlog/) | Planned work, one item per file |

Engine invariants: [core/CLAUDE.md](core/CLAUDE.md). Test conventions:
[core/src/test/java/CLAUDE.md](core/src/test/java/CLAUDE.md). Doc formats:
[docs/CLAUDE.md](docs/CLAUDE.md).

## Testing

Every change ships with test coverage. Write the test first only where it does real work:

- **Bug fix:** reproducing test first, failing for the reason the bug exists, before any production
  change. A bug with no red test is not a diagnosed bug.
- **Behaviour change:** behavioural acceptance test first. It defines "done".
- **Refactor, plumbing, extraction:** lead with the code; it only has to end up covered.

The build enforces 90% line and 85% branch over `core` (`jacocoTestCoverageVerification`, wired into
`check`), excluding `Main` as the render loop. On failure add the missing tests. Never lower the
threshold or widen the exclusions - if you believe the threshold is wrong, say so and leave it.

Never claim a fix without naming the test that went red to green; if no test changed state, report
the bug as not fixed. Never edit an existing test to make a refactor pass - a refactor is
behaviour-preserving, so the existing tests are the only evidence it worked. Explain the failure.

## Working style

- Diagnose and pin a symptom with a test before editing production code.
- Ask when a design choice is genuinely open. For arguable behaviour, a debug toggle in the F1 menu
  is often the right answer.
- No unjustified tolerances. An epsilon usually hides a design error; any tolerance needs a written
  reason tied to a real precision bound.
- One source of truth. Position and velocity live in the tables; mirroring engine state onto an
  object is the smell that drove the data-model refactor.
- Do not optimise speculatively. The physics hot path is the one exception - see
  [core/CLAUDE.md](core/CLAUDE.md).

## Comments

Add no explanatory inline comments or Javadoc unless asked or unless an approved plan calls for them.
No TODO/FIXME. Leave existing comments alone unless a change makes one wrong, then update or delete
it. Load-bearing comments - annotations, license headers, suppression pragmas - are fine. If code
genuinely needs a comment to be understood, say so rather than adding it. The existing `core` sources
are heavily commented and those comments carry design rationale; that is not licence to add more.

## Commits

Work on a `claude/<topic>` branch; land on `master` as a squash merge with a bullet-list body and a
`Co-authored-by:` trailer. Code and its documentation go in the same commit. Never push or open a PR
without explicit confirmation. The `gh` CLI is not installed - give the user web-UI steps rather than
attempting anything that needs it.
