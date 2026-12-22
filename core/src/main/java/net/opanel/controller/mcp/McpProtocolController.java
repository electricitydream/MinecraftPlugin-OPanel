package net.opanel.controller.mcp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import net.opanel.OPanel;
import net.opanel.cluster.ClusterManager;
import net.opanel.cluster.ClusterSnapshot;
import net.opanel.common.OPanelPlayer;
import net.opanel.common.OPanelServer;
import net.opanel.controller.BaseController;
import net.opanel.monitor.MonitorData;
import net.opanel.utils.Utils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Stateless MCP (Model Context Protocol) endpoint served as streamable HTTP at {@code POST /mcp}.
 *
 * <p>Tools:</p>
 * <ul>
 *   <li>Local server tools: {@code get_info}, {@code get_players}, {@code get_monitor}, {@code run_command}</li>
 *   <li>Cluster node tools (for every connected node), prefixed with the node name:
 *       {@code <node>_get_info}, {@code <node>_get_players}, {@code <node>_get_monitor}, {@code <node>_run_command}</li>
 * </ul>
 */
public class McpProtocolController extends BaseController {
    private static final String DEFAULT_PROTOCOL_VERSION = "2025-06-18";
    private static final Set<String> SUPPORTED_PROTOCOL_VERSIONS = Set.of("2024-11-05", "2025-03-26", "2025-06-18");
    private static final Set<String> TOOL_SUFFIXES = Set.of("get_info", "get_players", "get_monitor", "run_command");
    private static final long NODE_COMMAND_TIMEOUT_SECONDS = 6;
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    public McpProtocolController(OPanel plugin) {
        super(plugin);
    }

    public Handler handleMcp = this::handle;

    private void handle(Context ctx) throws Exception {
        ctx.contentType("application/json");

        final JsonObject request;
        try {
            final JsonElement element = JsonParser.parseString(ctx.body());
            if(element == null || !element.isJsonObject()) {
                sendJson(ctx, HttpStatus.BAD_REQUEST, errorResponse(null, -32600, "Invalid Request"));
                return;
            }
            request = element.getAsJsonObject();
        } catch(Exception e) {
            sendJson(ctx, HttpStatus.BAD_REQUEST, errorResponse(null, -32700, "Parse error"));
            return;
        }

        final String method = getString(request, "method");
        final JsonElement id = request.has("id") ? request.get("id") : null;
        if(method == null) {
            sendJson(ctx, HttpStatus.BAD_REQUEST, errorResponse(id, -32600, "Invalid Request"));
            return;
        }

        // JSON-RPC notifications (e.g. notifications/initialized) must not receive a response body
        if(id == null || id.isJsonNull() || method.startsWith("notifications/")) {
            ctx.status(HttpStatus.ACCEPTED);
            return;
        }

        switch(method) {
            case "initialize": {
                JsonObject result = new JsonObject();
                result.addProperty("protocolVersion", negotiateProtocolVersion(request));
                JsonObject capabilities = new JsonObject();
                capabilities.add("tools", new JsonObject());
                result.add("capabilities", capabilities);
                JsonObject serverInfo = new JsonObject();
                serverInfo.addProperty("name", "opanel");
                serverInfo.addProperty("version", OPanel.VERSION);
                result.add("serverInfo", serverInfo);
                sendJson(ctx, HttpStatus.OK, resultResponse(id, result));
                return;
            }
            case "ping": {
                sendJson(ctx, HttpStatus.OK, resultResponse(id, new JsonObject()));
                return;
            }
            case "tools/list": {
                JsonObject result = new JsonObject();
                result.add("tools", buildTools());
                sendJson(ctx, HttpStatus.OK, resultResponse(id, result));
                return;
            }
            case "tools/call": {
                final JsonObject params = request.has("params") && request.get("params").isJsonObject()
                        ? request.getAsJsonObject("params") : new JsonObject();
                final String name = getString(params, "name");
                final JsonObject arguments = params.has("arguments") && params.get("arguments").isJsonObject()
                        ? params.getAsJsonObject("arguments") : new JsonObject();
                if(name == null || name.isBlank()) {
                    sendJson(ctx, HttpStatus.OK, errorResponse(id, -32602, "Tool name is missing"));
                    return;
                }
                sendJson(ctx, HttpStatus.OK, resultResponse(id, callTool(name, arguments)));
                return;
            }
            default:
                sendJson(ctx, HttpStatus.OK, errorResponse(id, -32601, "Method not found: "+ method));
        }
    }

    private String negotiateProtocolVersion(JsonObject request) {
        if(request.has("params") && request.get("params").isJsonObject()) {
            final String requested = getString(request.getAsJsonObject("params"), "protocolVersion");
            if(requested != null && SUPPORTED_PROTOCOL_VERSIONS.contains(requested)) {
                return requested;
            }
        }
        return DEFAULT_PROTOCOL_VERSION;
    }

    // ------------------------------------------------------------------
    // Tools
    // ------------------------------------------------------------------

    private JsonArray buildTools() {
        final JsonArray tools = new JsonArray();
        addTool(tools, "get_info", "Get basic information of this server (version, motd, players, uptime)", emptySchema());
        addTool(tools, "get_players", "List the online players of this server", emptySchema());
        addTool(tools, "get_monitor", "Get the performance snapshot of this server (CPU, memory, TPS, network, disk)", emptySchema());
        addTool(tools, "run_command", "Run a console command on this server", commandSchema("Command to run"));

        for(String node : getConnectedNodeNames()) {
            addTool(tools, node +"_get_info", "Get basic information of the cluster backend server '"+ node +"'", emptySchema());
            addTool(tools, node +"_get_players", "List the online players of the cluster backend server '"+ node +"'", emptySchema());
            addTool(tools, node +"_get_monitor", "Get the performance snapshot of the cluster backend server '"+ node +"'", emptySchema());
            addTool(tools, node +"_run_command", "Run a console command on the cluster backend server '"+ node +"'", commandSchema("Command to run on the backend server"));
        }
        return tools;
    }

    private static void addTool(JsonArray tools, String name, String description, JsonObject inputSchema) {
        final JsonObject tool = new JsonObject();
        tool.addProperty("name", name);
        tool.addProperty("description", description);
        tool.add("inputSchema", inputSchema);
        tools.add(tool);
    }

    private static JsonObject emptySchema() {
        final JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");
        schema.add("properties", new JsonObject());
        return schema;
    }

    private static JsonObject commandSchema(String description) {
        final JsonObject command = new JsonObject();
        command.addProperty("type", "string");
        command.addProperty("description", description);

        final JsonObject properties = new JsonObject();
        properties.add("command", command);

        final JsonArray required = new JsonArray();
        required.add("command");

        final JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");
        schema.add("properties", properties);
        schema.add("required", required);
        return schema;
    }

    private List<String> getConnectedNodeNames() {
        final List<String> names = new ArrayList<>();
        try {
            for(HashMap<String, Object> entry : plugin.getClusterManager().getServersSummary()) {
                final Object nodeObj = entry.get("node");
                if(!(nodeObj instanceof HashMap<?, ?> node)) continue;
                if(!Boolean.TRUE.equals(node.get("connected"))) continue;
                final Object snapshot = node.get("snapshot");
                if(snapshot == null) continue;
                final Object name = entry.get("name");
                if(name instanceof String stringName && !stringName.isBlank()) {
                    names.add(stringName);
                }
            }
        } catch(Exception ignored) {
        }
        names.sort(Comparator.naturalOrder());
        return names;
    }

    private JsonObject callTool(String name, JsonObject arguments) {
        try {
            if(name.equals("get_info")) return toolText(localInfo());
            if(name.equals("get_players")) return toolText(localPlayers());
            if(name.equals("get_monitor")) return toolText(localMonitor());
            if(name.equals("run_command")) {
                final String command = getString(arguments, "command");
                if(command == null || command.isBlank()) return toolError("Command is missing.");
                plugin.getServer().sendServerCommand(command);
                final JsonObject result = new JsonObject();
                result.addProperty("sent", true);
                result.addProperty("command", command);
                return toolText(result);
            }

            // Node tools: <node>_<suffix>
            for(String node : getConnectedNodeNames()) {
                final String prefix = node +"_";
                if(!name.startsWith(prefix)) continue;
                final String suffix = name.substring(prefix.length());
                if(!TOOL_SUFFIXES.contains(suffix)) continue;
                return callNodeTool(node, suffix, arguments);
            }
            return toolError("Unknown tool: "+ name);
        } catch(Exception e) {
            return toolError(e.getMessage() != null && !e.getMessage().isBlank() ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    private JsonObject callNodeTool(String node, String suffix, JsonObject arguments) {
        final ClusterSnapshot snapshot = getNodeSnapshot(node);
        if(snapshot == null) return toolError("Node '"+ node +"' is not connected or has no snapshot yet.");

        switch(suffix) {
            case "get_info": {
                final JsonObject info = new JsonObject();
                info.addProperty("node", node);
                if(snapshot.motd != null) info.addProperty("motd", decodeBase64(snapshot.motd));
                info.addProperty("mcVersion", snapshot.mcVersion);
                info.addProperty("port", snapshot.port);
                info.addProperty("maxPlayerCount", snapshot.maxPlayerCount);
                info.addProperty("playerCount", snapshot.playerCount);
                info.addProperty("whitelist", snapshot.whitelist);
                info.addProperty("uptime", snapshot.uptime);
                info.addProperty("mspt", snapshot.mspt);
                final HashMap<String, Object> entry = getServerEntry(node);
                if(entry != null && entry.get("node") instanceof HashMap<?, ?> nodeMap) {
                    if(nodeMap.get("serverType") != null) info.addProperty("serverType", String.valueOf(nodeMap.get("serverType")));
                    if(nodeMap.get("opanelVersion") != null) info.addProperty("opanelVersion", String.valueOf(nodeMap.get("opanelVersion")));
                    if(nodeMap.get("mcVersion") != null) info.addProperty("mcVersion", String.valueOf(nodeMap.get("mcVersion")));
                }
                return toolText(info);
            }
            case "get_players": {
                final JsonArray players = new JsonArray();
                for(ClusterSnapshot.PlayerSample sample : snapshot.playerSample) {
                    final JsonObject player = new JsonObject();
                    player.addProperty("name", sample.name);
                    player.addProperty("uuid", sample.uuid);
                    players.add(player);
                }
                final JsonObject result = new JsonObject();
                result.addProperty("node", node);
                result.addProperty("count", snapshot.playerCount);
                result.add("players", players);
                return toolText(result);
            }
            case "get_monitor": {
                final JsonObject monitor = new JsonObject();
                monitor.addProperty("node", node);
                if(snapshot.monitor != null) {
                    monitor.addProperty("cpu", snapshot.monitor.cpu);
                    monitor.addProperty("memory", snapshot.monitor.memory);
                    monitor.addProperty("jvmMemory", snapshot.monitor.jvmMemory);
                    monitor.addProperty("tps", snapshot.monitor.tps);
                    monitor.addProperty("networkUpload", snapshot.monitor.networkUpload);
                    monitor.addProperty("networkDownload", snapshot.monitor.networkDownload);
                    monitor.addProperty("diskRead", snapshot.monitor.diskRead);
                    monitor.addProperty("diskWrite", snapshot.monitor.diskWrite);
                }
                monitor.addProperty("mspt", snapshot.mspt);
                return toolText(monitor);
            }
            case "run_command": {
                final String command = getString(arguments, "command");
                if(command == null || command.isBlank()) return toolError("Command is missing.");
                final ClusterManager manager = plugin.getClusterManager();
                final CompletableFuture<JsonObject> future = manager.sendCommand(node, command);
                JsonObject reply = null;
                try {
                    reply = future.get(NODE_COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                } catch(Exception ignored) {
                }
                if(reply == null) return toolError("The node '"+ node +"' did not respond in time.");
                if(reply.has("ok") && reply.get("ok").getAsBoolean()) {
                    final JsonObject result = new JsonObject();
                    result.addProperty("sent", true);
                    result.addProperty("command", command);
                    result.addProperty("node", node);
                    return toolText(result);
                }
                final String error = reply.has("error") && !reply.get("error").isJsonNull()
                        ? reply.get("error").getAsString() : "The node reported an error.";
                return toolError(error);
            }
            default:
                return toolError("Unknown tool: "+ node +"_"+ suffix);
        }
    }

    private HashMap<String, Object> getServerEntry(String node) {
        try {
            for(HashMap<String, Object> entry : plugin.getClusterManager().getServersSummary()) {
                if(node.equals(entry.get("name"))) return entry;
            }
        } catch(Exception ignored) {
        }
        return null;
    }

    private ClusterSnapshot getNodeSnapshot(String node) {
        final HashMap<String, Object> entry = getServerEntry(node);
        if(entry == null) return null;
        final Object nodeObj = entry.get("node");
        if(!(nodeObj instanceof HashMap<?, ?> nodeMap)) return null;
        if(!Boolean.TRUE.equals(nodeMap.get("connected"))) return null;
        final Object snapshot = nodeMap.get("snapshot");
        return snapshot instanceof ClusterSnapshot clusterSnapshot ? clusterSnapshot : null;
    }

    // ------------------------------------------------------------------
    // Local server data
    // ------------------------------------------------------------------

    private JsonObject localInfo() {
        final OPanelServer server = plugin.getServer();
        final JsonObject info = new JsonObject();
        info.addProperty("serverType", server.getServerType().getName());
        info.addProperty("version", server.getVersion());
        try {
            info.addProperty("motd", server.getMotd());
        } catch(Exception ignored) {
        }
        info.addProperty("port", server.getPort());
        info.addProperty("maxPlayerCount", server.getMaxPlayerCount());
        try {
            info.addProperty("playerCount", server.getOnlinePlayers().size());
        } catch(Exception ignored) {
        }
        info.addProperty("whitelist", server.isWhitelistEnabled());
        info.addProperty("uptime", plugin.getUptimer().getCurrent());
        return info;
    }

    private JsonObject localPlayers() {
        final OPanelServer server = plugin.getServer();
        final JsonArray players = new JsonArray();
        int count = 0;
        try {
            for(OPanelPlayer player : server.getOnlinePlayers()) {
                final JsonObject entry = new JsonObject();
                entry.addProperty("name", player.getName());
                entry.addProperty("uuid", player.getUUID());
                try {
                    entry.addProperty("ping", player.getPing());
                } catch(Exception ignored) {
                }
                players.add(entry);
                count++;
            }
        } catch(Exception ignored) {
        }
        final JsonObject result = new JsonObject();
        result.addProperty("count", count);
        result.add("players", players);
        return result;
    }

    private JsonObject localMonitor() {
        final MonitorData monitor = plugin.getMonitorManager().getSnapshot();
        final JsonObject obj = new JsonObject();
        if(monitor != null) {
            obj.addProperty("cpu", monitor.cpu());
            obj.addProperty("memory", monitor.memory());
            obj.addProperty("jvmMemory", monitor.jvmMemory());
            obj.addProperty("tps", monitor.tps());
            obj.addProperty("networkUpload", monitor.networkUpload());
            obj.addProperty("networkDownload", monitor.networkDownload());
            obj.addProperty("diskRead", monitor.diskRead());
            obj.addProperty("diskWrite", monitor.diskWrite());
        }
        return obj;
    }

    // ------------------------------------------------------------------
    // JSON helpers
    // ------------------------------------------------------------------

    private static String decodeBase64(String text) {
        try {
            return Utils.base64ToString(text);
        } catch(Exception e) {
            return text;
        }
    }

    private static JsonObject toolText(JsonObject payload) {
        return toolResult(false, GSON.toJson(payload));
    }

    private static JsonObject toolError(String message) {
        return toolResult(true, message);
    }

    private static JsonObject toolResult(boolean isError, String text) {
        final JsonObject content = new JsonObject();
        content.addProperty("type", "text");
        content.addProperty("text", text);
        final JsonArray contentArray = new JsonArray();
        contentArray.add(content);

        final JsonObject result = new JsonObject();
        result.add("content", contentArray);
        result.addProperty("isError", isError);
        return result;
    }

    private static JsonObject resultResponse(JsonElement id, JsonObject result) {
        final JsonObject response = new JsonObject();
        response.addProperty("jsonrpc", "2.0");
        response.add("id", id != null ? id : JsonParser.parseString("null"));
        response.add("result", result);
        return response;
    }

    private static JsonObject errorResponse(JsonElement id, int code, String message) {
        final JsonObject error = new JsonObject();
        error.addProperty("code", code);
        error.addProperty("message", message);

        final JsonObject response = new JsonObject();
        response.addProperty("jsonrpc", "2.0");
        response.add("id", id != null ? id : JsonParser.parseString("null"));
        response.add("error", error);
        return response;
    }

    private static String getString(JsonObject obj, String key) {
        if(obj == null || !obj.has(key)) return null;
        final JsonElement element = obj.get(key);
        if(element == null || element.isJsonNull() || !element.isJsonPrimitive()) return null;
        try {
            return element.getAsString();
        } catch(Exception e) {
            return null;
        }
    }

    private static void sendJson(Context ctx, HttpStatus status, JsonObject body) {
        ctx.status(status).result(GSON.toJson(body));
    }
}
