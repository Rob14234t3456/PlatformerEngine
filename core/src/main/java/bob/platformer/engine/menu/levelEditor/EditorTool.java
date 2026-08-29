package bob.platformer.engine.menu.levelEditor;

/**
 * The level editor's active tool. Editor UI vocabulary rather than engine vocabulary - nothing
 * outside {@link EditorMenu} should be branching on this.
 */
public enum EditorTool {

    NONE        ("None"),
    POLYGON     ("Polygon"),
    DELETE      ("Delete"),
    ZONE        ("Zone");

    private final String displayName;

    EditorTool(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public EditorTool next() {

        return values()[(ordinal() + 1) % values().length];
    }

}
