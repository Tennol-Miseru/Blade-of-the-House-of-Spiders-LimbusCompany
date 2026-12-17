package com.miseru.starblades.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.miseru.starblades.BladeMode;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

public final class KillMappingConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, BladeMode> EXACT = new HashMap<>();
    private static final Map<String, BladeMode> NAMESPACE = new HashMap<>();
    private static final Set<String> WARNED_UNMAPPED = new HashSet<>();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("starblades-kills.json");

    private KillMappingConfig() {}

    public static void load() {
        try {
            if (Files.notExists(FILE)) {
                Files.createDirectories(FILE.getParent());
                Files.writeString(FILE, defaultJson(), StandardCharsets.UTF_8);
            }
            JsonObject root = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject defaults = JsonParser.parseString(defaultJson()).getAsJsonObject();
            JsonObject exact = root.has("exact") && root.get("exact").isJsonObject()
                    ? root.getAsJsonObject("exact") : new JsonObject();
            JsonObject defaultExact = defaults.getAsJsonObject("exact");
            boolean migrated = false;
            if(root.has("namespace") && root.get("namespace").isJsonObject() && root.getAsJsonObject("namespace").remove("miseru")!=null)migrated=true;
            for (Map.Entry<String, JsonElement> entry : defaultExact.entrySet()) {
                if (!exact.has(entry.getKey())) {
                    exact.add(entry.getKey(), entry.getValue().deepCopy());
                    migrated = true;
                }
            }
            root.add("exact", exact);
            if (!root.has("namespace") || !root.get("namespace").isJsonObject()) {
                root.add("namespace", new JsonObject());
                migrated = true;
            }
            if (migrated) Files.writeString(FILE, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);

            EXACT.clear();
            NAMESPACE.clear();
            readMap(root.getAsJsonObject("exact"), EXACT, true);
            readMap(root.getAsJsonObject("namespace"), NAMESPACE, false);
        } catch (Exception exception) {
            System.err.println("[StarBlades] Failed to load kill mapping config: " + exception.getMessage());
        }
    }

    private static void readMap(JsonObject object, Map<String, BladeMode> destination, boolean exact) {
        if (object == null) return;
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            try {
                String key = entry.getKey().trim().toLowerCase();
                if (key.contains("替换") || key.contains("replace")) continue;
                if (exact) Identifier.of(key);
                destination.put(key, BladeMode.fromId(entry.getValue().getAsString()));
            } catch (Exception ignored) {
                System.err.println("[StarBlades] Ignored invalid kill mapping: " + entry.getKey());
            }
        }
    }

    public static BladeMode resolve(Identifier entityId) {
        BladeMode exact = EXACT.get(entityId.toString());
        if (exact != null) return exact;
        return NAMESPACE.get(entityId.getNamespace());
    }

    /** Log each unmapped registry ID once so third-party boss IDs can be added precisely. */
    public static void warnUnmapped(Identifier entityId) {
        if (WARNED_UNMAPPED.add(entityId.toString())) {
            System.err.println("[StarBlades] No kill mapping for " + entityId
                    + ". Add it to config/starblades-kills.json under exact or namespace.");
        }
    }

    private static String defaultJson() {
        JsonObject root = new JsonObject();
        JsonObject exact = new JsonObject();
        exact.addProperty("oraclearsenal:rien", "unpredictable");
        exact.addProperty("laevatein:matthias", "cheating");
        exact.addProperty("laevatein:matthias_released", "cheating");
        exact.addProperty("valencina:valencina", "accelerate");
        // Callisto's updated Mod ID and entity registry path.
        exact.addProperty("miseru:callisto", "reunion");
        exact.addProperty("callisto:callisto", "reunion");
        root.add("exact", exact);
        root.add("namespace", new JsonObject());
        return GSON.toJson(root) + System.lineSeparator();
    }
}
