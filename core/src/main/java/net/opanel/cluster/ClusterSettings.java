package net.opanel.cluster;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cluster-wide settings document stored in Redis at {@code <prefix>:settings}.
 *
 * <p>A node resolves a section by taking {@code defaults[section]} and overlaying
 * {@code nodes[<nodeName>][section]}. Values that are absent from the merged section
 * fall back to the node's local configuration.
 */
public final class ClusterSettings {
    public static final String SECTION_MCP = "mcp";
    public static final String SECTION_MAP = "map";
    public static final String CHANNEL_SUFFIX = "settings";

    private static final Gson GSON = new Gson();

    public int version = 1;
    public JsonObject defaults = new JsonObject();
    public Map<String, JsonObject> nodes = new LinkedHashMap<>();

    public static ClusterSettings fromJson(String json) {
        if(json == null || json.isBlank()) return null;
        try {
            final JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            final ClusterSettings settings = new ClusterSettings();

            if(obj.has("version") && obj.get("version").isJsonPrimitive()) {
                try {
                    settings.version = obj.get("version").getAsInt();
                } catch(Exception ignored) {
                }
            }

            final JsonObject defaults = getObject(obj, "defaults");
            if(defaults != null) {
                settings.defaults = defaults;
            }

            final JsonObject nodes = getObject(obj, "nodes");
            if(nodes != null) {
                for(Map.Entry<String, JsonElement> entry : nodes.entrySet()) {
                    if(entry.getValue().isJsonObject()) {
                        settings.nodes.put(entry.getKey(), entry.getValue().getAsJsonObject());
                    }
                }
            }
            return settings;
        } catch(Exception e) {
            return null;
        }
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    /** Deep-merged section for the given node: defaults overlaid by nodes[nodeName]. */
    public JsonObject sectionForNode(String nodeName, String section) {
        final JsonObject result = new JsonObject();
        final JsonObject base = getObject(defaults, section);
        if(base != null) {
            merge(result, base);
        }
        if(nodeName != null) {
            final JsonObject nodeOverride = nodes.get(nodeName);
            if(nodeOverride != null) {
                final JsonObject override = getObject(nodeOverride, section);
                if(override != null) {
                    merge(result, override);
                }
            }
        }
        return result;
    }

    public static JsonObject getObject(JsonObject obj, String key) {
        if(obj == null || !obj.has(key)) return null;
        final JsonElement element = obj.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    public static String getString(JsonObject obj, String key) {
        if(obj == null || !obj.has(key)) return null;
        final JsonElement element = obj.get(key);
        if(element == null || element.isJsonNull() || !element.isJsonPrimitive()) return null;
        try {
            return element.getAsString();
        } catch(Exception e) {
            return null;
        }
    }

    public static Boolean getBoolean(JsonObject obj, String key) {
        if(obj == null || !obj.has(key)) return null;
        final JsonElement element = obj.get(key);
        if(element == null || element.isJsonNull() || !element.isJsonPrimitive()) return null;
        try {
            return element.getAsBoolean();
        } catch(Exception e) {
            return null;
        }
    }

    public static void merge(JsonObject target, JsonObject overlay) {
        for(Map.Entry<String, JsonElement> entry : overlay.entrySet()) {
            final JsonElement value = entry.getValue();
            if(value != null && value.isJsonObject()) {
                final JsonObject targetChild = getObject(target, entry.getKey());
                if(targetChild != null) {
                    merge(targetChild, value.getAsJsonObject());
                    continue;
                }
                final JsonObject copy = new JsonObject();
                merge(copy, value.getAsJsonObject());
                target.add(entry.getKey(), copy);
            } else if(value != null) {
                target.add(entry.getKey(), value.deepCopy());
            }
        }
    }
}
