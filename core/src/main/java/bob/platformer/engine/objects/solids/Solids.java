package bob.platformer.engine.objects.solids;

import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class Solids {
    // singleton containing all references to solids

    private static Solids INSTANCE;
    private static List<Solid> solids;

    private Solids() {
        solids = new ArrayList<>();
    }

    public static Solids getInstance() {
        if (Objects.isNull(INSTANCE)) {
            INSTANCE = new Solids();
        }
        return INSTANCE;
    }

    public List<Solid> getSolids() {
        return solids;
    }

    public static void clearSolids() {
        solids = new ArrayList<>();
    }

    public static Solid createSolid() {
        Solid solid = new Solid();
        solids.add(solid);
        return solid;
    }

    public static OscillatingSquare createOscillatingSquare() {
        OscillatingSquare solid = new OscillatingSquare();
        solids.add(solid);
        return solid;
    }

    public static void logic() {
        solids.forEach(Solid::logic);
    }

    public static void draw(ShapeRenderer shapeRenderer) {
        solids.forEach(solid -> solid.drawDebug(shapeRenderer));
    }

}
