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
import java.util.List;
import java.util.OptionalInt;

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
        if(Boolean.TRUE.equals(entry.get("installed")) && "luckperms".equals(def.id())) {
            try {
                entry.put("data", collectLuckPerms(plugin));
            } catch(Throwable t) {
                entry.put("error", errorMessage(t));
            }
        }
        return entry;
    }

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

    private static HashMap<String, Object> collectLuckPerms(OPanel plugin) throws Exception {
        final OPanelServer server = plugin.getServer();
        if(!(server instanceof PluginAccessFeature access)) {
            throw new IllegalStateException("Plugin access is not supported on this platform.");
        }
        final ClassLoader cl = access.getPluginClassLoader("LuckPerms");
        if(cl == null) throw new IllegalStateException("LuckPerms class loader is not available.");

        final Class<?> providerClass = Class.forName("net.luckperms.api.LuckPermsProvider", true, cl);
        final Object luckPerms = providerClass.getMethod("get").invoke(null);
        if(luckPerms == null) throw new IllegalStateException("LuckPerms API provider is not available.");

        final Class<?> lpApi = Class.forName("net.luckperms.api.LuckPerms", true, cl);
        final Object groupManager = lpApi.getMethod("getGroupManager").invoke(luckPerms);
        final Object userManager = lpApi.getMethod("getUserManager").invoke(luckPerms);

        final List<HashMap<String, Object>> groups = new ArrayList<>();
        final Class<?> groupManagerApi = Class.forName("net.luckperms.api.model.group.GroupManager", true, cl);
        final Class<?> groupApi = Class.forName("net.luckperms.api.model.group.Group", true, cl);
        final Method groupName = groupApi.getMethod("getName");
        final Method groupWeight = groupApi.getMethod("getWeight");
        final Method groupNodes = groupApi.getMethod("getNodes");
        final Collection<?> loadedGroups = (Collection<?>) groupManagerApi.getMethod("getLoadedGroups").invoke(groupManager);
        for(Object group : loadedGroups) {
            final HashMap<String, Object> g = new HashMap<>();
            g.put("name", groupName.invoke(group));
            final Object weight = groupWeight.invoke(group);
            if(weight instanceof OptionalInt optionalWeight && optionalWeight.isPresent()) {
                g.put("weight", optionalWeight.getAsInt());
            }
            try {
                g.put("nodes", ((Collection<?>) groupNodes.invoke(group)).size());
            } catch(Exception ignored) {
            }
            groups.add(g);
        }

        final List<HashMap<String, Object>> users = new ArrayList<>();
        final Class<?> userManagerApi = Class.forName("net.luckperms.api.model.user.UserManager", true, cl);
        final Class<?> userApi = Class.forName("net.luckperms.api.model.user.User", true, cl);
        final Method userName = userApi.getMethod("getUsername");
        final Method userId = userApi.getMethod("getUniqueId");
        final Method userGroup = userApi.getMethod("getPrimaryGroup");
        final Collection<?> loadedUsers = (Collection<?>) userManagerApi.getMethod("getLoadedUsers").invoke(userManager);
        for(Object user : loadedUsers) {
            if(users.size() >= 200) break;
            final HashMap<String, Object> u = new HashMap<>();
            try {
                u.put("name", userName.invoke(user));
            } catch(Exception ignored) {
            }
            try {
                u.put("uuid", String.valueOf(userId.invoke(user)));
            } catch(Exception ignored) {
            }
            try {
                u.put("primaryGroup", userGroup.invoke(user));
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

    private static String errorMessage(Throwable t) {
        final String message = t.getMessage();
        if(message != null && !message.isBlank()) return message;
        return t.getClass().getSimpleName();
    }
}
