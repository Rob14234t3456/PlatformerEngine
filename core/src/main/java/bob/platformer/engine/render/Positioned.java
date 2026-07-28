package bob.platformer.engine.render;

/**
 * Anything with a world-space position the render pipeline can read, without needing to know how
 * that position is stored. {@link bob.platformer.engine.objects.particles.Particle} implements this
 * by reading straight from its row in the shared particle table - the render side never touches
 * physics data directly, and physics never depends on anything render-related.
 */
public interface Positioned {

    float getX();

    float getY();

}
