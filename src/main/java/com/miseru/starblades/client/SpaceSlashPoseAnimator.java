package com.miseru.starblades.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.miseru.starblades.DimensionalCutTimeline;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.util.Arm;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Blockbench-authored Y-key overhead sheathing pose.
 *
 * The editable source is Blockbench/space_slash_player_preview.bbmodel.
 * tools/import_space_slash_bbmodel.py imports only player-body/limb and tassel
 * tracks. Sword and saya keep their rest transforms and follow the two hand
 * sockets; the tassel alone receives secondary GeckoLib bone motion.
 */
public final class SpaceSlashPoseAnimator {
    private record Frame(float tick, float[] bbDeg, float[] javaRad, float[] position, String interpolation) {}
    private record Sample(float[] bbDeg, float[] javaRad, float[] position) {}

    private static final String RESOURCE =
            "/assets/starblades/animations/reference/overhead_sheathe_pose.keyframes.json";
    private static final Map<String, Frame[]> TRACKS = loadTracks();

    public static final int TOTAL_DURATION_TICKS = DimensionalCutTimeline.SHEATH_ANIMATION_TICKS;
    public static final int SHEATH_LOCK_TICKS = DimensionalCutTimeline.SHEATH_LOCK_TICKS;
    public static final float TOTAL_DURATION_SEC = TOTAL_DURATION_TICKS / 20.0f;
    public static final float SHEATH_LOCK_SEC = SHEATH_LOCK_TICKS / 20.0f;

    private SpaceSlashPoseAnimator() {}

    public static boolean thrustActive(int phase, float age) {
        if (phase==com.miseru.starblades.SwordDance.FREE_THRUST) return age>=0 && age<com.miseru.starblades.SwordDance.FREE_THRUST_TICKS;
        return phase == 22 && age >= 0 && age < DimensionalCutTimeline.SHEATH_START;
    }

    public static float thrustAge(int phase,float age) {
        if(phase!=com.miseru.starblades.SwordDance.FREE_THRUST)return age;
        return DimensionalCutTimeline.DASH + age*(DimensionalCutTimeline.SHEATH_START-DimensionalCutTimeline.DASH)
                /com.miseru.starblades.SwordDance.FREE_THRUST_TICKS;
    }

    private static float ramp(float tick, float start, float end) {
        float t = MathHelper.clamp((tick - start) / (end - start), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static float thrust(float age) {
        return ramp(age, DimensionalCutTimeline.DASH - 1, DimensionalCutTimeline.DASH + 2)
                * (1 - ramp(age, DimensionalCutTimeline.DASH_END + 3, DimensionalCutTimeline.SHEATH_START));
    }

    public static void applyThrust(PlayerEntityModel<?> model, float age) {
        float windup = ramp(age, 0, DimensionalCutTimeline.DASH - 1)
                * (1 - ramp(age, DimensionalCutTimeline.DASH - 1, DimensionalCutTimeline.DASH + 2));
        float reach = thrust(age);
        float settle = ramp(age, DimensionalCutTimeline.DASH_END + 3, DimensionalCutTimeline.SHEATH_START);
        float seated=1-ramp(age,0,DimensionalCutTimeline.DASH+2);
        model.rightArm.setAngles(rad(-35*seated + 16 * windup - 86 * reach - 35 * settle), rad(12 * windup), 0);
        model.leftArm.setAngles(rad(-32*seated -49 * windup + 19 * reach - 30 * settle), rad(-14 * windup + 18 * reach), rad(-16 * reach));
        model.body.setAngles(rad(5*seated -8 * windup + 24 * reach), rad(30 * windup - 32 * reach), rad(7 * windup - 9 * reach));
        float height = 12 - hipDrop(age);
        plantLeg(model.rightLeg, height, 2 * windup - 7 * reach);
        plantLeg(model.leftLeg, height, -2 * windup + 9.7f * reach);
        model.head.setAngles(rad(6 * windup - 9 * reach), rad(-9 * windup + 8 * reach), rad(3 * reach));
        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
    }

    public static float seatedDrop(float k) {
        return (float)(12-6*Math.cos(rad(-86*k))-6*Math.cos(rad(76*k)));
    }

    public static void kneel(PlayerEntityModel<?> model,float k) {
        for(var leg:new ModelPart[]{model.leftLeg,model.rightLeg}){
            leg.setAngles(rad(-86*k),0,0);
            ThrustKnee.set(leg,rad(162*k));
        }
        model.body.pitch = rad(5*k);
        model.rightArm.setAngles(rad(-35*k),rad(-10*k),0);
        model.leftArm.setAngles(rad(-32*k),rad(14*k),0);
        model.jacket.copyTransform(model.body);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
    }

    public static float hipDrop(float age) {
        return seatedDrop(1)*(1-ramp(age,DimensionalCutTimeline.DASH-1,DimensionalCutTimeline.DASH+2)) + 5.4f*thrust(age);
    }

    // Two six-pixel links: solve hip and knee from ankle height and stride.
    private static void plantLeg(ModelPart leg, float height, float stride) {
        float halfBend = (float)Math.acos(Math.min(1, Math.hypot(height,stride)/12));
        leg.setAngles((float)Math.atan2(stride,height)-halfBend,0,0);
        ThrustKnee.set(leg,2*halfBend);
    }

    private static float rad(float degrees) { return (float)Math.toRadians(degrees); }

    public static void aimThrust(MatrixStack matrices, float age) {
        // Counter the raised arm in hand space so the point follows the dash.
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-86 * thrust(age)));
    }

    public static float loadedGripProgress(float age) {
        return ramp(age, DimensionalCutTimeline.SHEATH_COMPLETE, DimensionalCutTimeline.SHEATH_COMPLETE + 7);
    }

    public static float insertionProgress(float age) {
        return ramp(age - DimensionalCutTimeline.SHEATH_START, 7, SHEATH_LOCK_TICKS);
    }

    private record Palm(Vector3f position, Quaternionf rotation) {}

    private static Palm sheathingPalm(PlayerEntityModel<?> model, boolean left) {
        MatrixStack hand = new MatrixStack();
        if (DihuiFirstPerson.rendering()) {
            DihuiComboPose.socket(hand, left ? model.leftArm : model.rightArm, left);
        } else {
            // Vanilla also adjusts the shoulder for a slim skin in setArmAngle.
            model.setArmAngle(left ? Arm.LEFT : Arm.RIGHT, hand);
            hand.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90));
            hand.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));
            hand.translate((left ? -1 : 1) / 16f, .125f, -.625f);
        }
        var matrix = hand.peek().getPositionMatrix();
        return new Palm(matrix.getTranslation(new Vector3f()).mul(16),
                matrix.getNormalizedRotation(new Quaternionf()));
    }

    /** Aim both meshes along the line between the moving palms through the latch. */
    public static float alignSheathing(MatrixStack matrices, AbstractClientPlayerEntity owner, float age, boolean support) {
        float tick = age - DimensionalCutTimeline.SHEATH_START;
        PlayerEntityModel<?> model = DihuiFirstPerson.rendering() ? DihuiFirstPerson.viewModel()
                : ((PlayerEntityRenderer) MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(owner)).getModel();
        Palm right = sheathingPalm(model, false), left = sheathingPalm(model, true);
        Vector3f axis = new Vector3f(left.position()).sub(right.position());
        float distance = axis.length();
        if (distance < .001f) return 0;
        axis.div(distance);
        Vector3f up = Math.abs(axis.y) < .999f ? new Vector3f(0, 1, 0) : new Vector3f(0, 0, -1);
        Vector3f side = axis.cross(up, new Vector3f()).normalize();
        Vector3f spine = side.cross(axis, new Vector3f());
        Quaternionf aligned = new Quaternionf().setFromNormalized(new Matrix3f(side, axis, spine));
        Quaternionf relative = new Quaternionf(support ? left.rotation() : right.rotation()).invert().mul(aligned);
        float blend = ramp(tick, 0, 7) * (1 - ramp(tick, SHEATH_LOCK_TICKS + 3, TOTAL_DURATION_TICKS));
        matrices.multiply(new Quaternionf().slerp(relative, blend));
        // Shared third-person display scale, also used by the socket-based Y viewmodel.
        return distance / 1.04f;
    }

    public static float autoStowAge(float age) {
        int latch=com.miseru.starblades.AutoSheathTimeline.INSERT_TICK;
        int end=com.miseru.starblades.AutoSheathTimeline.STOW_TICKS;
        float local=age<latch ? age*SHEATH_LOCK_TICKS/latch
                : SHEATH_LOCK_TICKS+(age-latch)*(TOTAL_DURATION_TICKS-SHEATH_LOCK_TICKS)/(end-latch);
        return DimensionalCutTimeline.SHEATH_START+local;
    }

    public static boolean active(int phase, float phaseAgeTicks) {
        return phase == 22
                && phaseAgeTicks >= DimensionalCutTimeline.SHEATH_START
                && phaseAgeTicks < DimensionalCutTimeline.END;
    }

    public static float localSeconds(float phaseAgeTicks) {
        return MathHelper.clamp(
                (phaseAgeTicks - DimensionalCutTimeline.SHEATH_START) / 20.0f,
                0.0f, TOTAL_DURATION_SEC);
    }

    public static boolean isSheathedAt(float elapsedSec) {
        return elapsedSec >= SHEATH_LOCK_SEC;
    }

    public static void applyPose(PlayerEntityModel<?> model, float elapsedSec, float blend) {
        float tick = MathHelper.clamp(elapsedSec, 0.0f, TOTAL_DURATION_SEC) * 20.0f;
        Sample body = sample("body (and root translation)", tick);
        Sample head = sample("head", tick);
        Sample rightArm = sample("rightArm", tick);
        Sample leftArm = sample("leftArm", tick);
        Sample rightLeg = sample("rightLeg", tick);
        Sample leftLeg = sample("leftLeg", tick);

        applyPart(model.body, body.javaRad(), blend);
        model.body.pivotX += body.position()[0] * blend;
        model.body.pivotY += body.position()[1] * blend;
        model.body.pivotZ += body.position()[2] * blend;

        applyPart(model.head, head.javaRad(), blend);
        applyPart(model.rightArm, rightArm.javaRad(), blend);
        applyPart(model.leftArm, leftArm.javaRad(), blend);
        // Blockbench position is Y-up; the player model uses Y-down.
        model.rightArm.pivotY -= rightArm.position()[1] * blend;
        model.leftArm.pivotY -= leftArm.position()[1] * blend;
        applyPart(model.rightLeg, rightLeg.javaRad(), blend);
        applyPart(model.leftLeg, leftLeg.javaRad(), blend);

        model.jacket.copyTransform(model.body);
        model.hat.copyTransform(model.head);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
    }

    /**
     * Weapon meshes are intentionally not animated as independent objects.
     * During the drawn portion, BladePresentation renders the sword and saya
     * in their respective hands, so they naturally follow the animated arms.
     * At the sheath click, BladePresentation moves the combined sheathed model
     * to the right hand. Only the tassel keeps its secondary animation.
     */
    public static void applyWeaponBones(GeoModel<?> model, float elapsedSec) {
        float tick = MathHelper.clamp(elapsedSec, 0.0f, TOTAL_DURATION_SEC) * 20.0f;
        resetBone(model, "sword");
        resetBone(model, "sheath");
        applyWeaponBone(model, "tassel", tick);
    }

    public static void resetWeaponBones(GeoModel<?> model) {
        resetBone(model, "sword");
        resetBone(model, "sheath");
        resetBone(model, "tassel");
    }

    private static void resetBone(GeoModel<?> model, String name) {
        model.getBone(name).ifPresent(bone -> {
            var initial = bone.getInitialSnapshot();
            if (initial == null) return;
            bone.setRotX(initial.getRotX());
            bone.setRotY(initial.getRotY());
            bone.setRotZ(initial.getRotZ());
            bone.setPosX(initial.getOffsetX());
            bone.setPosY(initial.getOffsetY());
            bone.setPosZ(initial.getOffsetZ());
        });
    }

    private static void applyWeaponBone(GeoModel<?> model, String name, float tick) {
        Sample sample = sample(name, tick);
        model.getBone(name).ifPresent(bone -> applyGeoBone(bone, sample));
    }

    private static void applyGeoBone(GeoBone bone, Sample sample) {
        var initial = bone.getInitialSnapshot();
        if (initial == null) return;

        float rad = (float)(Math.PI / 180.0);
        float[] r = sample.bbDeg();
        float[] p = sample.position();

        bone.setRotX(initial.getRotX() + r[0] * rad);
        bone.setRotY(initial.getRotY() + r[1] * rad);
        bone.setRotZ(initial.getRotZ() + r[2] * rad);
        bone.setPosX(initial.getOffsetX() + p[0]);
        bone.setPosY(initial.getOffsetY() + p[1]);
        bone.setPosZ(initial.getOffsetZ() + p[2]);
    }

    private static void applyPart(ModelPart part, float[] target, float blend) {
        part.pitch = MathHelper.lerp(blend, part.pitch, target[0]);
        part.yaw   = MathHelper.lerp(blend, part.yaw,   target[1]);
        part.roll  = MathHelper.lerp(blend, part.roll,  target[2]);
    }

    private static Sample sample(String name, float tick) {
        Frame[] frames = TRACKS.get(name);
        if (frames == null || frames.length == 0)
            return new Sample(new float[3], new float[3], new float[3]);
        if (tick <= frames[0].tick()) return sampleOf(frames[0]);
        for (int i = 1; i < frames.length; i++) {
            Frame next = frames[i];
            if (tick <= next.tick()) {
                Frame previous = frames[i - 1];
                float span = Math.max(0.0001f, next.tick() - previous.tick());
                float alpha = MathHelper.clamp((tick - previous.tick()) / span, 0.0f, 1.0f);
                Frame before = frames[Math.max(0, i - 2)];
                Frame after = frames[Math.min(frames.length - 1, i + 1)];
                boolean linear = "linear".equalsIgnoreCase(previous.interpolation());
                return new Sample(
                        interpolate(previous.bbDeg(), next.bbDeg(), before.bbDeg(), after.bbDeg(), alpha, linear),
                        interpolate(previous.javaRad(), next.javaRad(), before.javaRad(), after.javaRad(), alpha, linear),
                        interpolate(previous.position(), next.position(), before.position(), after.position(), alpha, linear));
            }
        }
        return sampleOf(frames[frames.length - 1]);
    }

    private static Sample sampleOf(Frame frame) {
        return new Sample(frame.bbDeg(), frame.javaRad(), frame.position());
    }

    private static float[] interpolate(float[] p1, float[] p2, float[] p0, float[] p3,
                                       float t, boolean linear) {
        float[] result = new float[3];
        float t2 = t * t, t3 = t2 * t;
        for (int axis = 0; axis < 3; axis++) {
            if (linear) {
                result[axis] = MathHelper.lerp(t, p1[axis], p2[axis]);
            } else {
                result[axis] = 0.5f * (
                        2.0f * p1[axis]
                        + (-p0[axis] + p2[axis]) * t
                        + (2.0f*p0[axis] - 5.0f*p1[axis] + 4.0f*p2[axis] - p3[axis]) * t2
                        + (-p0[axis] + 3.0f*p1[axis] - 3.0f*p2[axis] + p3[axis]) * t3);
            }
        }
        return result;
    }

    private static Map<String, Frame[]> loadTracks() {
        Map<String, Frame[]> result = new LinkedHashMap<>();
        try (InputStream stream = SpaceSlashPoseAnimator.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) throw new IllegalStateException("Missing Blockbench pose keyframes: " + RESOURCE);
            JsonObject root = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            JsonObject tracks = root.getAsJsonObject("keyframes_by_bone");
            for (var entry : tracks.entrySet()) {
                JsonArray array = entry.getValue().getAsJsonArray();
                Frame[] frames = new Frame[array.size()];
                for (int i = 0; i < array.size(); i++) {
                    JsonObject frame = array.get(i).getAsJsonObject();
                    frames[i] = new Frame(
                            number(frame, "tick", 0),
                            vector(frame, "bb_deg"),
                            vector(frame, "java_rad_pitch_yaw_roll"),
                            vector(frame, "bb_pos"),
                            string(frame, "interpolation", "catmullrom"));
                }
                result.put(entry.getKey(), frames);
            }
            for (String required : new String[]{"body (and root translation)", "head", "rightArm", "leftArm",
                    "rightLeg", "leftLeg", "tassel"}) {
                if (!result.containsKey(required))
                    throw new IllegalStateException("Blockbench sheathing animation is missing track: " + required);
            }
            return Map.copyOf(result);
        } catch (Exception error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    private static float number(JsonObject object, String key, float fallback) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsFloat() : fallback;
    }

    private static String string(JsonObject object, String key, String fallback) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : fallback;
    }

    private static float[] vector(JsonObject object, String key) {
        float[] out = new float[3];
        if (!object.has(key) || !object.get(key).isJsonArray()) return out;
        JsonArray values = object.getAsJsonArray(key);
        for (int i = 0; i < Math.min(3, values.size()); i++) {
            JsonElement value = values.get(i);
            out[i] = value.isJsonNull() ? 0.0f : value.getAsFloat();
        }
        return out;
    }
}
