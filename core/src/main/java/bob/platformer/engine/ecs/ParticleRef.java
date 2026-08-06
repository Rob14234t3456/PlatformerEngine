package bob.platformer.engine.ecs;

/** Component: this entity's row in the shared {@code ParticleTable}. */
public class ParticleRef {

    public int row;

    public ParticleRef(int row) {
        this.row = row;
    }

}
