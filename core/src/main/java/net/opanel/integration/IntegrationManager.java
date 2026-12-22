package net.opanel.integration;

import net.opanel.OPanel;
import net.opanel.common.OPanelPlugin;
import net.opanel.common.OPanelServer;
import net.opanel.common.ServerType;
import net.opanel.common.features.PluginAccessFeature;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * Server plugin integrations shown in the "Integrations" sidebar.
 *
 * <p>Only plugin-capable platforms (Bukkit-family + Velocity) are supported; mod platforms
 * (Fabric / Forge / NeoForge) are excluded.</p>
 */
public final class IntegrationManager {
    public record IntegrationDef(String id, String name, String pluginName) {}

    private static final List<IntegrationDef> DEFINITIONS = List.of(
            new IntegrationDef("luckperms", "LuckPerms", "LuckPerms"),
            new IntegrationDef("spark", "Spark", "spark"),
            new IntegrationDef("plan", "Plan", "Plan"),
            new IntegrationDef("litebans", "LiteBans", "LiteBans")
    );

    private static final long LP_TIMEOUT_SECONDS = 10;

    private IntegrationManager() {}

    public static boolean isSupportedPlatform(OPanelServer server) {
        if(server == null) return false;
        final ServerType type = server.getServerType();
        return type == ServerType.VELOCITY || type.isPaperSeries();
    }

    public static List<HashMap<String, Object>> list(OPanel plugin) {
        final List<HashMap<String, Object>> out = new ArrayList<>();
        final List<OPanelPlugin> plugins = getPlugins(plugin);
        if(plugins == null) return out;
        for(IntegrationDef def : DEFINITIONS) {
            out.add(baseEntry(plugins, def));
        }
        return out;
    }

    public static HashMap<String, Object> detail(OPanel plugin, String id) {
        IntegrationDef def = null;
        for(IntegrationDef candidate : DEFINITIONS) {
            if(candidate.id().equals(id)) {
                def = candidate;
                break;
            }
        }
        if(def == null) return null;

        final List<OPanelPlugin> plugins = getPlugins(plugin);
        if(plugins == null) return null;

        final HashMap<String, Object> entry = baseEntry(plugins, def);
        if(Boolean.TRUE.equals(entry.get("installed"))) {
            try {
                switch(def.id()) {
                    case "luckperms" -> entry.put("data", collectLuckPerms(plugin));
                    case "spark" -> entry.put("data", collectSpark(plugin));
                    default -> {}
                }
            } catch(Throwable t) {
                entry.put("error", errorMessage(t));
            }
        }
        return entry;
    }

    /* ================= LuckPerms mutations ================= */

    public static void createLuckPermsGroup(OPanel plugin, String name) throws Exception {
        final LuckPermsHandle lp = LuckPermsHandle.create(plugin);
        lp.await(lp.groupManagerApi.getMethod("createAndLoadGroup", String.class).invoke(lp.groupManager, name));
    }

    public static void deleteLuckPermsGroup(OPanel plugin, String name) throws Exception {
        final LuckPermsHandle lp = LuckPermsHandle.create(plugin);
        final Object group = lp.loadGroup(name);
        lp.await(lp.groupManagerApi.getMethod("deleteGroup", lp.groupApi).invoke(lp.groupManager, group));
    }

    public static void addLuckPermsNode(OPanel plugin, String groupName, String key, boolean value) throws Exception {
        final LuckPermsHandle lp = LuckPermsHandle.create(plugin);
        final Object group = lp.loadGroup(groupName);
        final Object node = lp.buildNode(key, value);
        lp.nodeMapApi.getMethod("add", lp.nodeApi).invoke(lp.data(group), node);
        lp.saveGroup(group);
    }

    public static void removeLuckPermsNode(OPanel plugin, String groupName, String key, boolean value) throws Exception {
        final LuckPermsHandle lp = LuckPermsHandle.create(plugin);
        final Object group = lp.loadGroup(groupName);
        Object target = null;
        for(Object node : lp.nodesOf(group)) {
            final String nodeKey = (String) lp.nodeApi.getMethod("getKey").invoke(node);
            final boolean nodeValue = (Boolean) lp.nodeApi.getMethod("getValue").invoke(node);
            if(key.equals(nodeKey) && nodeValue == value) {
                target = node;
                break;
            }
        }
        if(target == null) throw new IllegalArgumentException("Permission node not found.");
        lp.nodeMapApi.getMethod("remove", lp.nodeApi).invoke(lp.data(group), target);
        lp.saveGroup(group);
    }

    /* ================= Collectors ================= */

    private static HashMap<String, Object> collectLuckPerms(OPanel plugin) throws Exception {
        final LuckPermsHandle lp = LuckPermsHandle.create(plugin);

        final List<HashMap<String, Object>> groups = new ArrayList<>();
        final Collection<?> loadedGroups = (Collection<?>) lp.groupManagerApi.getMethod("getLoadedGroups").invoke(lp.groupManager);
        for(Object group : loadedGroups) {
            final HashMap<String, Object> g = new HashMap<>();
            g.put("name", lp.groupName(group));
            final Object weight = lp.groupApi.getMethod("getWeight").invoke(group);
            if(weight instanceof OptionalInt optionalWeight && optionalWeight.isPresent()) {
                g.put("weight", optionalWeight.getAsInt());
            }
            final List<HashMap<String, Object>> nodes = new ArrayList<>();
            for(Object node : lp.nodesOf(group)) {
                final HashMap<String, Object> n = new HashMap<>();
                n.put("key", lp.nodeApi.getMethod("getKey").invoke(node));
                n.put("value", lp.nodeApi.getMethod("getValue").invoke(node));
                nodes.add(n);
            }
            g.put("nodeCount", nodes.size());
            g.put("nodes", nodes);
            groups.add(g);
        }

        final List<HashMap<String, Object>> users = new ArrayList<>();
        final Collection<?> loadedUsers = (Collection<?>) lp.userManagerApi.getMethod("getLoadedUsers").invoke(lp.userManager);
        for(Object user : loadedUsers) {
            if(users.size() >= 200) break;
            final HashMap<String, Object> u = new HashMap<>();
            try {
                u.put("name", lp.userApi.getMethod("getUsername").invoke(user));
            } catch(Exception ignored) {
            }
            try {
                u.put("uuid", String.valueOf(lp.userApi.getMethod("getUniqueId").invoke(user)));
            } catch(Exception ignored) {
            }
            try {
                u.put("primaryGroup", lp.userApi.getMethod("getPrimaryGroup").invoke(user));
            } catch(Exception ignored) {
            }
            users.add(u);
        }

        final HashMap<String, Object> data = new HashMap<>();
        data.put("groups", groups);
        data.put("users", users);
        data.put("userCount", users.size());
        return data;
    }

    private static HashMap<String, Object> collectSpark(OPanel plugin) throws Exception {
        final OPanelServer server = plugin.getServer();
        if(!(server instanceof PluginAccessFeature access)) {
            throw new IllegalStateException("Plugin access is not supported on this platform.");
        }
        final ClassLoader cl = access.getPluginClassLoader("spark");
        if(cl == null) throw new IllegalStateException("Spark class loader is not available.");

        final Class<?> providerClass = Class.forName("me.lucko.spark.api.SparkProvider", true, cl);
        final Object spark = providerClass.getMethod("get").invoke(null);
        final Class<?> sparkApi = Class.forName("me.lucko.spark.api.Spark", true, cl);
        final Class<?> doubleStatisticApi = Class.forName("me.lucko.spark.api.statistic.types.DoubleStatistic", true, cl);
        final Class<?> genericStatisticApi = Class.forName("me.lucko.spark.api.statistic.types.GenericStatistic", true, cl);
        final Class<?> averageInfoApi = Class.forName("me.lucko.spark.api.statistic.misc.DoubleAverageInfo", true, cl);

        final HashMap<String, Object> data = new HashMap<>();

        final Object tpsStatistic = sparkApi.getMethod("tps").invoke(spark);
        if(tpsStatistic != null) {
            final Class<?> windowApi = Class.forName("me.lucko.spark.api.statistic.StatisticWindow$TicksPerSecond", true, cl);
            final Method poll = findPollMethod(doubleStatisticApi);
            final LinkedHashMap<String, Object> tps = new LinkedHashMap<>();
            for(Object constant : windowApi.getEnumConstants()) {
                tps.put(((Enum<?>) constant).name(), poll.invoke(tpsStatistic, constant));
            }
            data.put("tps", tps);
        }

        final Object msptStatistic = sparkApi.getMethod("mspt").invoke(spark);
        if(msptStatistic != null) {
            final Class<?> windowApi = Class.forName("me.lucko.spark.api.statistic.StatisticWindow$MillisPerTick", true, cl);
            final Method poll = findPollMethod(genericStatisticApi);
            final Method mean = averageInfoApi.getMethod("mean");
            final Method max = averageInfoApi.getMethod("max");
            final Method min = averageInfoApi.getMethod("min");
            final Method p95 = averageInfoApi.getMethod("percentile95th");
            final LinkedHashMap<String, Object> mspt = new LinkedHashMap<>();
            for(Object constant : windowApi.getEnumConstants()) {
                final Object info = poll.invoke(msptStatistic, constant);
                final LinkedHashMap<String, Object> window = new LinkedHashMap<>();
                window.put("mean", mean.invoke(info));
                window.put("max", max.invoke(info));
                window.put("min", min.invoke(info));
                window.put("p95", p95.invoke(info));
                mspt.put(((Enum<?>) constant).name(), window);
            }
            data.put("mspt", mspt);
        }

        try {
            final Object cpuStatistic = sparkApi.getMethod("cpuProcess").invoke(spark);
            if(cpuStatistic != null) {
                final Class<?> windowApi = Class.forName("me.lucko.spark.api.statistic.StatisticWindow$CpuUsage", true, cl);
                final Method poll = findPollMethod(doubleStatisticApi);
                final LinkedHashMap<String, Object> cpu = new LinkedHashMap<>();
                for(Object constant : windowApi.getEnumConstants()) {
                    cpu.put(((Enum<?>) constant).name(), poll.invoke(cpuStatistic, constant));
                }
                data.put("cpuProcess", cpu);
            }
        } catch(Throwable ignored) {
        }

        return data;
    }

    private static Method findPollMethod(Class<?> statisticApi) throws NoSuchMethodException {
        for(Method method : statisticApi.getMethods()) {
            if(method.getName().equals("poll") && method.getParameterCount() == 1) {
                return method;
            }
        }
        throw new NoSuchMethodException(statisticApi.getSimpleName() + "#poll");
    }

    /* ================= Helpers ================= */

    private static HashMap<String, Object> baseEntry(List<OPanelPlugin> plugins, IntegrationDef def) {
        final OPanelPlugin found = findPlugin(plugins, def);
        final HashMap<String, Object> entry = new HashMap<>();
        entry.put("id", def.id());
        entry.put("name", def.name());
        entry.put("installed", found != null);
        if(found != null) {
            entry.put("version", found.version());
            entry.put("description", found.description());
            entry.put("website", found.website());
            entry.put("authors", found.authors());
            entry.put("enabled", found.enabled());
            entry.put("loaded", found.loaded());
        }
        return entry;
    }

    private static List<OPanelPlugin> getPlugins(OPanel plugin) {
        final OPanelServer server = plugin.getServer();
        if(!isSupportedPlatform(server)) return null;
        try {
            return server.getPlugins();
        } catch(Exception e) {
            return null;
        }
    }

    private static OPanelPlugin findPlugin(List<OPanelPlugin> plugins, IntegrationDef def) {
        for(OPanelPlugin plugin : plugins) {
            if(plugin == null || plugin.name() == null) continue;
            if(plugin.name().equalsIgnoreCase(def.pluginName()) || plugin.name().equalsIgnoreCase(def.id())) {
                return plugin;
            }
        }
        return null;
    }

    public static String errorMessage(Throwable t) {
        Throwable cause = t;
        while((cause instanceof ExecutionException || cause instanceof java.lang.reflect.InvocationTargetException)
                && cause.getCause() != null) {
            cause = cause.getCause();
        }
        final String message = cause.getMessage();
        if(message != null && !message.isBlank()) return message;
        return cause.getClass().getSimpleName();
    }

    /* ================= LuckPerms reflective handle ================= */

    private static final class LuckPermsHandle {
        final Class<?> groupManagerApi;
        final Class<?> userManagerApi;
        final Class<?> groupApi;
        final Class<?> permissionHolderApi;
        final Class<?> userApi;
        final Class<?> nodeApi;
        final Class<?> nodeMapApi;
        final Class<?> nodeBuilderApi;
        final Object groupManager;
        final Object userManager;

        private LuckPermsHandle(ClassLoader cl, Object luckPerms) throws Exception {
            final Class<?> lpApi = Class.forName("net.luckperms.api.LuckPerms", true, cl);
            this.groupManagerApi = Class.forName("net.luckperms.api.model.group.GroupManager", true, cl);
            this.userManagerApi = Class.forName("net.luckperms.api.model.user.UserManager", true, cl);
            this.groupApi = Class.forName("net.luckperms.api.model.group.Group", true, cl);
            this.permissionHolderApi = Class.forName("net.luckperms.api.model.PermissionHolder", true, cl);
            this.userApi = Class.forName("net.luckperms.api.model.user.User", true, cl);
            this.nodeApi = Class.forName("net.luckperms.api.node.Node", true, cl);
            this.nodeMapApi = Class.forName("net.luckperms.api.model.data.NodeMap", true, cl);
            this.nodeBuilderApi = Class.forName("net.luckperms.api.node.NodeBuilder", true, cl);
            this.groupManager = lpApi.getMethod("getGroupManager").invoke(luckPerms);
            this.userManager = lpApi.getMethod("getUserManager").invoke(luckPerms);
        }

        static LuckPermsHandle create(OPanel plugin) throws Exception {
            final OPanelServer server = plugin.getServer();
            if(!(server instanceof PluginAccessFeature access)) {
                throw new IllegalStateException("Plugin access is not supported on this platform.");
            }
            final ClassLoader cl = access.getPluginClassLoader("LuckPerms");
            if(cl == null) throw new IllegalStateException("LuckPerms class loader is not available.");
            final Class<?> providerClass = Class.forName("net.luckperms.api.LuckPermsProvider", true, cl);
            final Object luckPerms = providerClass.getMethod("get").invoke(null);
            if(luckPerms == null) throw new IllegalStateException("LuckPerms API provider is not available.");
            return new LuckPermsHandle(cl, luckPerms);
        }

        Object await(Object future) throws Exception {
            if(future instanceof CompletableFuture<?> completable) {
                return completable.get(LP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            }
            return future;
        }

        Object loadGroup(String name) throws Exception {
            final Object future = groupManagerApi.getMethod("loadGroup", String.class).invoke(groupManager, name);
            final Object result = await(future);
            final Optional<?> optional = (Optional<?>) result;
            if(optional == null || optional.isEmpty()) {
                throw new IllegalArgumentException("Group not found: " + name);
            }
            return optional.get();
        }

        void saveGroup(Object group) throws Exception {
            await(groupManagerApi.getMethod("saveGroup", groupApi).invoke(groupManager, group));
        }

        String groupName(Object group) throws Exception {
            return (String) groupApi.getMethod("getName").invoke(group);
        }

        Collection<?> nodesOf(Object holder) throws Exception {
            return (Collection<?>) permissionHolderApi.getMethod("getNodes").invoke(holder);
        }

        Object data(Object holder) throws Exception {
            return permissionHolderApi.getMethod("data").invoke(holder);
        }

        Object buildNode(String key, boolean value) throws Exception {
            final Object builder = nodeApi.getMethod("builder", String.class).invoke(null, key);
            final Object valueBuilder = nodeBuilderApi.getMethod("value", boolean.class).invoke(builder, value);
            return nodeBuilderApi.getMethod("build").invoke(valueBuilder);
        }
    }
}
