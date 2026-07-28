package bob.platformer.engine.physics.store;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Allocates the backing {@link FloatBuffer} for a {@link FloatTable}. This is the single seam
 * through which a table's storage flavour is chosen - nothing else in the physics data model
 * names heap vs. direct memory.
 *
 * <p>{@link #HEAP} is the default: everything in the physics tables is consumed on the CPU (the
 * collision sweep, level save/load, debug draw), so a heap-backed {@code FloatBuffer} - cheaper
 * per-element access under the JIT, no off-heap lifecycle to manage - is the right choice today.
 * {@link #DIRECT_NATIVE} exists so a table can be switched to off-heap, native-order storage
 * later without changing any calling code, e.g. if edge/particle data is ever uploaded to the GPU
 * for batched rendering or a compute-shader collision pass.
 */
@FunctionalInterface
public interface FloatBufferAllocator {

    FloatBuffer allocate(int floats);

    FloatBufferAllocator HEAP = FloatBuffer::allocate;

    FloatBufferAllocator DIRECT_NATIVE = floats ->
        ByteBuffer.allocateDirect(floats * Float.BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer();

}
