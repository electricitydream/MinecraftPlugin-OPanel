package net.opanel.velocity_4;

import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;
import net.opanel.common.OPanelGameMode;
import net.opanel.common.OPanelInventory;
import net.opanel.common.OPanelPlayer;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.UUID;

public final class VelocityPlayer implements OPanelPlayer {
    private final VelocityServer server;
    private final Player player;
    private final UUID uuid;
    private final String name;

    public VelocityPlayer(VelocityServer server, Player player) {
        this.server = server;
        this.player = player;
        uuid = player.getUniqueId();
        name = player.getUsername();
    }

    private VelocityPlayer(VelocityServer server, UUID uuid, String name) {
        this.server = server;
        player = null;
        this.uuid = uuid;
        this.name = name;
    }

    public static VelocityPlayer offline(VelocityServer server, UUID uuid, String name) {
        return new VelocityPlayer(server, uuid, name);
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getUUID() {
        return uuid.toString();
    }

    @Override
    public boolean isOnline() {
        return player != null;
    }

    @Override
    public OPanelInventory getInventory() {
        return new VelocityInventory();
    }

    @Override
    public boolean isOp() {
        return false;
    }

    @Override
    public boolean isBanned() {
        return server.getBannedPlayers().isBanned(uuid);
    }

    @Override
    public OPanelGameMode getGameMode() {
        return null;
    }

    @Override
    public double getX() {
        return 0;
    }

    @Override
    public double getY() {
        return 0;
    }

    @Override
    public double getZ() {
        return 0;
    }

    @Override
    public void setGameMode(OPanelGameMode gamemode) { }

    @Override
    public void giveOp() { }

    @Override
    public void depriveOp() { }

    @Override
    public void kick(String reason) {
        if(player == null) return;
        player.disconnect(Component.text(reason != null ? reason : "Kicked by an operator"));
    }

    @Override
    public void ban(String reason) {
        try {
            if(isBanned()) return;
            server.getBannedPlayers().ban(uuid, name, reason);
        } catch(Exception e) {
            e.printStackTrace();
        }
        kick(reason);
    }

    @Override
    public String getBanReason() {
        final VelocityBannedPlayers.BannedPlayer entry = server.getBannedPlayers().get(uuid);
        return entry != null ? entry.reason() : null;
    }

    @Override
    public void pardon() {
        try {
            server.getBannedPlayers().pardon(uuid);
        } catch(Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public int getPing() {
        return player != null ? (int) player.getPing() : 0;
    }

    @Override
    public InetAddress getAddress() {
        if(player == null) return null;
        final InetSocketAddress socketAddress = player.getRemoteAddress();
        return socketAddress != null ? socketAddress.getAddress() : null;
    }
}
