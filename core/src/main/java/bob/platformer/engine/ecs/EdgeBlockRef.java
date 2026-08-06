package bob.platformer.engine.ecs;

/**
 * Component: this entity's contiguous block of rows in the shared {@code EdgeTable} - the flattened
 * edges of one {@code Solid}, {@code [start, start + count)}.
 */
public class EdgeBlockRef {

    public int start;
    public int count;

    public EdgeBlockRef(int start, int count) {
        this.start = start;
        this.count = count;
    }

}
