# P1-10 — Saved levels appear in the level list

**Stage:** 0 · **Fixes:** LE7 (#19) · **Blocks:** [part-2/06](../part-2/06-curves-csv-io.md)

## Context

[`FilesIOMenu`](../../../core/src/main/java/bob/platformer/engine/menu/levelEditor/FilesIOMenu.java)
builds one "load level" button per entry in `Gdx.files.internal("levels")`, in its **constructor**.
[`LevelSaver`](../../../core/src/main/java/bob/platformer/engine/files/LevelSaver.java) writes to
`Gdx.files.local(...)`.

Two compounding problems:

1. **Different roots.** `internal` reads from the classpath/assets directory; `local` writes relative
   to the working directory. A level saved this session is written somewhere the list never looks.
2. **Built once.** Even with matching roots, the option list is fixed at construction, so a level
   saved this session would not appear without a restart.

The net effect is that the save/load round trip only works through the hardcoded
`DEFAULT_SAVE_FILENAME` ("tmp.csv") path, and the per-level buttons only ever show levels shipped
with the build. Authoring a level and loading it back is the core editor workflow, so this blocks
anything that produces levels worth keeping — including the curve format work, which adds a **second**
file to the same directory and should not be built on a flow that half works.

## Scope

### In scope

- Reconcile the save root and the list root.
- Rebuild the level list lazily so newly saved levels appear without a restart.
- Handle a missing levels directory without throwing.

### Out of scope

- Naming a level on save. `DEFAULT_SAVE_FILENAME` stays; a save-as prompt needs text input the menu
  system does not have.
- Deleting or renaming levels from the menu.
- Changing the CSV format — [11](11-save-base-shape.md) and
  [part-2/06](../part-2/06-curves-csv-io.md) own the format.

## Definition of done

- A level saved during a session appears in the load list without restarting the application.
- Levels shipped in `assets/levels` still appear.
- With no levels directory present, the menu constructs and renders with no per-level rows and does
  not throw.
- `FilesIOMenuTest` covers: save then list contains the new name; empty/absent directory is
  survivable.
- `docs/level-format-and-io.md` states which root is authoritative and why.

## Implementation details

### Which root

`local` is the correct authority for *saved* levels — writing into the internal/assets root is not
possible in a packaged build. So:

- Save: `Gdx.files.local(LEVEL_PATH + name + SOLIDS_FILENAME)` — unchanged.
- List: the **union** of `Gdx.files.internal("levels")` (shipped levels, read-only) and
  `Gdx.files.local(LEVEL_PATH)` (authored levels), deduplicated by name with local winning.

`LevelLoader.loadLevel(String)` already resolves through `Gdx.files.local`, and
`loadLevel(FileHandle)` takes a handle directly — so listing can pass the `FileHandle` it found and
the loader does not need to care which root it came from. That is already the shape of the two
overloads; nothing there needs changing.

Note `FileHandle.list()` on an `internal` handle **returns empty in a packaged JAR** — libGDX cannot
enumerate classpath directories. It works from a Gradle run because assets are on the filesystem.
Worth a comment; not worth solving here (the fix is a generated manifest file, which is its own item
if it ever matters).

### Lazy rebuild

`AbstractMenu` holds a fixed `List<MenuOption>` with no removal. The smallest honest change is to
rebuild the per-level rows when the menu is selected:

```java
@Override
public void controls() {
    if (Gdx.input.isKeyJustPressed(Input.Keys.F3)) {
        refreshLevelOptions();
    }
    super.controls();
}
```

which needs `AbstractMenu` to expose a way to drop options — add
`protected void clearOptions()` that clears the list and resets `optionPointer` to `0`. Resetting the
pointer matters: `getPointedOption()` is `menuOptions.get(optionPointer)` with no bounds guard, so a
pointer left past the end of a shortened list throws `IndexOutOfBoundsException` straight out of
`controls()`.

Keep the two fixed rows ("Save Level", "Load Level") and rebuild only the tail, or rebuild all four
and re-add the fixed ones — the latter is simpler and the cost is irrelevant at menu-open frequency.

### Guard

```java
FileHandle dir = Gdx.files.internal("levels");
FileHandle[] entries = dir.exists() ? dir.list() : new FileHandle[0];
```

`FileHandle.list()` on a nonexistent directory returns an empty array in most libGDX backends but
throws on some; the explicit `exists()` check costs nothing and removes the backend dependence. The
headless backend used by `AcceptanceTest` is one of the ones worth not guessing about.
