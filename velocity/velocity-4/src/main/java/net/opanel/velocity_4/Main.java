package net.opanel.velocity_4;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import net.opanel.OPanel;
import net.opanel.velocity_4.command.OPanelCommand;
import net.opanel.velocity_4.config.ConfigManagerImpl;
import net.opanel.velocity_4.terminal.LogListenerManagerImpl;
import org.apache.logging.log4j.LogManager;
import org.slf4j.Logger;

import java.nio.file.Path;

public class Main {
    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;

    private OPanel instance;
    private LogListenerManagerImpl logListenerAppender;

    @Inject
    public Main(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        instance = new OPanel(new ConfigManagerImpl(dataDirectory.resolve("config.json")), new LoggerImpl(logger));

        initLogListenerAppender();

        final VelocityServer velocityServer = new VelocityServer(server);
        try {
            instance.setServer(velocityServer);
            instance.getWebServer().start(); // default port 3000
            instance.getMapRenderManager().init();
        } catch(Exception e) {
            logger.error("Failed to start OPanel web server: " + e.getMessage());
            return;
        }

        server.getCommandManager().register(
                server.getCommandManager().metaBuilder("opanel").build(),
                new OPanelCommand(instance)
        );
        server.getEventManager().register(this, new VelocityListener(velocityServer));
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        try {
            if(logListenerAppender != null) disposeLogListenerAppender();
        } catch(Exception e) {
            logger.error("Failed to dispose log listener appender: " + e.getMessage());
        }

        try {
            if(instance != null) instance.stop();
        } catch(Exception e) {
            logger.error("Failed to stop OPanel instance: " + e.getMessage());
        }
    }

    private void initLogListenerAppender() {
        final org.apache.logging.log4j.core.Logger logger = (org.apache.logging.log4j.core.Logger) LogManager.getRootLogger();
        logListenerAppender = LogListenerManagerImpl.createAppender("LogListenerAppender", true);
        logListenerAppender.start();
        logger.addAppender(logListenerAppender);
        instance.setLogListenerManager(logListenerAppender);
    }

    private void disposeLogListenerAppender() {
        final org.apache.logging.log4j.core.Logger logger = (org.apache.logging.log4j.core.Logger) LogManager.getRootLogger();
        logger.removeAppender(logListenerAppender);
        logListenerAppender.clearListeners();
    }
}
