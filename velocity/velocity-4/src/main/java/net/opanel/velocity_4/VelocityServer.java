package net.opanel.velocity_4;

import com.velocitypowered.api.plugin.PluginContainer;
import com.velocitypowered.api.plugin.PluginDescription;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import com.velocitypowered.api.proxy.server.ServerPing;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.opanel.common.OPanelChunkAccessor;
import net.opanel.common.OPanelDimension;
import net.opanel.common.OPanelPlayer;
import net.opanel.common.OPanelPlugin;
import net.opanel.common.OPanelSave;
import net.opanel.common.OPanelServer;
import net.opanel.common.ServerType;
import net.opanel.common.features.ProxyClusterFeature;
import net.opanel.common.features.PluginAccessFeature;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class VelocityServer implements OPanelServer, ProxyClusterFeature, PluginAccessFeature {
    private final ProxyServer server;
    private final VelocityWhitelist whitelist;
    private final VelocityBannedPlayers bannedPlayers;
    private final VelocityBannedIps bannedIps;

    public VelocityServer(ProxyServer server) {
        this.server = server;
        whitelist = new VelocityWhitelist();
        bannedPlayers = new VelocityBannedPlayers();
        bannedIps = new VelocityBannedIps();
    }

    public VelocityBannedPlayers getBannedPlayers() {
        return bannedPlayers;
    }

    public boolean isIpBanned(String ip) {
        return bannedIps.isBanned(ip);
    }

    @Override
    public ServerType getServerType() {
        return ServerType.VELOCITY;
    }

    @Override
    public String getMotd() {
        return LegacyComponentSerializer.legacySection().serialize(server.getConfiguration().getMotd());
    }

    @Override
    public void setMotd(String motd) throws IOException {
        final Path configPath = Paths.get("").resolve("velocity.toml");
        if(!Files.exists(configPath)) {
            throw new IOException("Cannot find velocity.toml");
        }

        final String content = Files.readString(configPath);
        final Matcher matcher = Pattern.compile("(?m)^(\\s*)motd(\\s*)=\\s*.*$").matcher(content);
        if(!matcher.find()) {
            throw new IOException("Cannot find motd setting in velocity.toml");
        }

        final Component component = LegacyComponentSerializer.legacySection().deserialize(motd);
        final String value = MiniMessage.miniMessage().serialize(component)
                .replace("\\", "\\\\")
                .replace("\"", "\\\"");
        final String replaced = matcher.replaceFirst(
                Matcher.quoteReplacement(matcher.group(1) +"motd = \""+ value +"\"")
        );
        Files.writeString(configPath, replaced);

        server.getCommandManager().executeAsync(server.getConsoleCommandSource(), "velocity reload");
    }

    @Override
    public String getVersion() {
        return server.getVersion().getVersion();
    }

    @Override
    public int getPort() {
        return server.getBoundAddress().getPort();
    }

    @Override
    public List<OPanelSave> getSaves() {
        return List.of();
    }

    @Override
    public OPanelSave getSave(String saveName) {
        return null;
    }

    @Override
    public String getCurrentSaveName() {
        return "";
    }

    @Override
    public void saveAll() { }

    @Override
    public List<OPanelPlayer> getOnlinePlayers() {
        final List<OPanelPlayer> list = new ArrayList<>();
        for(Player player : server.getAllPlayers()) {
            list.add(new VelocityPlayer(this, player));
        }
        return list;
    }

    @Override
    public List<OPanelPlayer> getPlayers() {
        final List<OPanelPlayer> online = getOnlinePlayers();
        final Set<String> onlineUuids = new HashSet<>();
        for(OPanelPlayer player : online) {
            onlineUuids.add(player.getUUID());
        }

        final List<OPanelPlayer> list = new ArrayList<>(online);
        for(VelocityBannedPlayers.BannedPlayer entry : bannedPlayers.getEntries()) {
            if(onlineUuids.contains(entry.uuid())) continue;
            try {
                list.add(VelocityPlayer.offline(this, UUID.fromString(entry.uuid()), entry.name()));
            } catch(IllegalArgumentException e) {
                // ignore a malformed ban entry
            }
        }
        return list;
    }

    @Override
    public int getMaxPlayerCount() {
        return server.getConfiguration().getShowMaxPlayers();
    }

    @Override
    public OPanelPlayer getPlayer(String uuid) {
        for(OPanelPlayer player : getPlayers()) {
            if(player.getUUID().equals(uuid)) {
                return player;
            }
        }
        return null;
    }

    @Override
    public void removePlayerData(String uuid) throws IOException {
        throw new IOException("Velocity does not support removing player data.");
    }

    @Override
    public List<String> getBannedIps() {
        return bannedIps.getIps();
    }

    @Override
    public void banIp(String ip) throws UnknownHostException {
        try {
            bannedIps.ban(ip);
        } catch(IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void pardonIp(String ip) throws UnknownHostException {
        try {
            bannedIps.pardon(ip);
        } catch(IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public boolean isWhitelistEnabled() {
        return whitelist.isEnabled();
    }

    @Override
    public void setWhitelistEnabled(boolean enabled) {
        try {
            whitelist.setEnabled(enabled);
        } catch(IOException e) {
            e.printStackTrace();
        }
    }

    @Override
    public VelocityWhitelist getWhitelist() {
        return whitelist;
    }

    @Override
    public void sendServerCommand(String command) {
        server.getCommandManager().executeAsync(server.getConsoleCommandSource(), command);
    }

    @Override
    public void sendServerChat(String text) {
        // Render the announcement locally: Velocity's console logs translatable
        // components as a raw translation key ("chat.type.announcement").
        final Component message = Component.text("<Server> " + text);
        server.getConsoleCommandSource().sendMessage(message);
        for(Player player : server.getAllPlayers()) {
            player.sendMessage(message);
        }
    }

    @Override
    public List<String> getCommands() {
        return new ArrayList<>(server.getCommandManager().getAliases());
    }

    @Override
    public List<String> getCommandTabList(int argIndex, String command) {
        if(argIndex == 1) return getCommands();
        try {
            return server.getCommandManager()
                    .offerSuggestions(server.getConsoleCommandSource(), command)
                    .get(2, TimeUnit.SECONDS);
        } catch(Exception e) {
            return List.of();
        }
    }

    @Override
    public HashMap<String, Object> getGamerules(OPanelDimension dimension) {
        return new HashMap<>();
    }

    @Override
    public void setGamerules(OPanelDimension dimension, HashMap<String, Object> gamerules) { }

    @Override
    public void reload() {
        server.getCommandManager().executeAsync(server.getConsoleCommandSource(), "velocity reload");
    }

    @Override
    public void stop() {
        server.shutdown();
    }

    @Override
    public long getIngameTime() {
        return 0;
    }

    @Override
    public Path getPluginsPath() {
        return Paths.get("").resolve("plugins");
    }

    @Override
    public ClassLoader getPluginClassLoader(String pluginName) {
        if(pluginName == null || pluginName.isBlank()) return null;
        for(PluginContainer container : server.getPluginManager().getPlugins()) {
            final PluginDescription desc = container.getDescription();
            final boolean matchId = desc.getId().equalsIgnoreCase(pluginName);
            final boolean matchName = desc.getName().map(name -> name.equalsIgnoreCase(pluginName)).orElse(false);
            if(matchId || matchName) {
                return container.getInstance().map(instance -> instance.getClass().getClassLoader()).orElse(null);
            }
        }
        return null;
    }

    @Override
    public List<OPanelPlugin> getPlugins() {
        final List<OPanelPlugin> plugins = new ArrayList<>();
        final Set<String> loadedFileNames = new HashSet<>();
        final Path pluginsPath = getPluginsPath();

        for(PluginContainer container : server.getPluginManager().getPlugins()) {
            final PluginDescription desc = container.getDescription();
            if("velocity".equals(desc.getId())) continue; // the proxy itself is not a plugin
            final Optional<Path> source = desc.getSource();
            final String sourceFileName = source.map(path -> path.getFileName().toString()).orElse(desc.getId() +".jar");
            // A loaded plugin's jar may have been renamed to *.jar.disabled by the toggle
            // endpoint. Report the actual on-disk state so the UI does not keep listing it as
            // enabled (and sending another disable request for a file that no longer exists).
            String fileName = sourceFileName;
            boolean enabled = true;
            if(!Files.exists(pluginsPath.resolve(sourceFileName))
                    && Files.exists(pluginsPath.resolve(sourceFileName + OPanelPlugin.DISABLED_SUFFIX))) {
                fileName = sourceFileName + OPanelPlugin.DISABLED_SUFFIX;
                enabled = false;
            }
            long fileSize = 0;
            try {
                fileSize = Files.size(pluginsPath.resolve(fileName));
            } catch(IOException e) {
                // the size of the plugin file is optional
            }

            plugins.add(new OPanelPlugin(
                    fileName,
                    desc.getName().orElse(desc.getId()),
                    desc.getVersion().orElse(null),
                    desc.getDescription().orElse(null),
                    desc.getAuthors(),
                    desc.getUrl().orElse(null),
                    null,
                    fileSize,
                    enabled,
                    true
            ));
            loadedFileNames.add(sourceFileName);
            loadedFileNames.add(sourceFileName + OPanelPlugin.DISABLED_SUFFIX);
            loadedFileNames.add(fileName);
        }

        try(Stream<Path> stream = Files.list(getPluginsPath())) {
            stream.filter(path -> (
                    (path.toString().endsWith(".jar"+ OPanelPlugin.DISABLED_SUFFIX) || path.toString().endsWith(".jar"))
                    && !loadedFileNames.contains(path.getFileName().toString())
            )).forEach(path -> {
                try {
                    final String fileName = path.getFileName().toString();
                    final String name = fileName.replaceAll("\\.jar(\\"+ OPanelPlugin.DISABLED_SUFFIX +")?$", "");
                    final long fileSize = Files.size(path);
                    final boolean enabled = path.toString().endsWith(".jar");
                    plugins.add(new OPanelPlugin(
                            fileName,
                            name,
                            null,
                            null,
                            null,
                            null,
                            null,
                            fileSize,
                            enabled,
                            false
                    ));
                } catch(IOException e) {
                    // skip unreadable plugin files
                }
            });
        } catch(IOException e) {
            // the plugins directory may be missing
        }

        return plugins;
    }

    @Override
    public void togglePlugin(String fileName, boolean enabled) throws IOException {
        final Path pluginsPath = getPluginsPath();
        final Path originalPath = pluginsPath.resolve(fileName);
        if(!Files.exists(originalPath)) {
            throw new NoSuchFileException("Plugin file not found: "+ fileName);
        }

        final boolean isActuallyDisabled = fileName.endsWith(OPanelPlugin.DISABLED_SUFFIX);

        if(isActuallyDisabled && enabled) {
            final Path newPath = pluginsPath.resolve(fileName.substring(0, fileName.length() - OPanelPlugin.DISABLED_SUFFIX.length()));
            Files.move(originalPath, newPath);
        } else if(!isActuallyDisabled && !enabled) {
            final Path newPath = pluginsPath.resolve(fileName + OPanelPlugin.DISABLED_SUFFIX);
            try {
                Files.move(originalPath, newPath);
            } catch(Exception e) {
                throw new IllegalStateException("Cannot disable a loaded plugin.");
            }
        }
    }

    @Override
    public void deletePlugin(String fileName) throws IOException {
        final Path pluginsPath = getPluginsPath();
        Path filePath = pluginsPath.resolve(fileName);

        if(!Files.exists(filePath)) {
            filePath = pluginsPath.resolve(fileName + OPanelPlugin.DISABLED_SUFFIX);
        }
        if(!Files.exists(filePath)) {
            throw new NoSuchFileException("Plugin file not found: "+ fileName);
        }

        try {
            Files.delete(filePath);
        } catch(Exception e) {
            throw new IllegalStateException("Cannot delete a loaded plugin.");
        }
    }

    @Override
    public OPanelChunkAccessor getChunkAccessor() {
        return null;
    }

    @Override
    public List<BackendServer> getBackendServers() {
        final List<BackendServer> backends = new ArrayList<>();
        for(RegisteredServer registered : server.getAllServers()) {
            final ServerInfo info = registered.getServerInfo();
            final InetSocketAddress address = info.getAddress();
            backends.add(new BackendServer(
                    info.getName(),
                    address.getHostString(),
                    address.getPort(),
                    registered.getPlayersConnected().size()
            ));
        }
        return backends;
    }

    @Override
    public CompletableFuture<BackendPing> ping(String name) {
        final Optional<RegisteredServer> registered = server.getServer(name);
        if(registered.isEmpty()) return CompletableFuture.completedFuture(null);

        return registered.get().ping()
                .orTimeout(3, TimeUnit.SECONDS)
                .thenApply(ping -> {
                    final ServerPing.Players players = ping.getPlayers().orElse(null);
                    final int online = players != null ? players.getOnline() : 0;
                    final int max = players != null ? players.getMax() : 0;
                    final List<String> sample = new ArrayList<>();
                    if(players != null) {
                        for(ServerPing.SamplePlayer player : players.getSample()) {
                            if(player.getName() != null) sample.add(player.getName());
                        }
                    }
                    final Component description = ping.getDescriptionComponent();
                    final String motd = description != null
                            ? LegacyComponentSerializer.legacySection().serialize(description)
                            : null;
                    final String version = ping.getVersion() != null ? ping.getVersion().getName() : null;
                    return new BackendPing(version, online, max, motd, sample);
                });
    }
}
