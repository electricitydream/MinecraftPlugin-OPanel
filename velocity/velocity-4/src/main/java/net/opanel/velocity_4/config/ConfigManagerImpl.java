package net.opanel.velocity_4.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.opanel.config.ConfigManager;
import net.opanel.config.OPanelConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public class ConfigManagerImpl implements ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path filePath;
    private OPanelConfiguration config;

    public ConfigManagerImpl(Path filePath) {
        this.filePath = filePath;
        load();
    }

    @Override
    public OPanelConfiguration get() {
        return config;
    }

    @Override
    public void set(OPanelConfiguration config) {
        this.config = config;
        save();
    }

    private void load() {
        final JsonObject defaults = GSON.toJsonTree(OPanelConfiguration.defaultConfig).getAsJsonObject();
        JsonObject loaded = null;

        if(Files.exists(filePath)) {
            try {
                final JsonElement parsed = JsonParser.parseString(Files.readString(filePath, StandardCharsets.UTF_8));
                if(parsed.isJsonObject()) loaded = parsed.getAsJsonObject();
            } catch(IOException | JsonParseException e) {
                // unreadable configuration falls back to defaults
            }
        }

        boolean changed = false;
        if(loaded == null) {
            loaded = defaults.deepCopy();
            changed = true;
        } else {
            for(Map.Entry<String, JsonElement> entry : defaults.entrySet()) {
                if(loaded.has(entry.getKey())) continue;
                loaded.add(entry.getKey(), entry.getValue().deepCopy());
                changed = true;
            }
        }

        try {
            config = GSON.fromJson(loaded, OPanelConfiguration.class);
        } catch(JsonParseException e) {
            config = null;
        }
        if(config == null) {
            config = GSON.fromJson(defaults.deepCopy(), OPanelConfiguration.class);
            changed = true;
        }

        if(changed) save();
    }

    private void save() {
        try {
            final Path parent = filePath.toAbsolutePath().getParent();
            if(parent != null) Files.createDirectories(parent);
            Files.writeString(filePath, GSON.toJson(config), StandardCharsets.UTF_8);
        } catch(IOException e) {
            e.printStackTrace();
        }
    }
}
