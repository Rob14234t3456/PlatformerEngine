# core tests

Tests live in the package matching the code under test. Testing *policy* - what to write first, the
coverage floor - is in the root [CLAUDE.md](../../../../CLAUDE.md).

- **Anything touching global registries extends `testsupport.AcceptanceTest`**, which resets
  `Solids`, `PhysicsWorld`, `Menus` and `Player`, mocks `Gdx.input`, and re-roots `Gdx.files.local()`
  at a JUnit `@TempDir`. The singleton surface is wide - `getInstance()` appears in `Main`,
  `DebuggerMenu`, `EditorMenu`, `FilesIOMenu`, `Particle`, `Player`, `Solids` and `PhysicsWorld` -
  and leaked state surfaces as order-dependent failures. **When you add a static or singleton, reset
  it in `resetSharedState()` in the same change.**
- `test.workingDir` is redirected to `build/testRun` in `core/build.gradle` so level-saving tests do
  not write into the developer's `assets/`. Do not remove it.
- Package-private classes and methods; no `public`.
- Static imports: AssertJ `assertThat`, `within`, `assertThatCode`, `assertThatThrownBy`; Mockito
  `mock`, `when`, `verify`, `never`.
- Sentence-style method names. An older `method_doesThing_notOtherThing` style survives in places; do
  not extend it.
- Float comparisons use `within(...)` against a `private static final float DELTA` or `TOLERANCE`.
- No `@DisplayName`, no `@Nested`.
- Test doubles live in `testsupport`.
- `HeadlessApplication` is available for anything needing a real `Gdx` lifecycle.
