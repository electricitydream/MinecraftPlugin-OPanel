package net.opanel.velocity_4;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import net.opanel.OPanel;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class VelocityBannedIps {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<String>>() {}.getType();
    private static final Path FILE_PATH = OPanel.OPANEL_DIR_PATH.resolve("banned-ips.json");

    private final List<String> ips = new ArrayList<>();

    public VelocityBannedIps() {
        load();
    }

    public boolean isBanned(String ip) {
        return ips.contains(ip);
    }

    public List<String> getIps() {
        return new ArrayList<>(ips);
    }

    public void ban(String ip) throws IOException {
        if(ips.contains(ip)) return;
        ips.add(ip);
        save();
    }

    public void pardon(String ip) throws IOException {
        if(!ips.remove(ip)) return;
        save();
    }

    private void load() {
        if(!Files.exists(FILE_PATH)) return;
        try {
            final List<String> loaded = GSON.fromJson(Files.readString(FILE_PATH, StandardCharsets.UTF_8), LIST_TYPE);
            if(loaded != null) ips.addAll(loaded);
        } catch(IOException | JsonParseException e) {
            // an unreadable ban list starts empty
        }
    }

    private void save() throws IOException {
        Files.createDirectories(FILE_PATH.getParent());
        Files.writeString(FILE_PATH, GSON.toJson(ips, LIST_TYPE), StandardCharsets.UTF_8);
    }
}
