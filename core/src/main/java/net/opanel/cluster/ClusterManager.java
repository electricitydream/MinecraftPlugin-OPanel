package net.opanel.cluster;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.opanel.OPanel;
import net.opanel.common.OPanelPlayer;
import net.opanel.common.OPanelServer;
import net.opanel.common.features.ProxyClusterFeature;
import net.opanel.config.MapConfiguration;
import net.opanel.config.McpConfiguration;
import net.opanel.exception.StorageWriteException;
import net.opanel.monitor.MonitorData;
import net.opanel.storage.Storage;
import net.opanel.storage.StorageKey;
import net.opanel.time.TPS;
import net.opanel.utils.Utils;
import oshi.SystemInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Centralized management hub/node for the Velocity proxy panel.
 *
 * Hub side subscribes to {@code <prefix>:status} and {@code <prefix>:reply} on Redis,
 * node side publishes {@code <prefix>:status} and subscribes to {@code <prefix>:cmd:<node>}.
 */
public final class ClusterManager {
    public static final int PROTOCOL_VERSION = 1;
    private static final Pattern NODE_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]{1,64}$");
    private static final Gson GSON = new Gson();

    private final OPanel plugin;
    private final SystemInfo systemInfo = new SystemInfo();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(task -> {
        final Thread thread = new Thread(task, "OPanel - Cluster");
        thread.setDaemon(true);
        return thread;
    });

    private volatile ClusterConfig hubConfig;
    private volatile ClusterNodeConfig nodeConfig;
    private volatile ClusterSettings remoteSettings;
    private volatile ClusterSettings hubSettings;

    private volatile ClusterTransport hubTransport;
    private volatile ClusterTransport nodeTransport;
    private volatile ScheduledFuture<?> hubTickTask;
    private volatile ScheduledFuture<?> nodeStatusTask;

    private final ConcurrentHashMap<String, NodeState> nodes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, PingState> pings = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CompletableFuture<JsonObject>> pendingRequests = new ConcurrentHashMap<>();

    private boolean started = false;

    public ClusterManager(OPanel plugin) {
        this.plugin = plugin;
        this.hubConfig = Storage.get().getStoredData(StorageKey.CLUSTER_CONFIG);
        this.nodeConfig = Storage.get().getStoredData(StorageKey.CLUSTER_NODE_CONFIG);
        if(this.hubConfig == null) this.hubConfig = new ClusterConfig();
        if(this.nodeConfig == null) this.nodeConfig = new ClusterNodeConfig();
    }

    public ClusterConfig getHubConfig() {
        return hubConfig;
    }

    public ClusterNodeConfig getNodeConfig() {
        return nodeConfig;
    }

    public boolean isHubSupported() {
        return getProxyFeature() != null;
    }

    private ProxyClusterFeature getProxyFeature() {
        OPanelServer server = plugin.getServer();
        if(server instanceof ProxyClusterFeature feature) return feature;
        return null;
    }

    public synchronized void start() {
        if(started) return;
        started = true;
        applyHub();
        applyNode();
    }

    public synchronized void updateHubConfig(ClusterConfig newConfig) throws StorageWriteException {
        Storage.get().setStoredData(StorageKey.CLUSTER_CONFIG, newConfig);
        hubConfig = newConfig;
        if(started) applyHub();
    }

    public synchronized void updateNodeConfig(ClusterNodeConfig newConfig) throws StorageWriteException {
        Storage.get().setStoredData(StorageKey.CLUSTER_NODE_CONFIG, newConfig);
        nodeConfig = newConfig;
        if(started) applyNode();
    }

    public synchronized void shutdown() {
        started = false;
        stopHub();
        stopNode();
        scheduler.shutdownNow();
    }

    private synchronized void applyHub() {
        stopHub();
        ClusterConfig config = hubConfig;
        if(config == null || !config.enabled) return;
        if(config.redis.host == null || config.redis.host.isBlank()) return;

        hubSettings = null;
        hubTransport = new ClusterTransport(config.redis, List.of("status", "reply", ClusterSettings.CHANNEL_SUFFIX), this::onHubMessage);
        hubTransport.start();
        // Load the cluster settings synchronously so hub-side MCP state is ready right after startup.
        refreshHubSettings(1500);
        hubTickTask = scheduler.scheduleWithFixedDelay(this::tickHub, 1, 1, TimeUnit.SECONDS);
    }

    private synchronized void applyNode() {
        stopNode();
        ClusterNodeConfig config = nodeConfig;
        if(config == null || !config.enabled) return;
        final String nodeName = getNodeName();
        if(!NODE_NAME_PATTERN.matcher(nodeName).matches()) {
            plugin.logger.warn("Cluster node is enabled but the node name is invalid: "+ nodeName);
            return;
        }

        final int interval = Math.max(1, config.interval);
        remoteSettings = null;
        nodeTransport = new ClusterTransport(config.redis, List.of("cmd:"+ nodeName, ClusterSettings.CHANNEL_SUFFIX), this::onNodeMessage);
        nodeTransport.start();
        // Load the cluster settings synchronously so startup-time consumers (e.g. the map renderer) see them.
        refreshRemoteSettings(1500);
        nodeStatusTask = scheduler.scheduleWithFixedDelay(this::publishNodeStatus, 0, interval, TimeUnit.SECONDS);
    }

    private String getNodeName() {
        ClusterNodeConfig config = nodeConfig;
        return config == null || config.node == null ? "" : config.node.trim();
    }

    private void stopHub() {
        if(hubTickTask != null) {
            hubTickTask.cancel(false);
            hubTickTask = null;
        }
        if(hubTransport != null) {
            hubTransport.stop();
            hubTransport = null;
        }
        hubSettings = null;
        pendingRequests.forEach((id, future) -> future.complete(null));
        pendingRequests.clear();
    }

    private void stopNode() {
        if(nodeStatusTask != null) {
            nodeStatusTask.cancel(false);
            nodeStatusTask = null;
        }
        if(nodeTransport != null) {
            nodeTransport.stop();
            nodeTransport = null;
        }
        remoteSettings = null;
    }

    // ------------------------------------------------------------------
    // Hub side
    // ------------------------------------------------------------------

    private void tickHub() {
        final long now = System.currentTimeMillis();
        for(NodeState state : nodes.values()) {
            if(state.connected && now - state.lastSeen > Math.max(5, state.interval) * 3000L) {
                state.connected = false;
            }
        }

        final ProxyClusterFeature feature = getProxyFeature();
        if(feature == null) return;

        try {
            for(ProxyClusterFeature.BackendServer backend : feature.getBackendServers()) {
                final PingState pingState = pings.computeIfAbsent(backend.name(), k -> new PingState());
                if(now - pingState.lastAttemptMs < 5000) continue;
                pingState.lastAttemptMs = now;

                try {
                    final long startNano = System.nanoTime();
                    final CompletableFuture<ProxyClusterFeature.BackendPing> future = feature.ping(backend.name());
                    if(future == null) {
                        pingState.online = false;
                        pingState.error = "No ping response";
                        pingState.updatedAt = now;
                        continue;
                    }
                    future.whenComplete((ping, error) -> {
                        pingState.latencyMs = (System.nanoTime() - startNano) / 1_000_000L;
                        pingState.updatedAt = System.currentTimeMillis();
                        if(error != null || ping == null) {
                            pingState.online = false;
                            pingState.error = error != null ? clusterError(error) : "Timeout";
                        } else {
                            pingState.online = true;
                            pingState.error = null;
                            pingState.ping = ping;
                        }
                    });
                } catch(Exception e) {
                    pingState.online = false;
                    pingState.error = clusterError(e);
                    pingState.updatedAt = now;
                }
            }
        } catch(Exception ignored) {
            // Keep ticking even if the platform backend list throws.
        }
    }

    private static String clusterError(Throwable t) {
        return t.getMessage() != null && !t.getMessage().isBlank() ? t.getMessage() : t.getClass().getSimpleName();
    }

    private void onHubMessage(String channel, String message) {
        final String prefix = hubConfig.redis.prefix + ":";
        final String suffix = channel.startsWith(prefix) ? channel.substring(prefix.length()) : channel;
        try {
            if(ClusterSettings.CHANNEL_SUFFIX.equals(suffix)) {
                final ClusterSettings settings = ClusterSettings.fromJson(message);
                if(settings != null) {
                    hubSettings = settings;
                }
                return;
            }

            final JsonObject obj = JsonParser.parseString(message).getAsJsonObject();
            if(!obj.has("protocol") || obj.get("protocol").getAsInt() != PROTOCOL_VERSION) return;

            if("status".equals(suffix)) {
                handleNodeStatus(obj);
            } else if("reply".equals(suffix)) {
                handleNodeReply(obj);
            }
        } catch(JsonParseException ignored) {
        } catch(Exception e) {
            e.printStackTrace();
        }
    }

    private void handleNodeStatus(JsonObject obj) {
        final String name = getString(obj, "node");
        if(name == null || !NODE_NAME_PATTERN.matcher(name).matches()) return;

        final NodeState state = nodes.computeIfAbsent(name, k -> new NodeState());
        state.connected = true;
        state.lastSeen = System.currentTimeMillis();
        if(obj.has("interval") && obj.get("interval").isJsonPrimitive()) {
            try {
                state.interval = Math.max(1, obj.get("interval").getAsInt());
            } catch(Exception ignored) {
            }
        }
        state.serverType = getString(obj, "serverType");
        state.opanelVersion = getString(obj, "opanelVersion");
        state.mcVersion = getString(obj, "mcVersion");
        if(obj.has("data") && obj.get("data").isJsonObject()) {
            state.snapshot = GSON.fromJson(obj.get("data"), ClusterSnapshot.class);
        }
    }

    private void handleNodeReply(JsonObject obj) {
        final String id = getString(obj, "id");
        if(id == null) return;
        final CompletableFuture<JsonObject> future = pendingRequests.remove(id);
        if(future != null) future.complete(obj);
    }

    private static String getString(JsonObject obj, String key) {
        if(!obj.has(key) || obj.get(key).isJsonNull()) return null;
        try {
            return obj.get(key).getAsString();
        } catch(Exception e) {
            return null;
        }
    }

    public boolean isHubConnected() {
        final ClusterTransport transport = hubTransport;
        return transport != null && transport.isConnected();
    }

    public HashMap<String, Object> getOverview() {
        final HashMap<String, Object> obj = new HashMap<>();
        final ClusterConfig config = hubConfig;
        final ClusterTransport transport = hubTransport;
        final HashMap<String, Object> redis = new HashMap<>();
        redis.put("connected", transport != null && transport.isConnected());
        redis.put("error", transport != null ? transport.getLastError() : null);

        obj.put("enabled", config != null && config.enabled);
        obj.put("hubSupported", isHubSupported());
        obj.put("redis", redis);

        final ClusterNodeConfig nodeConfigSnapshot = nodeConfig;
        final ClusterTransport nodeTransportSnapshot = nodeTransport;
        final HashMap<String, Object> node = new HashMap<>();
        node.put("enabled", nodeConfigSnapshot != null && nodeConfigSnapshot.enabled);
        node.put("name", getNodeName());
        node.put("interval", nodeConfigSnapshot != null ? Math.max(1, nodeConfigSnapshot.interval) : 5);
        node.put("connected", nodeTransportSnapshot != null && nodeTransportSnapshot.isConnected());
        node.put("error", nodeTransportSnapshot != null ? nodeTransportSnapshot.getLastError() : null);
        obj.put("node", node);

        obj.put("servers", getServersSummary());
        return obj;
    }

    public List<HashMap<String, Object>> getServersSummary() {
        final List<HashMap<String, Object>> servers = new ArrayList<>();
        final Set<String> seen = new HashSet<>();

        final ProxyClusterFeature feature = getProxyFeature();
        if(feature != null) {
            try {
                for(ProxyClusterFeature.BackendServer backend : feature.getBackendServers()) {
                    seen.add(backend.name());
                    servers.add(buildServerEntry(backend.name(), backend.host(), backend.port(), backend.proxyPlayerCount()));
                }
            } catch(Exception ignored) {
            }
        }
        for(String name : nodes.keySet()) {
            if(seen.contains(name)) continue;
            servers.add(buildServerEntry(name, null, 0, null));
        }
        return servers;
    }

    private HashMap<String, Object> buildServerEntry(String name, String host, int port, Integer proxyPlayerCount) {
        final HashMap<String, Object> entry = new HashMap<>();
        entry.put("name", name);
        entry.put("host", host);
        entry.put("port", port);
        entry.put("proxyPlayerCount", proxyPlayerCount);

        final PingState pingState = pings.get(name);
        if(pingState != null && pingState.updatedAt > 0) {
            final HashMap<String, Object> ping = new HashMap<>();
            ping.put("online", pingState.online);
            ping.put("latencyMs", pingState.latencyMs);
            ping.put("updatedAt", pingState.updatedAt);
            if(pingState.online && pingState.ping != null) {
                ping.put("version", pingState.ping.version());
                ping.put("onlinePlayers", pingState.ping.onlinePlayers());
                ping.put("maxPlayers", pingState.ping.maxPlayers());
                ping.put("motd", pingState.ping.motd() != null ? Utils.stringToBase64(pingState.ping.motd()) : null);
                ping.put("samplePlayers", pingState.ping.samplePlayers());
            } else if(pingState.error != null) {
                ping.put("error", pingState.error);
            }
            entry.put("ping", ping);
        } else {
            entry.put("ping", null);
        }

        final NodeState state = nodes.get(name);
        entry.put("node", state != null ? state.toMap() : null);
        return entry;
    }

    public boolean hasServer(String name) {
        for(HashMap<String, Object> entry : getServersSummary()) {
            if(name.equals(entry.get("name"))) return true;
        }
        return false;
    }

    public boolean isNodeConnected(String name) {
        final NodeState state = nodes.get(name);
        return state != null && state.connected;
    }

    public HashMap<String, Object> getServerDetail(String name) {
        HashMap<String, Object> entry = null;
        for(HashMap<String, Object> candidate : getServersSummary()) {
            if(name.equals(candidate.get("name"))) {
                entry = candidate;
                break;
            }
        }
        if(entry == null) return null;

        final NodeState state = nodes.get(name);
        if(state != null && state.connected) {
            try {
                final JsonObject request = new JsonObject();
                request.addProperty("type", "request");
                request.addProperty("kind", "players");
                final JsonObject reply = sendToNode(name, request, 2500).get(3, TimeUnit.SECONDS);
                if(reply != null && reply.has("players") && reply.get("players").isJsonArray()) {
                    state.playersCache = reply.get("players");
                    state.playersUpdatedAt = System.currentTimeMillis();
                }
            } catch(Exception ignored) {
            }
        }
        entry.put("players", state != null ? state.playersCache : null);
        return entry;
    }

    public CompletableFuture<JsonObject> sendCommand(String name, String command) {
        final JsonObject message = new JsonObject();
        message.addProperty("type", "command");
        message.addProperty("command", command);
        return sendToNode(name, message, 5000);
    }

    public CompletableFuture<JsonObject> sendAction(String name, String action) {
        final JsonObject message = new JsonObject();
        message.addProperty("type", "action");
        message.addProperty("action", action);
        return sendToNode(name, message, 5000);
    }

    public CompletableFuture<JsonObject> sendChat(String name, String text) {
        final JsonObject message = new JsonObject();
        message.addProperty("type", "chat");
        message.addProperty("text", text);
        return sendToNode(name, message, 5000);
    }

    // ------------------------------------------------------------------
    // Cluster settings document (Redis <prefix>:settings)
    // ------------------------------------------------------------------

    public ClusterSettings loadClusterSettings() {
        final ClusterTransport transport = hubTransport;
        if(transport == null) return null;
        final ClusterSettings settings = ClusterSettings.fromJson(transport.get(ClusterSettings.CHANNEL_SUFFIX, 3000));
        if(settings != null) {
            hubSettings = settings;
        }
        return settings;
    }

    public boolean saveClusterSettings(ClusterSettings settings) {
        final ClusterTransport transport = hubTransport;
        if(transport == null) return false;
        final String json = settings.toJson();
        if(!transport.set(ClusterSettings.CHANNEL_SUFFIX, json, 3000)) return false;
        transport.publish(ClusterSettings.CHANNEL_SUFFIX, json);
        hubSettings = settings;
        return true;
    }

    private static boolean isApplyToHub(JsonObject mcpSection) {
        final Boolean apply = ClusterSettings.getBoolean(mcpSection, "applyToHub");
        return apply == null || apply;
    }

    /** Merged cluster settings section that applies to the hub itself (defaults only), or null. */
    private JsonObject getHubEffectiveSection(String section) {
        final ClusterConfig config = hubConfig;
        if(config == null || !config.enabled) return null;
        if(!isHubSupported()) return null;
        final ClusterSettings settings = hubSettings;
        if(settings == null) return null;
        return settings.sectionForNode(null, section);
    }

    private void refreshHubSettings(int timeoutMs) {
        final ClusterTransport transport = hubTransport;
        if(transport == null) return;
        try {
            final String raw = transport.get(ClusterSettings.CHANNEL_SUFFIX, timeoutMs);
            if(raw == null) return;
            final ClusterSettings settings = ClusterSettings.fromJson(raw);
            if(settings != null) hubSettings = settings;
        } catch(Exception ignored) {
        }
    }

    /** Merged cluster settings section for this node, or null when the node is not using cluster settings. */
    public JsonObject getEffectiveSection(String section) {
        final ClusterNodeConfig config = nodeConfig;
        if(config == null || !config.enabled) return null;
        final ClusterSettings settings = remoteSettings;
        if(settings == null) return null;
        return settings.sectionForNode(getNodeName(), section);
    }

    public boolean isSectionOverridden(String section) {
        final JsonObject sectionObj = getEffectiveSection(section);
        if(sectionObj != null && sectionObj.size() > 0) return true;
        if(ClusterSettings.SECTION_MCP.equals(section)) {
            final JsonObject hubSection = getHubEffectiveSection(section);
            return hubSection != null && hubSection.size() > 0 && isApplyToHub(hubSection);
        }
        return false;
    }

    /** Effective MCP configuration: cluster settings override the local file field by field. */
    public McpConfiguration getEffectiveMcpConfig() {
        final McpConfiguration local = Storage.get().getStoredData(StorageKey.MCP_CONFIG);
        JsonObject section = getEffectiveSection(ClusterSettings.SECTION_MCP);
        if(section == null || section.size() == 0) {
            final JsonObject hubSection = getHubEffectiveSection(ClusterSettings.SECTION_MCP);
            if(hubSection != null && hubSection.size() > 0 && isApplyToHub(hubSection)) {
                section = hubSection;
            }
        }
        if(section == null || section.size() == 0) return local;

        final Boolean enabled = ClusterSettings.getBoolean(section, "enabled");
        final String accessToken = ClusterSettings.getString(section, "accessToken");
        final McpConfiguration effective = new McpConfiguration(enabled != null ? enabled : (local != null && local.enabled));
        effective.accessToken = accessToken != null ? accessToken : (local != null ? local.accessToken : null);
        return effective;
    }

    /** Effective map rendering switch: cluster settings override the local file. */
    public boolean isMapEnabledEffective() {
        final JsonObject section = getEffectiveSection(ClusterSettings.SECTION_MAP);
        if(section != null) {
            final Boolean enabled = ClusterSettings.getBoolean(section, "enabled");
            if(enabled != null) return enabled;
        }
        final MapConfiguration local = Storage.get().getStoredData(StorageKey.MAP_CONFIG);
        return local != null && local.enabled;
    }

    private void refreshRemoteSettings(int timeoutMs) {
        final ClusterTransport transport = nodeTransport;
        if(transport == null) return;
        try {
            final String raw = transport.get(ClusterSettings.CHANNEL_SUFFIX, timeoutMs);
            if(raw == null) return;
            final ClusterSettings settings = ClusterSettings.fromJson(raw);
            if(settings != null) remoteSettings = settings;
        } catch(Exception ignored) {
        }
    }

    public void requestRefresh(String name) {
        final NodeState state = nodes.get(name);
        if(state == null || !state.connected) return;

        final JsonObject statusRequest = new JsonObject();
        statusRequest.addProperty("type", "request");
        statusRequest.addProperty("kind", "status");
        sendToNode(name, statusRequest, 1000);

        final JsonObject playersRequest = new JsonObject();
        playersRequest.addProperty("type", "request");
        playersRequest.addProperty("kind", "players");
        sendToNode(name, playersRequest, 2500).thenAccept(reply -> {
            if(reply != null && reply.has("players") && reply.get("players").isJsonArray()) {
                state.playersCache = reply.get("players");
                state.playersUpdatedAt = System.currentTimeMillis();
            }
        });
    }

    private CompletableFuture<JsonObject> sendToNode(String name, JsonObject message, long timeoutMs) {
        final ClusterTransport transport = hubTransport;
        if(transport == null || hubConfig == null || !hubConfig.enabled) {
            return CompletableFuture.completedFuture(null);
        }
        final NodeState state = nodes.get(name);
        if(state == null || !state.connected) {
            return CompletableFuture.completedFuture(null);
        }

        final String id = UUID.randomUUID().toString();
        message.addProperty("protocol", PROTOCOL_VERSION);
        message.addProperty("id", id);

        final CompletableFuture<JsonObject> future = new CompletableFuture<>();
        pendingRequests.put(id, future);
        transport.publish("cmd:"+ name, GSON.toJson(message));
        try {
            scheduler.schedule(() -> {
                if(pendingRequests.remove(id) != null) {
                    future.complete(null);
                }
            }, timeoutMs, TimeUnit.MILLISECONDS);
        } catch(Exception e) {
            pendingRequests.remove(id);
            future.complete(null);
        }
        return future;
    }

    // ------------------------------------------------------------------
    // Node side
    // ------------------------------------------------------------------

    private void publishNodeStatus() {
        final ClusterTransport transport = nodeTransport;
        final ClusterNodeConfig config = nodeConfig;
        if(transport == null || config == null || !config.enabled) return;

        if(remoteSettings == null && transport.isConnected()) {
            refreshRemoteSettings(1500);
        }

        try {
            final OPanelServer server = plugin.getServer();
            if(server == null) return;

            final JsonObject message = new JsonObject();
            message.addProperty("protocol", PROTOCOL_VERSION);
            message.addProperty("node", getNodeName());
            message.addProperty("ts", System.currentTimeMillis());
            message.addProperty("interval", Math.max(1, config.interval));
            message.addProperty("serverType", server.getServerType().getName());
            message.addProperty("opanelVersion", OPanel.VERSION);
            message.addProperty("mcVersion", server.getVersion());
            message.add("data", GSON.toJsonTree(buildSnapshot(server)));
            transport.publish("status", GSON.toJson(message));
        } catch(Exception e) {
            plugin.logger.warn("Failed to publish cluster status: "+ e.getMessage());
        }
    }

    private ClusterSnapshot buildSnapshot(OPanelServer server) {
        final ClusterSnapshot snapshot = new ClusterSnapshot();
        try {
            final String motd = server.getMotd();
            snapshot.motd = motd != null ? Utils.stringToBase64(motd) : null;
        } catch(Exception ignored) {
        }
        snapshot.mcVersion = server.getVersion();
        snapshot.port = server.getPort();
        snapshot.maxPlayerCount = server.getMaxPlayerCount();
        snapshot.whitelist = server.isWhitelistEnabled();
        snapshot.uptime = plugin.getUptimer().getCurrent();
        snapshot.ingameTime = server.getIngameTime();
        snapshot.mspt = TPS.getRecentMSPT();

        final MonitorData monitorData = plugin.getMonitorManager().getSnapshot();
        if(monitorData != null) {
            final ClusterSnapshot.Monitor monitor = new ClusterSnapshot.Monitor();
            monitor.cpu = monitorData.cpu();
            monitor.memory = monitorData.memory();
            monitor.jvmMemory = monitorData.jvmMemory();
            monitor.tps = monitorData.tps();
            monitor.networkUpload = monitorData.networkUpload();
            monitor.networkDownload = monitorData.networkDownload();
            monitor.diskRead = monitorData.diskRead();
            monitor.diskWrite = monitorData.diskWrite();
            snapshot.monitor = monitor;
        }

        final List<OPanelPlayer> onlinePlayers = server.getOnlinePlayers();
        if(onlinePlayers != null) {
            snapshot.playerCount = onlinePlayers.size();
            for(OPanelPlayer player : onlinePlayers) {
                snapshot.playerSample.add(new ClusterSnapshot.PlayerSample(player.getName(), player.getUUID()));
            }
        }

        try {
            final ClusterSnapshot.SystemInfo system = new ClusterSnapshot.SystemInfo();
            system.os = systemInfo.getOperatingSystem().toString();
            system.arch = System.getProperty("os.arch");
            system.cpuName = systemInfo.getHardware().getProcessor().getProcessorIdentifier().getName().trim();
            system.cpuCore = systemInfo.getHardware().getProcessor().getPhysicalProcessorCount();
            system.cpuThread = systemInfo.getHardware().getProcessor().getLogicalProcessorCount();
            system.memory = systemInfo.getHardware().getMemory().getTotal();
            system.jvmMemory = Runtime.getRuntime().maxMemory();
            system.java = System.getProperty("java.version");
            snapshot.system = system;
        } catch(Exception ignored) {
        }
        return snapshot;
    }

    private void onNodeMessage(String channel, String message) {
        final ClusterTransport transport = nodeTransport;
        if(transport != null && channel.equals(transport.channelName(ClusterSettings.CHANNEL_SUFFIX))) {
            final ClusterSettings settings = ClusterSettings.fromJson(message);
            if(settings != null) {
                remoteSettings = settings;
            }
            return;
        }
        onNodeCommand(channel, message);
    }

    private void onNodeCommand(String channel, String message) {
        try {
            final JsonObject obj = JsonParser.parseString(message).getAsJsonObject();
            if(!obj.has("protocol") || obj.get("protocol").getAsInt() != PROTOCOL_VERSION) return;

            final String type = getString(obj, "type");
            final String id = getString(obj, "id");
            if(type == null) return;

            switch(type) {
                case "command": {
                    final String command = getString(obj, "command");
                    if(command == null || command.isBlank()) {
                        publishNodeReply(id, false, "Command is missing.", null);
                        return;
                    }
                    try {
                        plugin.getServer().sendServerCommand(command);
                        publishNodeReply(id, true, null, null);
                    } catch(Exception e) {
                        publishNodeReply(id, false, clusterError(e), null);
                    }
                    break;
                }
                case "chat": {
                    final String text = getString(obj, "text");
                    if(text == null || text.isBlank() || text.length() > 512 || text.contains("\n") || text.contains("\r")) {
                        publishNodeReply(id, false, "Text is invalid.", null);
                        return;
                    }
                    try {
                        plugin.getServer().sendServerChat(text);
                        publishNodeReply(id, true, null, null);
                    } catch(Exception e) {
                        publishNodeReply(id, false, clusterError(e), null);
                    }
                    break;
                }
                case "action": {
                    final String action = getString(obj, "action");
                    if(action == null) {
                        publishNodeReply(id, false, "Action is missing.", null);
                        return;
                    }
                    switch(action) {
                        case "reload": {
                            try {
                                plugin.getServer().reload();
                                publishNodeReply(id, true, null, null);
                            } catch(Exception e) {
                                publishNodeReply(id, false, clusterError(e), null);
                            }
                            break;
                        }
                        case "restart": {
                            publishNodeReply(id, true, null, null);
                            plugin.getServer().restart(plugin.getConfig().serverRestartDelay);
                            break;
                        }
                        case "stop": {
                            publishNodeReply(id, true, null, null);
                            plugin.getServer().stop();
                            break;
                        }
                        default:
                            publishNodeReply(id, false, "Unknown action.", null);
                    }
                    break;
                }
                case "request": {
                    final String kind = getString(obj, "kind");
                    if("players".equals(kind)) {
                        final JsonObject extra = new JsonObject();
                        extra.add("players", GSON.toJsonTree(buildPlayers()));
                        publishNodeReply(id, true, null, extra);
                    } else if("status".equals(kind)) {
                        publishNodeStatus();
                    }
                    break;
                }
                default:
                    // Ignore unknown frames
            }
        } catch(Exception e) {
            e.printStackTrace();
        }
    }

    private List<HashMap<String, Object>> buildPlayers() {
        final OPanelServer server = plugin.getServer();
        final List<HashMap<String, Object>> players = new ArrayList<>();
        final boolean whitelistEnabled = server.isWhitelistEnabled();
        List<String> whitelistedNames;
        try {
            whitelistedNames = server.getWhitelist().getNames();
        } catch(Exception e) {
            whitelistedNames = List.of();
        }
        for(OPanelPlayer player : server.getPlayers()) {
            players.add(player.serialize(whitelistEnabled, whitelistedNames, null));
        }
        return players;
    }

    private void publishNodeReply(String id, boolean ok, String error, JsonObject extra) {
        final ClusterTransport transport = nodeTransport;
        if(transport == null) return;

        final JsonObject reply = new JsonObject();
        reply.addProperty("protocol", PROTOCOL_VERSION);
        reply.addProperty("node", getNodeName());
        if(id != null) reply.addProperty("id", id);
        reply.addProperty("ok", ok);
        if(error != null) reply.addProperty("error", error);
        if(extra != null) {
            for(Map.Entry<String, JsonElement> entry : extra.entrySet()) {
                reply.add(entry.getKey(), entry.getValue());
            }
        }
        transport.publish("reply", GSON.toJson(reply));
    }

    private static class NodeState {
        volatile boolean connected;
        volatile long lastSeen;
        volatile int interval = 5;
        volatile String serverType;
        volatile String opanelVersion;
        volatile String mcVersion;
        volatile ClusterSnapshot snapshot;
        volatile JsonElement playersCache;
        volatile long playersUpdatedAt;

        HashMap<String, Object> toMap() {
            final HashMap<String, Object> map = new HashMap<>();
            map.put("connected", connected);
            map.put("lastSeen", lastSeen);
            map.put("interval", interval);
            map.put("serverType", serverType);
            map.put("opanelVersion", opanelVersion);
            map.put("mcVersion", mcVersion);
            map.put("snapshot", snapshot);
            return map;
        }
    }

    private static class PingState {
        volatile long lastAttemptMs;
        volatile long updatedAt;
        volatile boolean online;
        volatile String error;
        volatile long latencyMs;
        volatile ProxyClusterFeature.BackendPing ping;
    }
}
