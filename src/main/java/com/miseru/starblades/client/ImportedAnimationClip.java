package com.miseru.starblades.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Small runtime reader for the original Bedrock/Blockbench animation JSON used by
 * the Laevatein, Valencina and Callisto source projects. It preserves authored
 * timestamps, vectors and outgoing keyframe easing; it does not rewrite clips
 * into approximate Java pose tables.
 */
public final class ImportedAnimationClip {
    public record Vec3(float x, float y, float z) {
        public static final Vec3 ZERO = new Vec3(0, 0, 0);
        public Vec3 add(Vec3 other) { return new Vec3(x + other.x, y + other.y, z + other.z); }
    }

    private record Key(float tick, Vec3 value, String easing) { }
    private static final Map<String, Map<String, ImportedAnimationClip>> CACHE = new HashMap<>();

    private final String name;
    private final float durationTicks;
    private final String defaultEasing;
    private final Map<String, Key[]> rotations;
    private final Map<String, Key[]> positions;

    private ImportedAnimationClip(String name, float durationTicks, String defaultEasing,
                                  Map<String, Key[]> rotations, Map<String, Key[]> positions) {
        this.name = name;
        this.durationTicks = durationTicks;
        this.defaultEasing = defaultEasing;
        this.rotations = Map.copyOf(rotations);
        this.positions = Map.copyOf(positions);
    }

    public String name() { return name; }
    public float durationTicks() { return durationTicks; }

    public static ImportedAnimationClip load(String resource, String animationName) {
        return load(resource, animationName, "smooth");
    }

    /** Rien's dense Bedrock keyframes have no per-key easing; their source interpolation is linear. */
    public static ImportedAnimationClip loadLinear(String resource, String animationName) {
        return load(resource, animationName, "linear");
    }

    private static ImportedAnimationClip load(String resource, String animationName, String defaultEasing) {
        String cacheKey=resource+"|default="+defaultEasing;
        Map<String, ImportedAnimationClip> byName = CACHE.computeIfAbsent(cacheKey, ignored -> loadResource(resource,defaultEasing));
        ImportedAnimationClip clip = byName.get(animationName);
        if (clip == null) throw new IllegalStateException("Missing imported animation " + animationName + " in " + resource);
        return clip;
    }

    private static Map<String, ImportedAnimationClip> loadResource(String resource,String defaultEasing) {
        try (InputStream stream = ImportedAnimationClip.class.getResourceAsStream(resource)) {
            if (stream == null) throw new IllegalStateException("Missing imported animation resource: " + resource);
            JsonObject root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject animations = root.getAsJsonObject("animations");
            if (animations == null) throw new IllegalStateException("No animations object in " + resource);
            Map<String, ImportedAnimationClip> result = new HashMap<>();
            for (Map.Entry<String, JsonElement> entry : animations.entrySet()) {
                JsonObject animation = entry.getValue().getAsJsonObject();
                float duration = animation.has("animation_length")
                        ? animation.get("animation_length").getAsFloat() * 20.0f : 0.0f;
                JsonObject bones = animation.getAsJsonObject("bones");
                Map<String, Key[]> rotations = new HashMap<>();
                Map<String, Key[]> positions = new HashMap<>();
                if (bones != null) {
                    for (Map.Entry<String, JsonElement> boneEntry : bones.entrySet()) {
                        JsonObject bone = boneEntry.getValue().getAsJsonObject();
                        Key[] rotation = parseTrack(bone.getAsJsonObject("rotation"),defaultEasing);
                        Key[] position = parseTrack(bone.getAsJsonObject("position"),defaultEasing);
                        if (rotation.length > 0) rotations.put(boneEntry.getKey(), rotation);
                        if (position.length > 0) positions.put(boneEntry.getKey(), position);
                    }
                }
                result.put(entry.getKey(), new ImportedAnimationClip(entry.getKey(), duration, defaultEasing, rotations, positions));
            }
            return Map.copyOf(result);
        } catch (Exception error) {
            throw new IllegalStateException("Could not load imported animation resource " + resource, error);
        }
    }

    private static Key[] parseTrack(JsonObject track,String defaultEasing) {
        if (track == null || track.size() == 0) return new Key[0];
        List<Key> keys = new ArrayList<>();
        for (Map.Entry<String, JsonElement> keyEntry : track.entrySet()) {
            float seconds = Float.parseFloat(keyEntry.getKey());
            JsonElement frame = keyEntry.getValue();
            Vec3 value = vector(frame);
            String easing = frame.isJsonObject() && frame.getAsJsonObject().has("easing")
                    ? frame.getAsJsonObject().get("easing").getAsString() : defaultEasing;
            keys.add(new Key(seconds * 20.0f, value, easing));
        }
        keys.sort(Comparator.comparingDouble(Key::tick));
        return keys.toArray(Key[]::new);
    }

    private static Vec3 vector(JsonElement frame) {
        JsonElement value = frame;
        if (frame.isJsonObject()) value = frame.getAsJsonObject().get("vector");
        if (value == null || !value.isJsonArray()) return Vec3.ZERO;
        var array = value.getAsJsonArray();
        return new Vec3(
                array.size() > 0 ? array.get(0).getAsFloat() : 0.0f,
                array.size() > 1 ? array.get(1).getAsFloat() : 0.0f,
                array.size() > 2 ? array.get(2).getAsFloat() : 0.0f);
    }

    public Vec3 rotation(String bone, float tick) { return sample(rotations.get(bone), tick); }
    public Vec3 position(String bone, float tick) { return sample(positions.get(bone), tick); }
    public boolean hasRotation(String bone) { return rotations.containsKey(bone); }
    public boolean hasPosition(String bone) { return positions.containsKey(bone); }

    private static Vec3 sample(Key[] keys, float tick) {
        if (keys == null || keys.length == 0) return Vec3.ZERO;
        if (tick <= keys[0].tick()) return keys[0].value();
        for (int i = 1; i < keys.length; i++) {
            Key next = keys[i];
            if (tick <= next.tick()) {
                Key previous = keys[i - 1];
                float span = Math.max(1.0e-5f, next.tick() - previous.tick());
                float alpha = clamp((tick - previous.tick()) / span);
                alpha = ease(alpha, next.easing());
                return lerp(previous.value(), next.value(), alpha);
            }
        }
        return keys[keys.length - 1].value();
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, float t) {
        return new Vec3(a.x() + (b.x() - a.x()) * t,
                a.y() + (b.y() - a.y()) * t,
                a.z() + (b.z() - a.z()) * t);
    }

    private static float ease(float t, String name) {
        return switch (name == null ? "" : name) {
            case "linear" -> t;
            case "easeInSine" -> 1.0f - (float)Math.cos(Math.PI * t / 2.0);
            case "easeOutSine" -> (float)Math.sin(Math.PI * t / 2.0);
            case "easeInOutSine" -> (float)(-(Math.cos(Math.PI * t) - 1.0) / 2.0);
            case "easeInQuad" -> t * t;
            case "easeOutQuad" -> 1.0f - (1.0f - t) * (1.0f - t);
            case "easeOutCubic" -> 1.0f - (float)Math.pow(1.0f - t, 3.0);
            case "easeInOutQuad" -> t < .5f ? 2.0f * t * t : 1.0f - (float)Math.pow(-2.0f * t + 2.0f, 2.0) / 2.0f;
            case "easeInCubic" -> t * t * t;
            case "easeInOutCubic" -> t < .5f ? 4.0f * t * t * t : 1.0f - (float)Math.pow(-2.0f * t + 2.0f, 3.0) / 2.0f;
            case "easeInExpo" -> t <= 0.0f ? 0.0f : (float)Math.pow(2.0, 10.0f * t - 10.0f);
            case "easeOutExpo" -> t >= 1.0f ? 1.0f : 1.0f - (float)Math.pow(2.0, -10.0f * t);
            case "easeInOutExpo" -> t <= 0.0f ? 0.0f : t >= 1.0f ? 1.0f
                    : t < .5f ? (float)Math.pow(2.0, 20.0f * t - 10.0f) / 2.0f
                    : (2.0f - (float)Math.pow(2.0, -20.0f * t + 10.0f)) / 2.0f;
            default -> t * t * (3.0f - 2.0f * t); // Preserve the existing Laevatein/legacy fallback.
        };
    }

    private static float clamp(float value) { return Math.max(0.0f, Math.min(1.0f, value)); }
}
