package net.opanel.velocity_4;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.opanel.OPanel;
import net.opanel.common.OPanelWhitelist;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class VelocityWhitelist implements OPanelWhitelist {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE_PATH = OPanel.OPANEL_DIR_PATH.resolve("whitelist.json");

    private final List<OPanelWhitelistEntry> entries = new ArrayList<>();
    private boolean enabled;

    public VelocityWhitelist() {
        load();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) throws IOException {
        this.enabled = enabled;
        save();
    }

    public boolean isWhitelisted(String name) {
        for(OPanelWhitelistEntry entry : entries) {
            if(entry.name().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    @Override
    public List<String> getNames() {
        final List<String> names = new ArrayList<>();
        for(OPanelWhitelistEntry entry : entries) {
            names.add(entry.name());
        }
        return names;
    }

    @Override
    public List<OPanelWhitelistEntry> getEntries() {
        return new ArrayList<>(entries);
    }

    @Override
    public void write(List<OPanelWhitelistEntry> entries) throws IOException {
        this.entries.clear();
        this.entries.addAll(entries);
        save();
    }

    @Override
    public void add(OPanelWhitelistEntry entry) throws IOException {
        if(isWhitelisted(entry.name())) return;
        entries.add(entry);
        save();
    }

    @Override
    public void remove(OPanelWhitelistEntry entry) throws IOException {
        if(!entries.removeIf(item -> item.name().equalsIgnoreCase(entry.name()))) return;
        save();
    }

    private void load() {
        if(!Files.exists(FILE_PATH)) return;
        try {
            final WhitelistData data = GSON.fromJson(Files.readString(FILE_PATH, StandardCharsets.UTF_8), WhitelistData.class);
            if(data == null) return;
            enabled = data.enabled;
            if(data.entries != null) entries.addAll(data.entries);
        } catch(IOException | JsonParseException e) {
            // an unreadable whitelist file starts from an empty list
        }
    }

    private void save() throws IOException {
        final WhitelistData data = new WhitelistData();
        data.enabled = enabled;
        data.entries = entries;
        Files.createDirectories(FILE_PATH.getParent());
        Files.writeString(FILE_PATH, GSON.toJson(data), StandardCharsets.UTF_8);
    }

    private static final class WhitelistData {
        private boolean enabled;
        private List<OPanelWhitelistEntry> entries;
    }
}
