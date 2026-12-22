package net.opanel.common.features;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public interface ProxyClusterFeature {
    record BackendServer(String name, String host, int port, int proxyPlayerCount) {}

    record BackendPing(String version, int onlinePlayers, int maxPlayers, String motd, List<String> samplePlayers) {}

    List<BackendServer> getBackendServers();

    CompletableFuture<BackendPing> ping(String name);
}
