package bob.platformer.engine.files;

import bob.platformer.engine.camera.CameraZone;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;

import static bob.platformer.engine.files.Paths.LEVEL_PATH;
import static bob.platformer.engine.files.Paths.PROPERTIES_FILENAME;

public final class LevelPropertiesSaver {

    private static final String ZONES_KEY = "zones";
    private static final int PRETTY_PRINT_LINE_LIMIT = 0;

    private LevelPropertiesSaver() {
    }

    public static void saveZonesToFile(String levelName, Array<CameraZone> zones) {
        FileHandle propertiesFile = propertiesFile(levelName);
        boolean hasZones = zones != null && zones.size > 0;
        if (!propertiesFile.exists() && !hasZones) {
            return;
        }

        JsonValue root = readRoot(propertiesFile);
        root.remove(ZONES_KEY);
        if (hasZones) {
            root.addChild(ZONES_KEY, zonesNode(zones));
        }

        System.out.println("Saving properties to: "
                + propertiesFile.file().getAbsoluteFile().getPath());
        propertiesFile.parent().mkdirs();
        propertiesFile.writeString(
                root.prettyPrint(JsonWriter.OutputType.json, PRETTY_PRINT_LINE_LIMIT), false);
    }

    private static FileHandle propertiesFile(String levelName) {
        return Gdx.files.local(LEVEL_PATH.getPath() + levelName + PROPERTIES_FILENAME.getPath());
    }

    private static JsonValue readRoot(FileHandle propertiesFile) {
        if (!propertiesFile.exists()) {
            return new JsonValue(JsonValue.ValueType.object);
        }
        JsonValue root = new JsonReader().parse(propertiesFile.readString());
        if (root == null || !root.isObject()) {
            return new JsonValue(JsonValue.ValueType.object);
        }
        return root;
    }

    private static JsonValue zonesNode(Array<CameraZone> zones) {
        JsonValue array = new JsonValue(JsonValue.ValueType.array);
        for (CameraZone zone : zones) {
            array.addChild(zoneNode(zone));
        }
        return array;
    }

    private static JsonValue zoneNode(CameraZone zone) {
        JsonValue entry = new JsonValue(JsonValue.ValueType.object);
        entry.addChild("x", number(zone.x));
        entry.addChild("y", number(zone.y));
        entry.addChild("width", number(zone.width));
        entry.addChild("height", number(zone.height));
        if (zone.hasVerticalBias) {
            entry.addChild("verticalBias", number(zone.verticalBias));
        }
        if (zone.hasZoom) {
            entry.addChild("zoom", number(zone.zoom));
        }
        entry.addChild("zoomControl", new JsonValue(zone.zoomControl.name()));
        return entry;
    }

    private static JsonValue number(float value) {
        return new JsonValue(Double.parseDouble(Float.toString(value)));
    }

}
