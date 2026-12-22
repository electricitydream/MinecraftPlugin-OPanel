package net.opanel.controller.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import net.opanel.OPanel;
import net.opanel.cluster.ClusterConfig;
import net.opanel.cluster.ClusterManager;
import net.opanel.cluster.ClusterNodeConfig;
import net.opanel.cluster.ClusterSettings;
import net.opanel.controller.BaseController;
import net.opanel.exception.StorageWriteException;
import net.opanel.utils.Utils;

import java.util.HashMap;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public class ClusterController extends BaseController {
    private static final Set<String> ACTIONS = Set.of("reload", "restart", "stop");
    private static final Pattern NODE_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]{1,64}$");

    public ClusterController(OPanel plugin) {
        super(plugin);
    }

    public Handler getCluster = ctx -> {
        sendResponse(ctx, plugin.getClusterManager().getOverview());
    };

    public Handler getClusterConfig = ctx -> {
        ClusterConfig config = plugin.getClusterManager().getHubConfig();
        HashMap<String, Object> obj = new HashMap<>();
        obj.put("enabled", config.enabled);
        obj.put("host", config.redis.host);
        obj.put("port", config.redis.port);
        obj.put("username", config.redis.username);
        obj.put("passwordSet", config.redis.password != null && !config.redis.password.isEmpty());
        obj.put("database", config.redis.database);
        obj.put("ssl", config.redis.ssl);
        obj.put("prefix", config.redis.prefix);
        sendResponse(ctx, obj);
    };

    public Handler updateClusterConfig = ctx -> {
        JsonObject body;
        try {
            body = JsonParser.parseString(ctx.body()).getAsJsonObject();
        } catch(Exception e) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid request body.");
            return;
        }

        ClusterConfig current = plugin.getClusterManager().getHubConfig();
        ClusterConfig next = new ClusterConfig();
        next.enabled = current.enabled;
        next.redis = current.redis.copy();

        try {
            if(body.has("enabled") && !body.get("enabled").isJsonNull()) {
                next.enabled = body.get("enabled").getAsBoolean();
            }
            if(body.has("host") && !body.get("host").isJsonNull()) {
                next.redis.host = body.get("host").getAsString().trim();
            }
            if(body.has("port") && !body.get("port").isJsonNull()) {
                next.redis.port = body.get("port").getAsInt();
            }
            if(body.has("username") && !body.get("username").isJsonNull()) {
                next.redis.username = body.get("username").getAsString().trim();
            }
            if(body.has("password") && !body.get("password").isJsonNull()) {
                next.redis.password = body.get("password").getAsString();
            }
            if(body.has("database") && !body.get("database").isJsonNull()) {
                next.redis.database = body.get("database").getAsInt();
            }
            if(body.has("ssl") && !body.get("ssl").isJsonNull()) {
                next.redis.ssl = body.get("ssl").getAsBoolean();
            }
            if(body.has("prefix") && !body.get("prefix").isJsonNull()) {
                next.redis.prefix = body.get("prefix").getAsString().trim();
            }
        } catch(UnsupportedOperationException | IllegalStateException | NumberFormatException e) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid request body.");
            return;
        }

        if(next.redis.host == null || next.redis.host.isBlank()) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Redis host is missing.");
            return;
        }
        if(next.redis.port < 1 || next.redis.port > 65535) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid Redis port.");
            return;
        }
        if(next.redis.database < 0) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid Redis database.");
            return;
        }
        if(next.redis.prefix == null || next.redis.prefix.isBlank() || next.redis.prefix.length() > 64) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid channel prefix.");
            return;
        }

        try {
            plugin.getClusterManager().updateHubConfig(next);
            sendResponse(ctx, HttpStatus.OK);
        } catch(StorageWriteException e) {
            sendStorageWriteError(ctx, e);
        }
    };

    public Handler getClusterNodeConfig = ctx -> {
        ClusterNodeConfig config = plugin.getClusterManager().getNodeConfig();
        HashMap<String, Object> obj = new HashMap<>();
        obj.put("enabled", config.enabled);
        obj.put("node", config.node);
        obj.put("interval", Math.max(1, config.interval));
        obj.put("host", config.redis.host);
        obj.put("port", config.redis.port);
        obj.put("username", config.redis.username);
        obj.put("passwordSet", config.redis.password != null && !config.redis.password.isEmpty());
        obj.put("database", config.redis.database);
        obj.put("ssl", config.redis.ssl);
        obj.put("prefix", config.redis.prefix);
        sendResponse(ctx, obj);
    };

    public Handler updateClusterNodeConfig = ctx -> {
        JsonObject body;
        try {
            body = JsonParser.parseString(ctx.body()).getAsJsonObject();
        } catch(Exception e) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid request body.");
            return;
        }

        ClusterNodeConfig current = plugin.getClusterManager().getNodeConfig();
        ClusterNodeConfig next = new ClusterNodeConfig();
        next.enabled = current.enabled;
        next.node = current.node;
        next.interval = current.interval;
        next.redis = current.redis.copy();

        try {
            if(body.has("enabled") && !body.get("enabled").isJsonNull()) {
                next.enabled = body.get("enabled").getAsBoolean();
            }
            if(body.has("node") && !body.get("node").isJsonNull()) {
                next.node = body.get("node").getAsString().trim();
            }
            if(body.has("interval") && !body.get("interval").isJsonNull()) {
                next.interval = body.get("interval").getAsInt();
            }
            if(body.has("host") && !body.get("host").isJsonNull()) {
                next.redis.host = body.get("host").getAsString().trim();
            }
            if(body.has("port") && !body.get("port").isJsonNull()) {
                next.redis.port = body.get("port").getAsInt();
            }
            if(body.has("username") && !body.get("username").isJsonNull()) {
                next.redis.username = body.get("username").getAsString().trim();
            }
            if(body.has("password") && !body.get("password").isJsonNull()) {
                next.redis.password = body.get("password").getAsString();
            }
            if(body.has("database") && !body.get("database").isJsonNull()) {
                next.redis.database = body.get("database").getAsInt();
            }
            if(body.has("ssl") && !body.get("ssl").isJsonNull()) {
                next.redis.ssl = body.get("ssl").getAsBoolean();
            }
            if(body.has("prefix") && !body.get("prefix").isJsonNull()) {
                next.redis.prefix = body.get("prefix").getAsString().trim();
            }
        } catch(UnsupportedOperationException | IllegalStateException | NumberFormatException e) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid request body.");
            return;
        }

        if(next.redis.host == null || next.redis.host.isBlank()) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Redis host is missing.");
            return;
        }
        if(next.redis.port < 1 || next.redis.port > 65535) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid Redis port.");
            return;
        }
        if(next.redis.database < 0) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid Redis database.");
            return;
        }
        if(next.redis.prefix == null || next.redis.prefix.isBlank() || next.redis.prefix.length() > 64) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid channel prefix.");
            return;
        }
        if(next.interval < 1 || next.interval > 3600) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid report interval.");
            return;
        }
        if(next.enabled && (next.node == null || !NODE_NAME_PATTERN.matcher(next.node).matches())) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid node name.");
            return;
        }

        try {
            plugin.getClusterManager().updateNodeConfig(next);
            sendResponse(ctx, HttpStatus.OK);
        } catch(StorageWriteException e) {
            sendStorageWriteError(ctx, e);
        }
    };

    public Handler getClusterSettings = ctx -> {
        final ClusterManager manager = plugin.getClusterManager();
        if(!manager.isHubSupported()) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Cluster settings are only available on proxy servers.");
            return;
        }

        final ClusterSettings doc = manager.loadClusterSettings();
        final HashMap<String, Object> obj = new HashMap<>();
        obj.put("configured", doc != null);
        obj.put("connected", manager.getHubConfig().enabled && manager.isHubConnected());
        obj.put("defaults", buildSettingsView(doc));
        sendResponse(ctx, obj);
    };

    public Handler updateClusterSettings = ctx -> {
        final ClusterManager manager = plugin.getClusterManager();
        if(!manager.isHubSupported()) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Cluster settings are only available on proxy servers.");
            return;
        }
        if(!manager.getHubConfig().enabled || !manager.isHubConnected()) {
            sendResponse(ctx, HttpStatus.CONFLICT, "Cluster hub is not connected to Redis.");
            return;
        }

        JsonObject body;
        try {
            body = JsonParser.parseString(ctx.body()).getAsJsonObject();
        } catch(Exception e) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid request body.");
            return;
        }

        final ClusterSettings loaded = manager.loadClusterSettings();
        final ClusterSettings next = loaded != null ? loaded : new ClusterSettings();
        next.version = 1;

        // MCP defaults
        final JsonObject currentMcp = ClusterSettings.getObject(next.defaults, ClusterSettings.SECTION_MCP);
        final JsonObject mcpView = ClusterSettings.getObject(body, "mcp");
        Boolean mcpEnabled = ClusterSettings.getBoolean(mcpView, "enabled");
        if(mcpEnabled == null) {
            mcpEnabled = Boolean.TRUE.equals(ClusterSettings.getBoolean(currentMcp, "enabled"));
        }
        String token = ClusterSettings.getString(currentMcp, "accessToken");
        String generatedToken = null;
        if(Boolean.TRUE.equals(ClusterSettings.getBoolean(mcpView, "generateToken"))) {
            generatedToken = "o-"+ Utils.generateRandomCharSequence(48, false);
            token = generatedToken;
        }
        if(mcpEnabled && (token == null || token.isEmpty())) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Access token is not set.");
            return;
        }
        Boolean applyToHub = ClusterSettings.getBoolean(mcpView, "applyToHub");
        if(applyToHub == null) {
            final Boolean current = ClusterSettings.getBoolean(currentMcp, "applyToHub");
            applyToHub = current == null || current;
        }
        final JsonObject nextMcp = new JsonObject();
        nextMcp.addProperty("enabled", mcpEnabled);
        nextMcp.addProperty("applyToHub", applyToHub);
        if(token != null && !token.isEmpty()) {
            nextMcp.addProperty("accessToken", token);
        }
        next.defaults.add(ClusterSettings.SECTION_MCP, nextMcp);

        // Map defaults
        final JsonObject currentMap = ClusterSettings.getObject(next.defaults, ClusterSettings.SECTION_MAP);
        final JsonObject mapView = ClusterSettings.getObject(body, "map");
        Boolean mapEnabled = ClusterSettings.getBoolean(mapView, "enabled");
        if(mapEnabled == null) {
            mapEnabled = Boolean.TRUE.equals(ClusterSettings.getBoolean(currentMap, "enabled"));
        }
        final JsonObject nextMap = new JsonObject();
        nextMap.addProperty("enabled", mapEnabled);
        next.defaults.add(ClusterSettings.SECTION_MAP, nextMap);

        if(!manager.saveClusterSettings(next)) {
            sendResponse(ctx, HttpStatus.SERVICE_UNAVAILABLE, "Failed to save the cluster settings to Redis.");
            return;
        }

        if(generatedToken != null) {
            final HashMap<String, Object> obj = new HashMap<>();
            obj.put("accessToken", generatedToken);
            sendResponse(ctx, obj);
        } else {
            sendResponse(ctx, HttpStatus.OK);
        }
    };

    public Handler getClusterServer = ctx -> {
        final String name = ctx.pathParam("name");
        HashMap<String, Object> detail = plugin.getClusterManager().getServerDetail(name);
        if(detail == null) {
            sendResponse(ctx, HttpStatus.NOT_FOUND, "Server not found.");
            return;
        }
        sendResponse(ctx, detail);
    };

    public Handler sendClusterCommand = ctx -> {
        final String name = ctx.pathParam("name");
        String command = ctx.body();
        if(command == null || command.isBlank()) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Command is missing.");
            return;
        }
        if(command.startsWith("/")) {
            command = command.substring(1);
        }

        ClusterManager manager = plugin.getClusterManager();
        if(!manager.hasServer(name)) {
            sendResponse(ctx, HttpStatus.NOT_FOUND, "Server not found.");
            return;
        }
        if(!manager.isNodeConnected(name)) {
            sendResponse(ctx, HttpStatus.CONFLICT, "The node of this server is not connected.");
            return;
        }

        respondReply(ctx, await(manager.sendCommand(name, command)));
    };

    public Handler sendClusterAction = ctx -> {
        final String name = ctx.pathParam("name");
        final String action = ctx.queryParam("type");
        if(action == null || !ACTIONS.contains(action)) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid action.");
            return;
        }

        ClusterManager manager = plugin.getClusterManager();
        if(!manager.hasServer(name)) {
            sendResponse(ctx, HttpStatus.NOT_FOUND, "Server not found.");
            return;
        }
        if(!manager.isNodeConnected(name)) {
            sendResponse(ctx, HttpStatus.CONFLICT, "The node of this server is not connected.");
            return;
        }

        respondReply(ctx, await(manager.sendAction(name, action)));
    };

    public Handler refreshClusterServer = ctx -> {
        final String name = ctx.pathParam("name");
        ClusterManager manager = plugin.getClusterManager();
        if(!manager.hasServer(name)) {
            sendResponse(ctx, HttpStatus.NOT_FOUND, "Server not found.");
            return;
        }
        manager.requestRefresh(name);
        sendResponse(ctx, HttpStatus.OK);
    };

    private static HashMap<String, Object> buildSettingsView(ClusterSettings doc) {
        final JsonObject defaults = doc != null ? doc.defaults : null;
        final JsonObject mcp = ClusterSettings.getObject(defaults, ClusterSettings.SECTION_MCP);
        final JsonObject map = ClusterSettings.getObject(defaults, ClusterSettings.SECTION_MAP);

        final String token = ClusterSettings.getString(mcp, "accessToken");
        final Boolean applyToHub = ClusterSettings.getBoolean(mcp, "applyToHub");
        final HashMap<String, Object> mcpView = new HashMap<>();
        mcpView.put("enabled", Boolean.TRUE.equals(ClusterSettings.getBoolean(mcp, "enabled")));
        mcpView.put("tokenSet", token != null && !token.isEmpty());
        mcpView.put("maskedToken", maskToken(token));
        mcpView.put("applyToHub", applyToHub == null || applyToHub);

        final HashMap<String, Object> mapView = new HashMap<>();
        mapView.put("enabled", Boolean.TRUE.equals(ClusterSettings.getBoolean(map, "enabled")));

        final HashMap<String, Object> defaultsView = new HashMap<>();
        defaultsView.put("mcp", mcpView);
        defaultsView.put("map", mapView);
        return defaultsView;
    }

    private static String maskToken(String token) {
        if(token == null || token.isEmpty()) return null;
        if(token.length() <= 9) return "***";
        return token.substring(0, 4) + "***" + token.substring(token.length() - 5);
    }

    private JsonObject await(CompletableFuture<JsonObject> future) {
        try {
            return future.get(6, TimeUnit.SECONDS);
        } catch(Exception e) {
            return null;
        }
    }

    private void respondReply(Context ctx, JsonObject reply) {
        if(reply == null) {
            sendResponse(ctx, HttpStatus.GATEWAY_TIMEOUT, "The node did not respond in time.");
            return;
        }
        boolean ok = reply.has("ok") && reply.get("ok").getAsBoolean();
        if(ok) {
            sendResponse(ctx, HttpStatus.OK);
            return;
        }
        String error = "The node reported an error.";
        if(reply.has("error") && !reply.get("error").isJsonNull()) {
            error = reply.get("error").getAsString();
        }
        sendResponse(ctx, HttpStatus.INTERNAL_SERVER_ERROR, error);
    }
}
