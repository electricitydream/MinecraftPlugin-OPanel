package net.opanel.velocity_4.command;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.opanel.OPanel;
import net.opanel.common.Constants;
import net.opanel.web.WebServer;

import java.util.List;

public class OPanelCommand implements SimpleCommand {
    private final OPanel instance;

    public OPanelCommand(OPanel instance) {
        this.instance = instance;
    }

    @Override
    public void execute(Invocation invocation) {
        final String[] args = invocation.arguments();
        if(args.length != 1) return;

        final CommandSource sender = invocation.source();
        switch(args[0]) {
            case "about" -> send(sender, Constants.ABOUT_INFO);
            case "status" -> send(sender, instance.getStatus());
            case "start" -> {
                WebServer webServer = instance.getWebServer();
                if(webServer.isRunning()) {
                    send(sender, "Web panel is already started.");
                } else {
                    try {
                        webServer.start();
                        send(sender, "Web panel is started successfully.");
                    } catch(Exception e) {
                        e.printStackTrace();
                    }
                }
            }
            case "stop" -> {
                WebServer webServer = instance.getWebServer();
                if(!webServer.isRunning()) {
                    send(sender, "Web panel is already stopped.");
                } else {
                    try {
                        webServer.stop();
                        send(sender, "Web panel is stopped successfully.");
                    } catch(Exception e) {
                        e.printStackTrace();
                    }
                }
            }
            case "restart-server" -> instance.getServer().restart(instance.getConfig().serverRestartDelay);
        }
    }

    @Override
    public List<String> suggest(Invocation invocation) {
        if(invocation.arguments().length > 1) return List.of();
        return List.of("about", "status", "start", "stop", "restart-server");
    }

    private void send(CommandSource sender, String legacyText) {
        sender.sendMessage(LegacyComponentSerializer.legacySection().deserialize(legacyText));
    }
}
