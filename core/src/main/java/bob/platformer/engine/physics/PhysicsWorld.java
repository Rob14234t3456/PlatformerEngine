package bob.platformer.engine.physics;

import bob.platformer.engine.ecs.EdgeBlockRef;
import bob.platformer.engine.ecs.World;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.physics.store.FloatBufferAllocator;
import com.badlogic.gdx.math.Vector2;
import util.geometry.Line2;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Owns the physics data model: the ECS {@link World}, the shared {@link ParticleTable}, and the
 * shared {@link EdgeTable} that every {@code Solid} is flattened into for collision.
 *
 * <p>{@link #syncSolids(List)} is the flattening step - it keeps the edge table in agreement with
 * the current, ordered list of {@code Solid}s (as returned by {@code Solids.getSolids()}):
 *
 * <ul>
 *   <li><b>Topology changed</b> (any solid's vertex count changed, or a solid was created/removed
 *   since the last sync) - full rebuild: the edge table is cleared and every solid's edges are
 *   appended in list order, recording each solid's contiguous {@code [start, start+count)} block as
 *   an {@link EdgeBlockRef} component on its entity.</li>
 *   <li><b>Otherwise</b> - only solids whose position actually moved this frame have their existing
 *   block rewritten in place. No rows are added or removed, so no other solid's block needs to
 *   shift.</li>
 * </ul>
 *
 * <p>Either way, this keeps the per-frame collision sweep itself ({@code PhysicsSystem.step}) from
 * ever touching {@code Solid.getShape()} - it only reads {@link EdgeTable} rows.
 */
public final class PhysicsWorld {

    private static final PhysicsWorld INSTANCE = new PhysicsWorld();

    public static PhysicsWorld getInstance() {
        return INSTANCE;
    }

    private final World world = new World();
    private final ParticleTable particles = new ParticleTable(FloatBufferAllocator.HEAP);
    private final EdgeTable edges = new EdgeTable(FloatBufferAllocator.HEAP);

    private final Map<Integer, Vector2> lastSyncedPosition = new HashMap<>();
    private final Map<Integer, Vector2> lastSyncedVelocity = new HashMap<>();
    private boolean topologyDirty = true;

    private PhysicsWorld() {
    }

    public World world() {
        return world;
    }

    public ParticleTable particles() {
        return particles;
    }

    public EdgeTable edges() {
        return edges;
    }

    /**
     * Forces a full edge-table rebuild on the next {@link #syncSolids(List)} call.
     */
    public void markTopologyDirty() {
        topologyDirty = true;
    }

    /**
     * Drops a destroyed solid's remembered sync position, so a recycled entity id cannot inherit it.
     */
    public void forgetSolid(int entity) {
        lastSyncedPosition.remove(entity);
        lastSyncedVelocity.remove(entity);
    }

    /** Test-visible only: whether {@code entity} has a remembered sync position. */
    public boolean hasRememberedPosition(int entity) {
        return lastSyncedPosition.containsKey(entity);
    }

    /**
     * Steps every registered particle row once. Delegates to {@link PhysicsSystem#stepAll}.
     */
    public void step(float delta) {
        PhysicsSystem.stepAll(this, delta);
    }

    /**
     * Absolute EdgeTable row for a particle's contact, or -1 if airborne or no longer resolvable.
     */
    public int resolveContactEdgeRow(int particleRow) {
        ParticleTable particles = particles();
        int owner = particles.contactOwnerEntity(particleRow);
        if (owner < 0) {
            return -1;
        }
        EdgeBlockRef block = world.get(owner, EdgeBlockRef.class);
        int index = particles.contactIndexInBlock(particleRow);
        if (block == null || index < 0 || index >= block.count) {
            return -1;   // owner destroyed, or its shape shrank under us
        }
        return block.start + index;
    }

    public void syncSolids(List<Solid> solids) {
        boolean topologyChanged = topologyDirty || solids.stream().anyMatch(Solid::isShapeDirty);

        if (topologyChanged) {
            rebuildAllEdges(solids);
            topologyDirty = false;
        } else {
            for (Solid solid : solids) {
                if (positionChanged(solid) || velocityChanged(solid)) {
                    rewriteBlock(solid);
                }
            }
        }
    }

    public void clear() {
        world.clear();
        particles.clear();
        edges.clear();
        lastSyncedPosition.clear();
        lastSyncedVelocity.clear();
        topologyDirty = true;
    }

    private void rebuildAllEdges(List<Solid> solids) {
        edges.clear();
        for (Solid solid : solids) {
            if (solid.getEntity() < 0) {
                // an unregistered solid has no entity to key its block or its rows' ownerEntity on;
                // writing it anyway would put an EdgeBlockRef in the component store at the -1
                // sentinel and hand every particle that hit those rows a contact owner that reads as
                // "airborne". Solids.getSolids() is built from entities carrying a SolidRef, so this
                // is unreachable for the only list the engine syncs - it guards hand-built lists.
                continue;
            }
            List<Line2> solidEdges = solid.getShape().getEdges();
            int start = edges.rowCount();
            for (Line2 edge : solidEdges) {
                edges.addEdge(edge.vector1.x, edge.vector1.y, edge.vector2.x, edge.vector2.y,
                    solid.getFriction(), solid.getVelocity().x, solid.getVelocity().y,
                    solid.getEntity());
            }
            world.set(solid.getEntity(), new EdgeBlockRef(start, solidEdges.size()));
            rememberPosition(solid);
            solid.clearShapeDirty();
        }
    }

    void rewriteBlock(Solid solid) {
        EdgeBlockRef block = world.get(solid.getEntity(), EdgeBlockRef.class);
        List<Line2> solidEdges = solid.getShape().getEdges();
        for (int i = 0; i < block.count; i++) {
            Line2 edge = solidEdges.get(i);
            edges.setEdge(block.start + i, edge.vector1.x, edge.vector1.y, edge.vector2.x, edge.vector2.y,
                solid.getFriction(), solid.getVelocity().x, solid.getVelocity().y);
        }
        rememberPosition(solid);
    }

    boolean positionChanged(Solid solid) {
        Vector2 last = lastSyncedPosition.get(solid.getEntity());
        return last == null || !last.epsilonEquals(solid.getPosition());
    }

    boolean velocityChanged(Solid solid) {
        Vector2 last = lastSyncedVelocity.get(solid.getEntity());
        return last == null || !last.epsilonEquals(solid.getVelocity());
    }

    private void rememberPosition(Solid solid) {
        lastSyncedPosition.computeIfAbsent(solid.getEntity(), id -> new Vector2()).set(solid.getPosition());
        lastSyncedVelocity.computeIfAbsent(solid.getEntity(), id -> new Vector2()).set(solid.getVelocity());
    }

}
