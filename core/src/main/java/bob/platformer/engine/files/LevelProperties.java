package bob.platformer.engine.files;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.SerializationException;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static bob.platformer.engine.files.Paths.PROPERTIES_FILENAME;

public class LevelProperties {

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

        warnAboutUnknownKeys(levelName, root);

        Json json = new Json();
        json.setIgnoreUnknownFields(true);
        try {
            return json.readValue(LevelProperties.class, null, root);
        } catch (SerializationException e) {
            throw malformed(levelName, e.getMessage(), e);
        }
    }

    private static void warnAboutUnknownKeys(String levelName, JsonValue root) {
        Set<String> known = Arrays.stream(LevelProperties.class.getFields())
            .filter(field -> !Modifier.isStatic(field.getModifiers()))
            .map(Field::getName)
            .collect(Collectors.toSet());

        for (JsonValue entry = root.child; entry != null; entry = entry.next) {
            if (!known.contains(entry.name)) {
                System.out.println("Ignoring unknown property \"" + entry.name
                    + "\" in the properties file of level \"" + levelName + "\"");
            }
        }
    }

    private static RuntimeException malformed(String levelName, String detail, Throwable cause) {
        String message = "malformed " + PROPERTIES_FILENAME.getPath().substring(1)
            + " in level \"" + levelName + "\": " + detail;
        return cause == null ? new RuntimeException(message) : new RuntimeException(message, cause);
    }

}
