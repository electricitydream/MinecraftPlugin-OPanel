package net.opanel.velocity_4;

import com.velocitypowered.api.event.ResultedEvent;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.event.player.PlayerChatEvent;
import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;
import net.opanel.event.EventManager;
import net.opanel.event.EventType;
import net.opanel.event.OPanelPlayerChatEvent;
import net.opanel.event.OPanelPlayerJoinEvent;
import net.opanel.event.OPanelPlayerLeaveEvent;

import java.net.InetSocketAddress;

public final class VelocityListener {
    private final VelocityServer server;

    public VelocityListener(VelocityServer server) {
        this.server = server;
    }

    @Subscribe
    public void onLogin(LoginEvent event) {
        final Player player = event.getPlayer();
        final String deniedReason = getDeniedReason(player);
        if(deniedReason == null) return;

        event.setResult(ResultedEvent.ComponentResult.denied(Component.text(deniedReason)));
    }

    @Subscribe
    public void onPostLogin(PostLoginEvent event) {
        EventManager.get().emit(EventType.PLAYER_JOIN, new OPanelPlayerJoinEvent(new VelocityPlayer(server, event.getPlayer())));
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        EventManager.get().emit(EventType.PLAYER_LEAVE, new OPanelPlayerLeaveEvent(new VelocityPlayer(server, event.getPlayer())));
    }

    @Subscribe
    public void onPlayerChat(PlayerChatEvent event) {
        final Player player = event.getPlayer();
        EventManager.get().emit(EventType.PLAYER_CHAT, new OPanelPlayerChatEvent(
                player.getUsername(),
                player.getUniqueId().toString(),
                event.getMessage(),
                System.currentTimeMillis()
        ));
    }

    private String getDeniedReason(Player player) {
        final InetSocketAddress address = player.getRemoteAddress();
        if(
            address != null
            && address.getAddress() != null
            && server.isIpBanned(address.getAddress().getHostAddress())
        ) {
            return "Your IP address is banned from this server.";
        }

        final VelocityBannedPlayers.BannedPlayer banned = server.getBannedPlayers().get(player.getUniqueId());
        if(banned != null) {
            return (
                banned.reason() != null && !banned.reason().isBlank()
                ? "You are banned from this server: "+ banned.reason()
                : "You are banned from this server."
            );
        }

        if(server.isWhitelistEnabled() && !server.getWhitelist().isWhitelisted(player.getUsername())) {
            return "You are not whitelisted on this server.";
        }

        return null;
    }
}
