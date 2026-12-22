package net.opanel.controller.api;

import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import net.opanel.OPanel;
import net.opanel.controller.BaseController;
import net.opanel.integration.IntegrationManager;

import java.util.HashMap;

public class IntegrationController extends BaseController {
    public IntegrationController(OPanel plugin) {
        super(plugin);
    }

    public Handler listIntegrations = ctx -> {
        final HashMap<String, Object> obj = new HashMap<>();
        obj.put("supported", IntegrationManager.isSupportedPlatform(server));
        obj.put("integrations", IntegrationManager.list(plugin));
        sendResponse(ctx, obj);
    };

    public Handler getIntegration = ctx -> {
        final String id = ctx.pathParam("id");
        final HashMap<String, Object> detail = IntegrationManager.detail(plugin, id);
        if(detail == null) {
            sendResponse(ctx, HttpStatus.NOT_FOUND, "Integration not found.");
            return;
        }
        sendResponse(ctx, detail);
    };
}
