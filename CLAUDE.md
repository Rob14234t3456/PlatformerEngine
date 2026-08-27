# PlatformerEngine

Java 21 / libGDX 2D platformer, generated from gdx-liftoff. Two Gradle modules: `core` holds the
engine, the game logic and every test; `lwjgl3` is the desktop launcher and holds no logic.

## Commands

Run the game:

```bash
./gradlew lwjgl3:run
```

Build and test (this also enforces the coverage floor):

```bash
./gradlew build
```

Tests only, plus the HTML coverage report at `core/build/reports/jacoco/test/html/index.html`:

```bash
./gradlew :core:test
```

The build needs JDK 21. If you see `UnsupportedClassVersionError ... class file version 61.0`, the
wrong JDK is in use - check `JAVA_HOME`, not `java -version`, and re-run. That error never means the
build script is broken. Confirm with `./gradlew --version` and read the `Launcher JVM:` line.

`BUILD SUCCESSFUL` with `test NO-SOURCE` means the module has no tests, not that tests passed. Say so
plainly rather than reporting it as green.

## Orientation

Read the docs before answering a domain question - they are current and they explain the *why*.

| Doc | Covers |
|---|---|
| [docs/README.md](docs/README.md) | Index and quick orientation |
| [docs/architecture.md](docs/architecture.md) | Module map, runtime component graph, game loop |
| [docs/physics-and-collision.md](docs/physics-and-collision.md) | The collision sweep and its invariants |
| [docs/data-model.md](docs/data-model.md) | `FloatTable`-backed particle/edge tables, the ECS join |
| [docs/menu-system.md](docs/menu-system.md) | `AbstractMenu`/`Menus`/`MenuOption`, debug and editor menus |
| [docs/level-format-and-io.md](docs/level-format-and-io.md) | The `solids.csv` format, save/load |
| [docs/code-review-report.md](docs/code-review-report.md) | Known bugs and smells, with severities |
| [docs/backlog/](docs/backlog/) | Planned work, broken into items with a fixed template |

## Testing

Every change ships with automated test coverage. That is not the same as test-first for everything -
write the test first where it does real work:

- **Fixing a bug: always write the reproducing test first.** It must fail for the reason the bug
  exists, before any production change. A bug with no red test is not a diagnosed bug.
- **Changing or adding behaviour: write the behavioural acceptance test first.** It defines what
  "done" means and stops the change drifting.
- **Everything else** - refactors, plumbing, extractions - just needs to end up covered. Lead with
  the code if that is the clearer path.

A coverage floor is enforced by the build (`jacocoTestCoverageVerification`, wired into `check`):
90% line, 85% branch over `core`, with `Main` excluded because it is the render loop. If it fails,
add the missing tests. Do not lower the threshold or widen the exclusion list to get a green build -
if you believe the threshold is genuinely wrong, say so and leave it to the user.

**Never claim a fix without naming the test that went from red to green.** If no test changed state,
the bug is not fixed - report that instead.

**Never edit an existing test to make a refactor pass.** A refactor is behaviour-preserving by
definition, so the existing tests are the only evidence it worked. If one fails, explain why it
fails; do not adjust it.

## Working style

- **Investigate before editing.** When handed a bug or a symptom, diagnose it and pin it with a test
  first. Do not start editing production code on a theory.
- **Ask when a design choice is genuinely open** rather than picking silently. Where a behaviour is
  arguable, a debug toggle in the F1 menu is often the right answer.
- **No unjustified tolerances.** An epsilon usually hides a design error. Any tolerance needs a
  written reason tied to a real precision bound.
- **One source of truth.** A particle's position and velocity live in the tables. Mirroring engine
  state onto an object is the smell that drove the data-model refactor - do not reintroduce it.
- **Do not optimise speculatively.** The one standing exception is the physics hot path, which has
  hard rules - see [core/CLAUDE.md](core/CLAUDE.md).
- **Documentation changes in the same commit as the behaviour it describes.** See
  [docs/CLAUDE.md](docs/CLAUDE.md).

## Comments

Do not add explanatory inline comments or Javadoc unless asked, or unless an approved plan calls for
them. No TODO/FIXME notes. Leave existing comments alone unless a change makes them wrong, in which
case update or delete them. Load-bearing comments - annotations, license headers, suppression
pragmas - are fine. If code genuinely needs a comment to be understood, say so rather than adding it.

Note that the existing `core` sources are comparatively heavily commented, and those comments carry
real design rationale. That is not licence to add more.

## Commits

Work happens on a `claude/<topic>` branch, and lands on `master` as a squash merge with a bullet-list
body and a `Co-authored-by:` trailer. Code and its documentation go in the **same** commit. Never
push or open a PR without explicit confirmation.

The `gh` CLI is not installed. Anything needing it - PR creation, branch protection, repo settings -
has to be done by the user in the GitHub web UI; give them the steps rather than attempting it.
