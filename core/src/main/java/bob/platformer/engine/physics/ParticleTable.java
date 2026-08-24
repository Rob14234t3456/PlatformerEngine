package bob.platformer.engine.physics;

import bob.platformer.engine.physics.store.FloatBufferAllocator;
import bob.platformer.engine.physics.store.FloatTable;
import com.badlogic.gdx.utils.IntArray;

/**
 * The particle data table: one row per particle, columns {@code X, Y, VX, VY, RADIUS, BOUNCE,
 * IMPACT_SPEED}.
 *
 * <p>Alongside the float columns, each row has a parallel contact identity: {@code
 * contactOwnerEntity} and {@code contactIndexInBlock}, both {@code -1} if the particle is airborne.
 * This is {@code (ownerEntity, indexWithinBlock)} rather than an absolute {@link EdgeTable} row
 * because an absolute row is invalidated by {@code PhysicsWorld.rebuildAllEdges}, which clears and
 * re-appends every solid's edges on any topology change; {@code indexInBlock} stays valid because it
 * is a solid's own edge order, which a rebuild preserves. See {@code
 * PhysicsWorld#resolveContactEdgeRow} for how this pair is resolved back to an absolute row. This is
 * per-row (per-particle) state, unlike the {@code static Solid onSolid} it replaces (see
 * docs/code-review-report.md #5) - two particles now have entirely independent contact state.
 *
 * <p>{@code RADIUS} is written as {@code 0} for every particle and is not yet read by the collision
 * sweep (which still treats every particle as a single point/origin, matching the engine's current
 * behaviour); it exists as the reserved hook for a future circle-based collision model.
 */
public class ParticleTable {

    public static final int COL_X = 0;
    public static final int COL_Y = 1;
    public static final int COL_VX = 2;
    public static final int COL_VY = 3;
    public static final int COL_RADIUS = 4;
    public static final int COL_BOUNCE = 5;
    public static final int COL_IMPACT_SPEED = 6;
    public static final int STRIDE = 7;

    private static final int NO_CONTACT = -1;

    private final FloatTable table;
    private final IntArray contactOwnerEntity = new IntArray();
    private final IntArray contactIndexInBlock = new IntArray();

    public ParticleTable(FloatBufferAllocator allocator) {
        this.table = new FloatTable(STRIDE, allocator);
    }

    public int addParticle() {
        int row = table.addRow();
        contactOwnerEntity.add(NO_CONTACT);
        contactIndexInBlock.add(NO_CONTACT);
        return row;
    }

    public int rowCount() {
        return table.rowCount();
    }

    public float x(int row) {
        return table.get(row, COL_X);
    }

    public float y(int row) {
        return table.get(row, COL_Y);
    }

    public void setPosition(int row, float x, float y) {
        table.set(row, COL_X, x);
        table.set(row, COL_Y, y);
    }

    public float vx(int row) {
        return table.get(row, COL_VX);
    }

    public float vy(int row) {
        return table.get(row, COL_VY);
    }

    public void setVelocity(int row, float vx, float vy) {
        table.set(row, COL_VX, vx);
        table.set(row, COL_VY, vy);
    }

    public float radius(int row) {
        return table.get(row, COL_RADIUS);
    }

    public void setRadius(int row, float radius) {
        table.set(row, COL_RADIUS, radius);
    }

    public float bounce(int row) {
        return table.get(row, COL_BOUNCE);
    }

    public void setBounce(int row, float bounce) {
        table.set(row, COL_BOUNCE, bounce);
    }

    public float impactSpeed(int row) {
        return table.get(row, COL_IMPACT_SPEED);
    }

    public void setImpactSpeed(int row, float impactSpeed) {
        table.set(row, COL_IMPACT_SPEED, impactSpeed);
    }

    public int contactOwnerEntity(int row) {
        return contactOwnerEntity.get(row);
    }

    public int contactIndexInBlock(int row) {
        return contactIndexInBlock.get(row);
    }

    public void setContact(int row, int ownerEntity, int indexInBlock) {
        contactOwnerEntity.set(row, ownerEntity);
        contactIndexInBlock.set(row, indexInBlock);
    }

    public void clearContact(int row) {
        contactOwnerEntity.set(row, NO_CONTACT);
        contactIndexInBlock.set(row, NO_CONTACT);
    }

    public void clear() {
        table.clear();
        contactOwnerEntity.clear();
        contactIndexInBlock.clear();
    }

}
