package bob.platformer.engine.physics.store;

import java.nio.FloatBuffer;

/**
 * A flat, row-major table of fixed-width float rows backed by a single {@link FloatBuffer}.
 *
 * <p>This is the core storage primitive for the data-driven physics model: all particle data and
 * all (flattened) solid-edge data live in tables like this one, rather than as fields scattered
 * across a graph of objects. One row index is one entity's slice of data; there is no per-row
 * object, and no allocation happens as part of reading or writing a row.
 *
 * <p>All access is by absolute index ({@code row * stride + column}) via {@link FloatBuffer}'s
 * absolute {@code get(int)}/{@code put(int, float)}. The table never calls {@code position()},
 * {@code flip()}, or any of {@code FloatBuffer}'s relative/cursor-based methods, so it carries no
 * cursor state of its own and callers can't observe or corrupt one.
 */
public class FloatTable {

    private static final int DEFAULT_INITIAL_ROWS = 16;

    private final int stride;
    private final FloatBufferAllocator allocator;

    private FloatBuffer data;
    private int capacityRows;
    private int rowCount;

    public FloatTable(int stride, FloatBufferAllocator allocator) {
        this(stride, allocator, DEFAULT_INITIAL_ROWS);
    }

    public FloatTable(int stride, FloatBufferAllocator allocator, int initialRowCapacity) {
        if (stride <= 0) {
            throw new IllegalArgumentException("stride must be positive, was " + stride);
        }
        this.stride = stride;
        this.allocator = allocator;
        this.capacityRows = Math.max(1, initialRowCapacity);
        this.data = allocator.allocate(capacityRows * stride);
        this.rowCount = 0;
    }

    public int stride() {
        return stride;
    }

    public int rowCount() {
        return rowCount;
    }

    /**
     * Appends a new zero-initialized row, growing the backing buffer (by doubling) if necessary,
     * and returns its row index.
     */
    public int addRow() {
        if (rowCount == capacityRows) {
            grow();
        }
        int row = rowCount;
        rowCount++;
        for (int col = 0; col < stride; col++) {
            data.put(row * stride + col, 0f);
        }
        return row;
    }

    public float get(int row, int col) {
        checkRow(row);
        checkCol(col);
        return data.get(row * stride + col);
    }

    public void set(int row, int col, float value) {
        checkRow(row);
        checkCol(col);
        data.put(row * stride + col, value);
    }

    /** Overwrites an entire row in one call. {@code values.length} must equal {@link #stride()}. */
    public void setRow(int row, float... values) {
        checkRow(row);
        if (values.length != stride) {
            throw new IllegalArgumentException(
                "expected " + stride + " values, got " + values.length);
        }
        int base = row * stride;
        for (int col = 0; col < stride; col++) {
            data.put(base + col, values[col]);
        }
    }

    /** Empties the table (rowCount = 0) without releasing or reallocating the backing buffer. */
    public void clear() {
        rowCount = 0;
    }

    /** A read-only view over the live rows (0..rowCount*stride), for GPU upload or debug dumps. */
    public FloatBuffer asReadOnlyBuffer() {
        FloatBuffer view = data.asReadOnlyBuffer();
        view.limit(rowCount * stride);
        view.rewind();
        return view;
    }

    private void grow() {
        int newCapacityRows = capacityRows * 2;
        FloatBuffer newData = allocator.allocate(newCapacityRows * stride);
        for (int i = 0; i < capacityRows * stride; i++) {
            newData.put(i, data.get(i));
        }
        this.data = newData;
        this.capacityRows = newCapacityRows;
    }

    private void checkRow(int row) {
        if (row < 0 || row >= rowCount) {
            throw new IndexOutOfBoundsException("row " + row + " out of bounds for rowCount " + rowCount);
        }
    }

    private void checkCol(int col) {
        if (col < 0 || col >= stride) {
            throw new IndexOutOfBoundsException("column " + col + " out of bounds for stride " + stride);
        }
    }

}
