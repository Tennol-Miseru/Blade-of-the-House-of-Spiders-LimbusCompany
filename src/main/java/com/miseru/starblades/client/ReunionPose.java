package com.miseru.starblades.client;

import net.minecraft.client.render.entity.model.PlayerEntityModel;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import com.miseru.starblades.ReunionJumpTimeline;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Native StarBlades adaptation of Callisto 0.3.25's TIBIA_JUMP_SLAM pose profile
 * and fp_jump_slam animation. No Callisto runtime dependency is introduced.
 *
 * Phase 37 is the live 48-tick action. Phase 16 is the short impact segment used
 * by the delayed afterimage replays; its poseTick is already expressed in the
 * original 0..48 action clock.
 */
public final class ReunionPose {
    private enum Curve { LINEAR, SMOOTH, SNAP_OUT, IN_CUBIC, OUT_CUBIC, IN_OUT_SINE, OUT_QUAD }

    private record Pose(float bodyPitch, float bodyYaw, float bodyRoll,
                        float headPitch, float headYaw,
                        float mainArmPitch, float mainArmYaw, float mainArmRoll,
                        float offArmPitch, float offArmYaw, float offArmRoll,
                        float leadLegPitch, float trailLegPitch) {
        static Pose lerp(Pose a, Pose b, float t) {
            return new Pose(
                    mix(a.bodyPitch,b.bodyPitch,t), mix(a.bodyYaw,b.bodyYaw,t), mix(a.bodyRoll,b.bodyRoll,t),
                    mix(a.headPitch,b.headPitch,t), mix(a.headYaw,b.headYaw,t),
                    mix(a.mainArmPitch,b.mainArmPitch,t), mix(a.mainArmYaw,b.mainArmYaw,t), mix(a.mainArmRoll,b.mainArmRoll,t),
                    mix(a.offArmPitch,b.offArmPitch,t), mix(a.offArmYaw,b.offArmYaw,t), mix(a.offArmRoll,b.offArmRoll,t),
                    mix(a.leadLegPitch,b.leadLegPitch,t), mix(a.trailLegPitch,b.trailLegPitch,t));
        }
    }
    private record Key(float progress, Pose pose, Curve curve) {}
    private static final String BODY_RESOURCE = "/assets/starblades/animations/imported/callisto_jump_slam_pose.json";
    private static final String FP_RESOURCE = "/assets/starblades/animations/imported/callisto_fp_jump_slam.json";
    private static final Key[] BODY = loadBodyProfile();
    private static final ImportedAnimationClip FP = ImportedAnimationClip.load(FP_RESOURCE, "fp_jump_slam");
    static {
        if (Math.abs(FP.durationTicks() - ReunionJumpTimeline.ACTION_TICKS) > 0.01f)
            throw new IllegalStateException("Callisto fp_jump_slam duration does not match ReunionJumpTimeline");
    }

    private ReunionPose() {}

    public static boolean active(int phase) { return phase == 37 || phase == 16; }
    public static boolean live(int phase) { return phase == 37; }
    public static float clipDuration(int phase) { return ReunionJumpTimeline.ACTION_TICKS; }
    public static int replayDuration(int phase) { return phase == 37 ? ReunionJumpTimeline.ACTION_TICKS : phase == 16 ? 15 : 0; }
    public static boolean trailActive(int phase, float tick) {
        return phase == 37 ? tick >= 9f && tick <= 12f
                : phase == 16 && tick >= 10f && tick <= 14f;
    }

    /** Apply Callisto's 13-channel ActionPose to the native third-person player model. */
    public static void apply(PlayerEntityModel<?> model, int phase, float tick) {
        if (!active(phase)) return;
        Pose p = sampleBody(Math.max(0f,Math.min(ReunionJumpTimeline.ACTION_TICKS,tick))/ReunionJumpTimeline.ACTION_TICKS);
        model.body.pitch += p.bodyPitch();
        model.body.yaw += p.bodyYaw();
        model.body.roll += p.bodyRoll();
        model.head.pitch += p.headPitch();
        model.head.yaw += p.headYaw();

        // StarBlades' Di Hui is displayed in the physical right hand.
        model.rightArm.pitch += p.mainArmPitch();
        model.rightArm.yaw += p.mainArmYaw();
        model.rightArm.roll += p.mainArmRoll();
        model.leftArm.pitch += p.offArmPitch();
        model.leftArm.yaw += p.offArmYaw();
        model.leftArm.roll += p.offArmRoll();

        model.rightLeg.pitch += p.leadLegPitch();
        model.leftLeg.pitch += p.trailLegPitch();

        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
        ThrustKnee.slashElbows(model,.22f+.88f*Math.abs((float)Math.cos(model.rightArm.pitch)));
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
    }

    /** Original Callisto fp_camera Euler track is expressed in radians. */
    public static net.minecraft.util.math.Vec3d firstPersonCamera(float tick) {
        ImportedAnimationClip.Vec3 v=FP.rotation("fp_camera",Math.max(0f,Math.min(ReunionJumpTimeline.ACTION_TICKS,tick)));
        return new net.minecraft.util.math.Vec3d(v.x(),v.y(),v.z());
    }

    /** Callisto's dedicated first-person fp_jump_slam track, not a scaled third-person pose. */
    public static void applyFirstPerson(PlayerEntityModel<?> model, float tick) {
        float t = Math.max(0f,Math.min(ReunionJumpTimeline.ACTION_TICKS,tick));
        ImportedAnimationClip.Vec3 right = FP.rotation("rightArm",t);
        ImportedAnimationClip.Vec3 left = FP.rotation("leftArm",t);
        model.rightArm.pitch += rad(right.x());
        model.rightArm.yaw += rad(right.y());
        model.rightArm.roll += rad(right.z());
        model.leftArm.pitch += rad(left.x());
        model.leftArm.yaw += rad(left.y());
        model.leftArm.roll += rad(left.z());
        ThrustKnee.slashElbows(model,.22f+.88f*Math.abs((float)Math.cos(model.rightArm.pitch)));
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
    }

    /** First-person Tibia item rotation track adapted to the held Di Hui katana. */
    public static void firstPersonWeapon(MatrixStack matrices, float tick) {
        weapon(matrices,tick);
    }

    public static void weapon(MatrixStack matrices,float tick) {
        // The arm and bent-elbow socket already carry the jump and slam.
        matrices.translate(.5,.5,.5);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-16));
        matrices.translate(-.5,-.5,-.5);
    }

    private static Pose sampleBody(float progress) {
        Key previous=BODY[0];
        for(int i=1;i<BODY.length;i++){
            Key next=BODY[i];
            if(progress<=next.progress()){
                float span=Math.max(1.0e-5f,next.progress()-previous.progress());
                float alpha=curve(next.curve(),(progress-previous.progress())/span);
                return Pose.lerp(previous.pose(),next.pose(),alpha);
            }
            previous=next;
        }
        return BODY[BODY.length-1].pose();
    }

    /** Load the exact 13-channel TIBIA_JUMP_SLAM keyframes from Callisto's ActionProfiles. */
    private static Key[] loadBodyProfile() {
        try (InputStream stream = ReunionPose.class.getResourceAsStream(BODY_RESOURCE)) {
            if (stream == null) throw new IllegalStateException("Missing Callisto pose profile: " + BODY_RESOURCE);
            JsonObject root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            int duration = root.get("duration_ticks").getAsInt();
            if (duration != ReunionJumpTimeline.ACTION_TICKS)
                throw new IllegalStateException("Callisto pose duration " + duration + " != StarBlades action duration " + ReunionJumpTimeline.ACTION_TICKS);
            JsonArray keys = root.getAsJsonArray("keyframes");
            Key[] result = new Key[keys.size()];
            for (int i = 0; i < keys.size(); i++) {
                JsonObject key = keys.get(i).getAsJsonObject();
                JsonArray values = key.getAsJsonArray("values");
                if (values.size() != 13) throw new IllegalStateException("Callisto pose key must contain 13 channels");
                float[] v = new float[13];
                for (int j = 0; j < v.length; j++) v[j] = values.get(j).getAsFloat();
                Pose pose = new Pose(v[0],v[1],v[2],v[3],v[4],v[5],v[6],v[7],v[8],v[9],v[10],v[11],v[12]);
                result[i] = new Key(key.get("progress").getAsFloat(), pose,
                        Curve.valueOf(key.get("curve").getAsString()));
            }
            return result;
        } catch (Exception error) {
            throw new IllegalStateException("Could not load Callisto TIBIA_JUMP_SLAM profile", error);
        }
    }

    private static float curve(Curve curve,float t) {
        float x=Math.max(0f,Math.min(1f,t));
        return switch(curve){
            case LINEAR -> x;
            case SMOOTH -> x*x*(3f-2f*x);
            case SNAP_OUT -> 1f-(float)Math.pow(1f-x,3);
            case IN_CUBIC -> x*x*x;
            case OUT_CUBIC -> 1f-(float)Math.pow(1f-x,3);
            case IN_OUT_SINE -> (float)(-(Math.cos(Math.PI*x)-1f)/2f);
            case OUT_QUAD -> 1f-(1f-x)*(1f-x);
        };
    }
    private static float mix(float a,float b,float t){return a+(b-a)*t;}
    private static float rad(float degrees){return (float)Math.toRadians(degrees);}
}
