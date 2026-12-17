package com.miseru.starblades.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.miseru.starblades.BranchChoreography;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Quaternionf;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** One-handed cuts with a common contact pose for arbitrary server-selected successors. */
public final class FuriosoPose {
    private record Frame(float tick, float x, float y, float z) {}
    private record Angles(float x, float y, float z) {}
    private record Clip(Frame[] rightArm, Frame[] torso, Frame[] head,
                        Frame[] rightLeg, Frame[] leftLeg, Frame[] supportArm, Frame[] wrist, float lengthTicks) {}

    private static final int FORM_COUNT = 8;
    private static final Clip[] FORMS = new Clip[FORM_COUNT];
    private static final Clip OPENING;
    private static final Clip FINISHER;

    static {
        OPENING = load("lacrimosa_opening.animation.json");
        for (int i = 0; i < FORM_COUNT; i++) {
            FORMS[i] = load("attack_form_" + (i + 1) + ".animation.json");
        }
        FINISHER = load("attack_form_9.animation.json");
    }

    private FuriosoPose() {}

    public static boolean active(int phase) {
        return phase >= 0 && phase <= 9;
    }

    /** Playback duration on the accelerated V-key clock. The ninth finisher remains at 1x. */
    public static float clipDuration(int phase) {
        if (phase == 0) return BranchChoreography.OPEN;
        if (phase == 9) return BranchChoreography.FINISH;
        return BranchChoreography.CUT;
    }

    /** A replay silhouette only needs to show the attack portion, not the entire final hold. */
    public static int replayDuration(int phase) {
        return phase == 9 ? BranchChoreography.FINISH_SWING : phase >= 1 && phase <= 8 ? BranchChoreography.CUT : 0;
    }

    public static boolean trailActive(int phase, long elapsed) {
        return BranchChoreography.trailActive(phase, elapsed);
    }

    private static Clip clip(int phase) {
        if (phase == 0) return OPENING;
        if (phase == 9) return FINISHER;
        int form = Math.max(0, Math.min(FORM_COUNT - 1, phase - 1));
        return FORMS[form];
    }

    private static float sampleTick(int phase, float tick) {
        // Hold one contact frame per teleport, including the wrist and replay model.
        if (phase >= 1 && phase <= 9)
            tick = phase == 9 ? BranchChoreography.FINISH_CONTACT : BranchChoreography.CONTACT;
        float playbackAge = Math.max(0, Math.min(clipDuration(phase), tick));
        return playbackAge / clipDuration(phase) * clip(phase).lengthTicks();
    }

    /** Apply a source-derived full-body pose after vanilla setAngles(). */
    public static void apply(PlayerEntityModel<?> model, int phase, float tick) {
        if (!active(phase)) return;
        Clip clip = clip(phase);
        float t = sampleTick(phase, tick);

        Angles right = sample(clip.rightArm(), t);
        Angles torso = sample(clip.torso(), t);
        Angles head = sample(clip.head(), t);
        Angles rightLeg = sample(clip.rightLeg(), t);
        Angles leftLeg = sample(clip.leftLeg(), t);

        model.body.pitch = rad(torso.x());
        model.body.yaw = rad(torso.y());
        model.body.roll = rad(torso.z());

        model.rightArm.pitch = rad(right.x());
        model.rightArm.yaw = rad(right.y());
        model.rightArm.roll = rad(right.z());

        Angles support = sample(clip.supportArm(), t);
        model.leftArm.setAngles(rad(support.x()), rad(support.y()), rad(support.z()));

        model.head.pitch = rad(head.x());
        model.head.yaw = rad(head.y());
        model.head.roll = rad(head.z());

        model.rightLeg.pitch = rad(rightLeg.x());
        model.rightLeg.yaw = rad(rightLeg.y());
        model.rightLeg.roll = rad(rightLeg.z());
        model.leftLeg.pitch = rad(leftLeg.x());
        model.leftLeg.yaw = rad(leftLeg.y());
        model.leftLeg.roll = rad(leftLeg.z());

        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
        ThrustKnee.set(model.rightArm, -rad(12+Math.abs(torso.y())*.45f));
        ThrustKnee.set(model.leftArm,-rad(32));
        ThrustKnee.set(model.rightLeg,rad(8+Math.abs(rightLeg.x())*.53f));
        ThrustKnee.set(model.leftLeg,rad(8+Math.abs(leftLeg.x())*.53f));
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
    }

    /** Baked item space is offset by half a block before the Geo renderer runs.
     * Rotate about the palm so the hilt stays seated for live and replay actors. */
    public static void weapon(MatrixStack matrices, int phase, float tick) {
        if (!active(phase)) return;
        Angles wrist = sample(clip(phase).wrist(), sampleTick(phase, tick));
        matrices.translate(.5, .5, .5);
        matrices.multiply(new Quaternionf().rotationZYX(rad(wrist.z()), rad(wrist.y()), rad(wrist.x())));
        matrices.translate(-.5, -.5, -.5);
    }

    private static Angles sample(Frame[] frames, float tick) {
        if (frames.length == 0) return new Angles(0, 0, 0);
        Frame first = frames[0];
        if (tick <= first.tick()) return new Angles(first.x(), first.y(), first.z());
        for (int i = 1; i < frames.length; i++) {
            Frame next = frames[i];
            if (tick <= next.tick()) {
                Frame previous = frames[i - 1];
                float span = Math.max(.0001f, next.tick() - previous.tick());
                float alpha = Math.max(0, Math.min(1, (tick - previous.tick()) / span));
                return new Angles(
                        lerp(previous.x(), next.x(), alpha),
                        lerp(previous.y(), next.y(), alpha),
                        lerp(previous.z(), next.z(), alpha));
            }
        }
        Frame last = frames[frames.length - 1];
        return new Angles(last.x(), last.y(), last.z());
    }

    private static Clip load(String file) {
        String resource = "/assets/starblades/animations/furioso/" + file;
        try (InputStream stream = FuriosoPose.class.getResourceAsStream(resource)) {
            if (stream == null) throw new IllegalStateException("Missing Furioso animation resource: " + resource);
            JsonObject root = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            JsonObject animations = root.getAsJsonObject("animations");
            JsonObject animation = animations.entrySet().iterator().next().getValue().getAsJsonObject();
            JsonObject bones = animation.getAsJsonObject("bones");
            float lengthTicks = animation.get("animation_length").getAsFloat() * 20.0f;
            return new Clip(
                    track(bones, "right_arm"),
                    track(bones, "torso"),
                    track(bones, "head"),
                    track(bones, "right_leg"),
                    track(bones, "left_leg"), track(bones, "left_arm"), track(bones, "wrist"),
                    lengthTicks);
        } catch (Exception error) {
            float fallbackLength = file.equals("furioso_final_pose.animation.json") ? 44.0f
                    : file.equals("lacrimosa_opening.animation.json") ? 12.0f : 8.0f;
            System.err.println("[StarBlades] Could not load " + resource + "; using neutral Furioso pose: " + error.getMessage());
            return new Clip(new Frame[0], new Frame[0], new Frame[0], new Frame[0], new Frame[0], new Frame[0], new Frame[0], fallbackLength);
        }
    }

    private static Frame[] track(JsonObject bones, String bone) {
        if (!bones.has(bone) || !bones.getAsJsonObject(bone).has("rotation")) return new Frame[0];
        JsonObject rotation = bones.getAsJsonObject(bone).getAsJsonObject("rotation");
        List<Frame> result = new ArrayList<>();
        for (Map.Entry<String, com.google.gson.JsonElement> entry : rotation.entrySet()) {
            float tick = Float.parseFloat(entry.getKey()) * 20.0f;
            JsonArray value = entry.getValue().getAsJsonArray();
            result.add(new Frame(tick, value.get(0).getAsFloat(), value.get(1).getAsFloat(), value.get(2).getAsFloat()));
        }
        result.sort(Comparator.comparingDouble(Frame::tick));
        return result.toArray(Frame[]::new);
    }

    private static float lerp(float from, float to, float alpha) {
        return from + (to - from) * alpha;
    }

    private static float rad(float degrees) {
        return (float) Math.toRadians(degrees);
    }
}
