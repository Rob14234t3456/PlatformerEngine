# P1-09 — Menu status line, action error handling, and display width

**Stage:** 0 · **Fixes:** LE8 (#17), LE9 (#14) · **Blocks:** [05](05-delete-tool.md)

## Context

Two long-standing smells become load-bearing as soon as the editor grows tools.

**No error handling.** `MenuOption.runAction()` is `clickAction.run()` with nothing around it, and
`AbstractMenu.controls()` calls it directly from the render loop. An exception thrown by a menu action
— `LevelLoader.loadLevel` throws `RuntimeException("could not find file ...")` on a missing file
today — takes down the whole application. Meanwhile the editor has nowhere at all to say anything:
[delete](05-delete-tool.md) wants to report "nothing near the cursor",
[commit](08-discard-in-progress-solid.md) wants "need at least 3 vertices", and
[curve commit](../part-2/04-curve-validator.md) wants "this loop self-intersects".

**Hardcoded width.** `AbstractMenu.getDisplayWidth()` returns `4f` regardless of content. Adding a
tool row and a status line makes rows longer, and they will overflow the background box.

These are one item because they are the same edit to the same two files, and because a status line
with no way to be populated by a failing action is half a feature.

## Scope

### In scope

- A status line on `AbstractMenu`: set by subclasses, rendered below the options, cleared on menu
  select.
- `try`/`catch` around `runAction()` that routes the message to the status line and logs the
  stack trace, instead of propagating into the render loop.
- `getDisplayWidth()` derived from the widest rendered row.

### Out of scope

- A general notification/toast system.
- Reworking `MenuOption` into anything other than a record.
- Catching `Error` or `Throwable`. Catch `RuntimeException` — an `OutOfMemoryError` should still take
  the process down.
- Timed status expiry. Status persists until replaced or the menu is reselected; simpler, and
  nothing in Part 1 needs it to fade.

## Definition of done

- `AbstractMenu` has `protected void setStatus(String)` and renders the current status as an extra
  row when non-blank.
- A `MenuOption` whose action throws leaves the application running, shows the exception message in
  the status line, and prints the stack trace to stderr.
- The background box is wide enough for the longest row at the current font scale — no visible
  overflow with a status line like `nothing near the cursor - nothing deleted`.
- `AbstractMenuTest`: an action that throws does not propagate out of `controls()`, and the status
  reflects the message.
- `AbstractMenuTest`: `getDisplayWidth()` grows when a long option is added.
- `MenuOptionTest` unchanged in intent — `runAction()` itself still propagates; the catch belongs in
  `AbstractMenu`, so a caller that *wants* the exception still gets it.

## Implementation details

### Status

```java
private String status = "";

protected void setStatus(String status) {
    this.status = status == null ? "" : status;
}
```

Clear it in `controls()` when `Menus.selectMenu(this)` fires, so reopening a menu does not show a
message from ten minutes ago.

Render it in `drawOptions` after the option loop, at
`viewHeight - y - ((menuOptions.size() + 1) * (ROW_SPACING + ROW_HEIGHT))`, indented to `x + .1f` so
it reads as distinct from the options rather than as an unselectable option. Include it in
`getDisplayHeight()`'s row count when non-blank, or it will render outside the box — the same class
of bug as the width one.

### Error handling

In `AbstractMenu.controls()`:

```java
if (Gdx.input.isKeyJustPressed(CONTROL_SELECT)) {
    try {
        getPointedOption().runAction();
    } catch (RuntimeException e) {
        setStatus(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        e.printStackTrace();
    }
}
```

Keep `MenuOption.runAction()` itself unwrapped. The catch belongs at the UI boundary, where there is
somewhere to display it; wrapping it inside the record would swallow failures for every caller
including tests.

### Width

`AbstractMenu` does not currently hold a `BitmapFont` — it receives one in `draw`. Computing text
width needs `GlyphLayout`:

```java
private final GlyphLayout layout = new GlyphLayout();

private float getDisplayWidth(BitmapFont font) {
    float widest = 0f;
    for (MenuOption option : menuOptions) {
        layout.setText(font, option.displayText().get());
        widest = Math.max(widest, layout.width);
    }
    if (!status.isBlank()) {
        layout.setText(font, status);
        widest = Math.max(widest, layout.width);
    }
    return widest + 1f;   // .5f indent + .5f trailing pad
}
```

That changes `getDisplayWidth()`'s signature, so `drawBackground` needs the font passed through —
a mechanical change to `draw`'s internals only, since `draw` already receives it.

`GlyphLayout` is mutable and reused (that is the point of the field); it is single-threaded UI code so
that is fine, but do not make it `static`. The font scale is `.0066f` and the viewport is
`ExtendViewport(12, 8)`, so `layout.width` comes back already in world units — no conversion needed.
Keep a floor of `4f` (`Math.max(4f, ...)`) so short menus do not visibly shrink from today's
appearance.
