package bob.platformer.engine.ecs;

import bob.platformer.engine.objects.solids.Solid;

/** Component: the authoring/gameplay {@code Solid} object backing this entity. */
public class SolidRef {

    public final Solid solid;

    public SolidRef(Solid solid) {
        this.solid = solid;
    }

}
