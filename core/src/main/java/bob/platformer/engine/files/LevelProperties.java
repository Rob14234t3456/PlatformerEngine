package bob.platformer.engine.files;

import bob.platformer.engine.camera.CameraZone;
import bob.platformer.engine.camera.PlayerCamera;
import bob.platformer.engine.camera.ZoomControl;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.SerializationException;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static bob.platformer.engine.files.Paths.PROPERTIES_FILENAME;

public class LevelProperties {

    private static final String ZONES_KEY = "zones";

    private static final Set<String> ZONE_KEYS =
        Set.of("x", "y", "width", "height", "verticalBias", "zoom", "zoomControl");

    public float verticalBias = PlayerCamera.VERTICAL_BIAS;

    public Rectangle bounds = null;

    public Array<CameraZone> zones = new Array<>();

    public static LevelProperties load(FileHandle levelDirectory) {
        FileHandle propertiesFile = levelDirectory.child(PROPERTIES_FILENAME.getPath());
        if (!propertiesFile.exists()) {
            return new LevelProperties();
        }
        return parse(levelDirectory.name(), propertiesFile.readString());
    }

    static LevelProperties parse(String levelName, String text) {
        JsonValue root;
        try {
            root = new JsonReader().parse(text);
        } catch (RuntimeException e) {
            throw malformed(levelName, e.getMessage(), e);
        }

        if (root == null) {
            throw malformed(levelName, "the file is empty", null);
        }
        if (!root.isObject()) {
            throw malformed(levelName, "expected a JSON object, found " + root.type(), null);
        }

        warnAboutUnknownKeys(levelName, root, knownPropertyNames(), "the properties file");

        JsonValue zonesValue = root.get(ZONES_KEY);
        root.remove(ZONES_KEY);

        Json json = new Json();
        json.setIgnoreUnknownFields(true);
        LevelProperties properties;
        try {
            properties = json.readValue(LevelProperties.class, null, root);
        } catch (SerializationException e) {
            throw malformed(levelName, e.getMessage(), e);
        }
        properties.zones = parseZones(levelName, zonesValue);
        return properties;
    }

    private static Array<CameraZone> parseZones(String levelName, JsonValue zonesValue) {
        Array<CameraZone> zones = new Array<>();
        if (zonesValue == null || zonesValue.isNull()) {
            return zones;
        }
        if (!zonesValue.isArray()) {
            throw malformed(levelName,
                "\"" + ZONES_KEY + "\" must be an array, found " + zonesValue.type(), null);
        }
        for (JsonValue entry = zonesValue.child; entry != null; entry = entry.next) {
            zones.add(parseZone(levelName, entry));
        }
        return zones;
    }

    private static CameraZone parseZone(String levelName, JsonValue entry) {
        if (!entry.isObject()) {
            throw malformed(levelName,
                "every entry of \"" + ZONES_KEY + "\" must be an object, found " + entry.type(), null);
        }
        warnAboutUnknownKeys(levelName, entry, ZONE_KEYS, "a camera zone");

        CameraZone zone = new CameraZone();
        zone.x = entry.getFloat("x", zone.x);
        zone.y = entry.getFloat("y", zone.y);
        zone.width = entry.getFloat("width", zone.width);
        zone.height = entry.getFloat("height", zone.height);

        zone.hasVerticalBias = entry.has("verticalBias");
        if (zone.hasVerticalBias) {
            zone.verticalBias = entry.getFloat("verticalBias");
        }

        zone.hasZoom = entry.has("zoom");
        if (zone.hasZoom) {
            zone.zoom = entry.getFloat("zoom");
        }

        zone.zoomControl = parseZoomControl(levelName, entry.getString("zoomControl", null));
        return zone;
    }

    private static ZoomControl parseZoomControl(String levelName, String name) {
        if (name == null) {
            return ZoomControl.UPHOLD;
        }
        try {
            return ZoomControl.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw malformed(levelName, "unknown zoomControl \"" + name + "\"", e);
        }
    }

    private static Set<String> knownPropertyNames() {
        return Arrays.stream(LevelProperties.class.getFields())
            .filter(field -> !Modifier.isStatic(field.getModifiers()))
            .map(Field::getName)
            .collect(Collectors.toSet());
    }

    private static void warnAboutUnknownKeys(String levelName, JsonValue node, Set<String> known, String where) {
        for (JsonValue entry = node.child; entry != null; entry = entry.next) {
            if (!known.contains(entry.name)) {
                System.out.println("Ignoring unknown property \"" + entry.name
                    + "\" in " + where + " of level \"" + levelName + "\"");
            }
        }
    }

    private static RuntimeException malformed(String levelName, String detail, Throwable cause) {
        String message = "malformed " + PROPERTIES_FILENAME.getPath().substring(1)
            + " in level \"" + levelName + "\": " + detail;
        return cause == null ? new RuntimeException(message) : new RuntimeException(message, cause);
    }

}
