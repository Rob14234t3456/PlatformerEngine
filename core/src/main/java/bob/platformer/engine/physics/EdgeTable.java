package bob.platformer.engine.physics;

import bob.platformer.engine.physics.store.FloatBufferAllocator;
import bob.platformer.engine.physics.store.FloatTable;
import com.badlogic.gdx.utils.IntArray;

/**
 * The flattened solid-edge data table: one row per edge, columns
 * {@code X1, Y1, X2, Y2, FRICTION, DX, DY}.
 *
 * <p>Coordinates are stored world-space, already transformed by the owning solid's position - the
 * flattening step ({@code PhysicsWorld.syncSolids}) applies {@code Solid.position} once when it
 * writes each row, so the collision sweep never calls {@code Solid.getShape()} (which used to
 * rebuild the whole polygon, per solid, every frame - see docs/code-review-report.md #9).
 *
 * <p>{@code DX, DY} is the displacement the edge travelled during the frame that ended at those
 * stored coordinates, copied from the owning {@code Solid.velocity} (which is itself a per-frame
 * displacement, not a per-second velocity). It lets the sweep work in the edge's own frame so a
 * moving solid cannot pass through a particle - zero for a static solid, which makes the sweep
 * identical to a world-frame one.
 *
 * <p>Alongside the float columns, a parallel {@code ownerEntity} array records which ECS entity
 * each edge row belongs to, so a hit edge can be resolved back to its owning {@code Solid}.
 */
public class EdgeTable {

    public static final int COL_X1 = 0;
    public static final int COL_Y1 = 1;
    public static final int COL_X2 = 2;
    public static final int COL_Y2 = 3;
    public static final int COL_FRICTION = 4;
    public static final int COL_DX = 5;
    public static final int COL_DY = 6;
    public static final int STRIDE = 7;

    private final FloatTable table;
    private final IntArray ownerEntity = new IntArray();

    public EdgeTable(FloatBufferAllocator allocator) {
        this.table = new FloatTable(STRIDE, allocator);
    }

    public int addEdge(float x1, float y1, float x2, float y2, float friction, int ownerEntityId) {
        return addEdge(x1, y1, x2, y2, friction, 0f, 0f, ownerEntityId);
    }

    public int addEdge(float x1, float y1, float x2, float y2, float friction,
                       float dx, float dy, int ownerEntityId) {
        int row = table.addRow();
        table.setRow(row, x1, y1, x2, y2, friction, dx, dy);
        ownerEntity.add(ownerEntityId);
        return row;
    }

    public void setEdge(int row, float x1, float y1, float x2, float y2, float friction) {
        setEdge(row, x1, y1, x2, y2, friction, 0f, 0f);
    }

    public void setEdge(int row, float x1, float y1, float x2, float y2, float friction,
                        float dx, float dy) {
        table.setRow(row, x1, y1, x2, y2, friction, dx, dy);
    }

    public int rowCount() {
        return table.rowCount();
    }

    public float x1(int row) {
        return table.get(row, COL_X1);
    }

    public float y1(int row) {
        return table.get(row, COL_Y1);
    }

    public float x2(int row) {
        return table.get(row, COL_X2);
    }

    public float y2(int row) {
        return table.get(row, COL_Y2);
    }

    public float friction(int row) {
        return table.get(row, COL_FRICTION);
    }

    public float dx(int row) {
        return table.get(row, COL_DX);
    }

    public float dy(int row) {
        return table.get(row, COL_DY);
    }

    public int ownerEntity(int row) {
        return ownerEntity.get(row);
    }

    public void clear() {
        table.clear();
        ownerEntity.clear();
    }

}
