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
import java.util.UUID;

public final class VelocityBannedPlayers {
    public record BannedPlayer(String uuid, String name, String reason) {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<BannedPlayer>>() {}.getType();
    private static final Path FILE_PATH = OPanel.OPANEL_DIR_PATH.resolve("banned-players.json");

    private final List<BannedPlayer> entries = new ArrayList<>();

    public VelocityBannedPlayers() {
        load();
    }

    public BannedPlayer get(UUID uuid) {
        final String id = uuid.toString();
        for(BannedPlayer entry : entries) {
            if(entry.uuid().equals(id)) return entry;
        }
        return null;
    }

    public boolean isBanned(UUID uuid) {
        return get(uuid) != null;
    }

    public List<BannedPlayer> getEntries() {
        return new ArrayList<>(entries);
    }

    public void ban(UUID uuid, String name, String reason) throws IOException {
        if(isBanned(uuid)) return;
        entries.add(new BannedPlayer(uuid.toString(), name, reason));
        save();
    }

    public void pardon(UUID uuid) throws IOException {
        final BannedPlayer entry = get(uuid);
        if(entry == null) return;
        entries.remove(entry);
        save();
    }

    private void load() {
        if(!Files.exists(FILE_PATH)) return;
        try {
            final List<BannedPlayer> loaded = GSON.fromJson(Files.readString(FILE_PATH, StandardCharsets.UTF_8), LIST_TYPE);
            if(loaded != null) entries.addAll(loaded);
        } catch(IOException | JsonParseException e) {
            // an unreadable ban list starts empty
        }
    }

    private void save() throws IOException {
        Files.createDirectories(FILE_PATH.getParent());
        Files.writeString(FILE_PATH, GSON.toJson(entries, LIST_TYPE), StandardCharsets.UTF_8);
    }
}
