package net.opanel.velocity_4;

import com.google.inject.Inject;
import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import net.opanel.OPanel;
import net.opanel.velocity_4.command.OPanelCommand;
import net.opanel.velocity_4.config.ConfigManagerImpl;
import net.opanel.velocity_4.terminal.LogListenerManagerImpl;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.config.Configurator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

public class Main {
    private static final Logger LOGGER = LoggerFactory.getLogger("OPanel");

    private final ProxyServer server;
    private final Path dataDirectory;

    private OPanel instance;
    private LogListenerManagerImpl logListenerAppender;

    @Inject
    public Main(ProxyServer server, @DataDirectory Path dataDirectory) {
        this.server = server;
        this.dataDirectory = dataDirectory;
    }

    // Run before other plugins' NORMAL handlers: Velocity fires ProxyInitializeEvent through one
    // chain on the first handler's plugin executor, so without an early PostOrder our web server
    // start is queued behind slower plugins (e.g. LuckPerms loads its storage first).
    @Subscribe(order = PostOrder.FIRST)
    public void onProxyInitialize(ProxyInitializeEvent event) {
        instance = new OPanel(new ConfigManagerImpl(dataDirectory.resolve("config.json")), new LoggerImpl());

        initLogListenerAppender();

        // The embedded Jetty server is an implementation detail; keep its startup chatter out of the console
        Configurator.setLevel("org.eclipse.jetty", Level.WARN);

        final VelocityServer velocityServer = new VelocityServer(server);
        try {
            instance.setServer(velocityServer);
            instance.getWebServer().start(); // default port 3000
            instance.getMapRenderManager().init();
        } catch(Exception e) {
            LOGGER.error("Failed to start OPanel web server: " + e.getMessage());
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
            LOGGER.error("Failed to dispose log listener appender: " + e.getMessage());
        }

        try {
            if(instance != null) instance.stop();
        } catch(Exception e) {
            LOGGER.error("Failed to stop OPanel instance: " + e.getMessage());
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
