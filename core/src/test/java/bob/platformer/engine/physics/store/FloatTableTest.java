package bob.platformer.engine.physics.store;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class FloatTableTest {

    private enum Allocator {
        HEAP(FloatBufferAllocator.HEAP),
        DIRECT_NATIVE(FloatBufferAllocator.DIRECT_NATIVE);

        final FloatBufferAllocator allocator;

        Allocator(FloatBufferAllocator allocator) {
            this.allocator = allocator;
        }
    }

    @ParameterizedTest
    @EnumSource(Allocator.class)
    void addRowReturnsSequentialZeroInitializedRows(Allocator allocatorCase) {
        FloatTable table = new FloatTable(3, allocatorCase.allocator);

        int rowA = table.addRow();
        int rowB = table.addRow();

        assertThat(rowA).isEqualTo(0);
        assertThat(rowB).isEqualTo(1);
        assertThat(table.rowCount()).isEqualTo(2);
        for (int col = 0; col < 3; col++) {
            assertThat(table.get(rowA, col)).isEqualTo(0f);
            assertThat(table.get(rowB, col)).isEqualTo(0f);
        }
    }

    @ParameterizedTest
    @EnumSource(Allocator.class)
    void setAndGetAddressIndividualColumnsWithinARow(Allocator allocatorCase) {
        FloatTable table = new FloatTable(4, allocatorCase.allocator);
        int row = table.addRow();

        table.set(row, 0, 1.5f);
        table.set(row, 3, -2.5f);

        assertThat(table.get(row, 0)).isCloseTo(1.5f, within(1e-6f));
        assertThat(table.get(row, 1)).isCloseTo(0f, within(1e-6f));
        assertThat(table.get(row, 3)).isCloseTo(-2.5f, within(1e-6f));
    }

    @ParameterizedTest
    @EnumSource(Allocator.class)
    void setRowOverwritesTheWholeRowAtOnce(Allocator allocatorCase) {
        FloatTable table = new FloatTable(3, allocatorCase.allocator);
        int row = table.addRow();

        table.setRow(row, 1f, 2f, 3f);

        assertThat(table.get(row, 0)).isCloseTo(1f, within(1e-6f));
        assertThat(table.get(row, 1)).isCloseTo(2f, within(1e-6f));
        assertThat(table.get(row, 2)).isCloseTo(3f, within(1e-6f));
    }

    @ParameterizedTest
    @EnumSource(Allocator.class)
    void setRowRejectsWrongArity(Allocator allocatorCase) {
        FloatTable table = new FloatTable(3, allocatorCase.allocator);
        int row = table.addRow();

        assertThatThrownBy(() -> table.setRow(row, 1f, 2f))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @EnumSource(Allocator.class)
    void growingPastInitialCapacityPreservesExistingRowContents(Allocator allocatorCase) {
        FloatTable table = new FloatTable(2, allocatorCase.allocator, 2);

        int[] rows = new int[10];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = table.addRow();
            table.setRow(rows[i], (float) i, (float) (i * 10));
        }

        assertThat(table.rowCount()).isEqualTo(10);
        for (int i = 0; i < rows.length; i++) {
            assertThat(table.get(rows[i], 0)).isCloseTo((float) i, within(1e-6f));
            assertThat(table.get(rows[i], 1)).isCloseTo((float) (i * 10), within(1e-6f));
        }
    }

    @ParameterizedTest
    @EnumSource(Allocator.class)
    void clearResetsRowCountWithoutThrowingOnSubsequentReuse(Allocator allocatorCase) {
        FloatTable table = new FloatTable(2, allocatorCase.allocator);
        table.addRow();
        table.addRow();

        table.clear();

        assertThat(table.rowCount()).isEqualTo(0);
        int row = table.addRow();
        assertThat(row).isEqualTo(0);
        assertThat(table.get(row, 0)).isEqualTo(0f);
    }

    @ParameterizedTest
    @EnumSource(Allocator.class)
    void getAndSetRejectOutOfBoundsRowsAndColumns(Allocator allocatorCase) {
        FloatTable table = new FloatTable(2, allocatorCase.allocator);
        table.addRow();

        assertThatThrownBy(() -> table.get(1, 0)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> table.get(0, 2)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> table.set(-1, 0, 1f)).isInstanceOf(IndexOutOfBoundsException.class);
    }

    @Test
    void asReadOnlyBufferExposesOnlyLiveRowsAndRejectsWrites() {
        FloatTable table = new FloatTable(2, FloatBufferAllocator.HEAP);
        int row = table.addRow();
        table.setRow(row, 3f, 4f);
        table.addRow(); // not read back via the view below beyond its own limit check

        var view = table.asReadOnlyBuffer();

        assertThat(view.limit()).isEqualTo(table.rowCount() * table.stride());
        assertThat(view.get(0)).isCloseTo(3f, within(1e-6f));
        assertThat(view.get(1)).isCloseTo(4f, within(1e-6f));
        assertThatThrownBy(() -> view.put(0, 99f)).isInstanceOf(java.nio.ReadOnlyBufferException.class);
    }

    @Test
    void strideIsExposed() {
        FloatTable table = new FloatTable(5, FloatBufferAllocator.HEAP);

        assertThat(table.stride()).isEqualTo(5);
    }

}
