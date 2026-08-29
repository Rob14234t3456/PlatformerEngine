package bob.platformer.engine.files;

public enum Paths {

    LEVEL_PATH("/levels/"),
    SOLIDS_FILENAME("/solids.csv"),
    PROPERTIES_FILENAME("/properties.json");

    String path;

    Paths(String path) {
        this.path = path;
    }

    public String getPath() {
        return this.path;

    }

}
