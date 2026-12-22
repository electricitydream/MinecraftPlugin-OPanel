package net.opanel.controller.api;

import io.javalin.http.Handler;
import net.opanel.OPanel;
import net.opanel.common.OPanelServer;
import net.opanel.common.features.CodeOfConductFeature;
import net.opanel.common.features.ProxyClusterFeature;
import net.opanel.controller.BaseController;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.Properties;

public class VersionController extends BaseController {
    public VersionController(OPanel plugin) {
        super(plugin);
    }

    public Handler getVersionInfo = ctx -> {
        HashMap<String, Object> obj = new HashMap<>();
        obj.put("serverType", server.getServerType().getName());
        obj.put("version", server.getVersion());
        obj.put("map", plugin.getClusterManager().isMapEnabledEffective());
        obj.put("mcdr", OPanel.isMCDRBridgeActive());
        obj.put("cluster", server instanceof ProxyClusterFeature);
        obj.put("monitorHistoryEnabled", plugin.getMonitorManager().isHistoryAvailable());
        if(server instanceof CodeOfConductFeature) {
            Properties properties = new Properties();
            properties.load(new ByteArrayInputStream(OPanelServer.getPropertiesContent().getBytes()));
            String enableCodeOfConductValue = properties.getProperty("enable-code-of-conduct");
            obj.put("codeOfConduct", enableCodeOfConductValue != null && enableCodeOfConductValue.equals("true"));
        } else {
            obj.put("codeOfConduct", false);
        }
        sendResponse(ctx, obj);
    };
}
