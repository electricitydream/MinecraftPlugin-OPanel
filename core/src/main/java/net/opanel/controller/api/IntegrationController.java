package net.opanel.controller.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import net.opanel.OPanel;
import net.opanel.controller.BaseController;
import net.opanel.integration.IntegrationManager;

import java.lang.reflect.InvocationTargetException;
import java.util.HashMap;
import java.util.concurrent.ExecutionException;
import java.util.regex.Pattern;

public class IntegrationController extends BaseController {
    private static final Pattern GROUP_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]{1,64}$");
    private static final int NODE_KEY_MAX_LENGTH = 512;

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

    public Handler luckPermsCreateGroup = ctx -> {
        final JsonObject body = parseBodyObject(ctx);
        if(body == null) return;
        final String name = trimmedString(body, "name");
        if(name == null || !GROUP_NAME_PATTERN.matcher(name).matches()) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid group name.");
            return;
        }
        try {
            IntegrationManager.createLuckPermsGroup(plugin, name);
            sendResponse(ctx, okResult());
        } catch(Throwable t) {
            sendIntegrationError(ctx, t);
        }
    };

    public Handler luckPermsDeleteGroup = ctx -> {
        final JsonObject body = parseBodyObject(ctx);
        if(body == null) return;
        final String name = trimmedString(body, "name");
        if(name == null || !GROUP_NAME_PATTERN.matcher(name).matches()) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid group name.");
            return;
        }
        try {
            IntegrationManager.deleteLuckPermsGroup(plugin, name);
            sendResponse(ctx, okResult());
        } catch(Throwable t) {
            sendIntegrationError(ctx, t);
        }
    };

    public Handler luckPermsAddNode = ctx -> {
        final JsonObject body = parseBodyObject(ctx);
        if(body == null) return;
        final String group = trimmedString(body, "group");
        final String key = trimmedString(body, "key");
        final Boolean value = booleanValue(body, "value");
        if(group == null || !GROUP_NAME_PATTERN.matcher(group).matches()) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid group name.");
            return;
        }
        if(key == null || key.isEmpty() || key.length() > NODE_KEY_MAX_LENGTH) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid permission node.");
            return;
        }
        if(value == null) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid permission value.");
            return;
        }
        try {
            IntegrationManager.addLuckPermsNode(plugin, group, key, value);
            sendResponse(ctx, okResult());
        } catch(Throwable t) {
            sendIntegrationError(ctx, t);
        }
    };

    public Handler luckPermsRemoveNode = ctx -> {
        final JsonObject body = parseBodyObject(ctx);
        if(body == null) return;
        final String group = trimmedString(body, "group");
        final String key = trimmedString(body, "key");
        final Boolean value = booleanValue(body, "value");
        if(group == null || !GROUP_NAME_PATTERN.matcher(group).matches()) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid group name.");
            return;
        }
        if(key == null || key.isEmpty() || key.length() > NODE_KEY_MAX_LENGTH) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid permission node.");
            return;
        }
        if(value == null) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid permission value.");
            return;
        }
        try {
            IntegrationManager.removeLuckPermsNode(plugin, group, key, value);
            sendResponse(ctx, okResult());
        } catch(Throwable t) {
            sendIntegrationError(ctx, t);
        }
    };

    private JsonObject parseBodyObject(Context ctx) {
        try {
            return JsonParser.parseString(ctx.body()).getAsJsonObject();
        } catch(Exception e) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, "Invalid request body.");
            return null;
        }
    }

    private String trimmedString(JsonObject body, String field) {
        if(!body.has(field) || body.get(field).isJsonNull()) return null;
        try {
            return body.get(field).getAsString().trim();
        } catch(Exception e) {
            return null;
        }
    }

    private Boolean booleanValue(JsonObject body, String field) {
        if(!body.has(field) || body.get(field).isJsonNull()) return null;
        try {
            return body.get(field).getAsBoolean();
        } catch(Exception e) {
            return null;
        }
    }

    private HashMap<String, Object> okResult() {
        final HashMap<String, Object> obj = new HashMap<>();
        obj.put("ok", true);
        return obj;
    }

    private void sendIntegrationError(Context ctx, Throwable t) {
        final String message = IntegrationManager.errorMessage(t);
        if(isClientError(t)) {
            sendResponse(ctx, HttpStatus.BAD_REQUEST, message);
            return;
        }
        plugin.logger.error("Integration action failed: " + message);
        sendResponse(ctx, HttpStatus.INTERNAL_SERVER_ERROR, message);
    }

    private static boolean isClientError(Throwable t) {
        Throwable cause = t;
        while(cause != null) {
            if(cause instanceof IllegalArgumentException || cause instanceof IllegalStateException) return true;
            if(cause instanceof ExecutionException || cause instanceof InvocationTargetException) {
                cause = cause.getCause();
                continue;
            }
            break;
        }
        return false;
    }
}
