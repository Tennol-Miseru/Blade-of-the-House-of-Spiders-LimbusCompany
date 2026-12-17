package com.miseru.starblades.client;

import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Quaternionf;
import net.minecraft.util.math.Vec3d;

/** Direct Callisto v0.3.25 TIBIA_THRUST pose, first-person clip, camera and weapon tracks. */
public final class CallistoThrustPose {
    private static final String PROFILE="/assets/starblades/animations/imported/callisto_tibia_thrust_pose.json";
    private static final String FP_RESOURCE="/assets/starblades/animations/imported/callisto_fp_thrust.json";
    private static final String ITEM_RESOURCE="/assets/starblades/animations/imported/callisto_thrust_weapon.json";
    private static final ImportedAnimationClip FP=ImportedAnimationClip.load(FP_RESOURCE,"fp_thrust");
    private static final ImportedAnimationClip ITEM=ImportedAnimationClip.load(ITEM_RESOURCE,"animation.tibia.thrust");
    private static final Key[] KEYS=loadProfile();
    private CallistoThrustPose(){}

    private enum Curve { SMOOTH, SNAP_OUT, WHIP }
    private record Pose(float bp,float by,float br,float hp,float hy,float mp,float my,float mr,
                        float op,float oy,float or,float lp,float tp){}
    private record Key(float progress,Pose pose,Curve curve){}

    public static boolean active(int phase){return phase==14||phase==15;}
    private static float duration(int phase){return 10.0f;}
    private static float sourceTick(int phase,float tick){return clamp(tick/duration(phase))*14.0f;}

    /** Third-person action profile: source channels are radians, exactly as Callisto stores them. */
    public static void apply(PlayerEntityModel<?> model,int phase,float tick){
        if(!active(phase))return;
        Pose pose=sample(clamp(tick/duration(phase)));
        model.body.pitch+=pose.bp();model.body.yaw+=pose.by();model.body.roll+=pose.br();
        model.head.pitch+=pose.hp();model.head.yaw+=pose.hy();
        model.rightArm.pitch+=pose.mp();model.rightArm.yaw+=pose.my();model.rightArm.roll+=pose.mr();
        // StarBlades' support hand carries the saya; do not import Callisto's counterbalance arm.
        supportSaya(model,pose.bp(),pose.by());
        model.rightLeg.pitch+=pose.lp();model.leftLeg.pitch+=pose.tp();
        copy(model);
    }

    /** Callisto's dedicated FP thrust arm track, adapted to the StarBlades saya-support grip. */
    public static void applyFirstPerson(PlayerEntityModel<?> model,int phase,float tick){
        if(!active(phase))return;
        float t=sourceTick(phase,tick);
        ImportedAnimationClip.Vec3 torso=FP.rotation("torso",t);
        ImportedAnimationClip.Vec3 arm=FP.rotation("rightArm",t);
        model.rightArm.pitch+=(float)Math.toRadians(arm.x());
        model.rightArm.yaw+=(float)Math.toRadians(arm.y()+torso.y()*.65f);
        model.rightArm.roll+=(float)Math.toRadians(arm.z()+torso.z()*.45f);
        supportSaya(model,0,0);
        model.rightSleeve.copyTransform(model.rightArm);model.leftSleeve.copyTransform(model.leftArm);
    }

    public static void weapon(MatrixStack matrices,int phase,float tick,boolean firstPerson){
        if(!active(phase))return;
        if(firstPerson){
            ImportedAnimationClip.Vec3 item=FP.rotation("fp_r_item",sourceTick(phase,tick));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(item.x()));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(item.y()));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(item.z()));
        }else{
            float t=sourceTick(phase,tick);
            ImportedAnimationClip.Vec3 rot=ITEM.rotation("root",t);
            ImportedAnimationClip.Vec3 pos=ITEM.position("root",t);
            matrices.translate(pos.x()/16.0f,pos.y()/16.0f,pos.z()/16.0f);
            matrices.multiply(new Quaternionf().rotationZYX((float)Math.toRadians(rot.z()),
                    (float)Math.toRadians(rot.y()),(float)Math.toRadians(rot.x())));
        }
    }

    /** Callisto fp_camera is authored in radians; the camera mixin applies this local Euler offset. */
    public static Vec3d firstPersonCamera(int phase,float tick){
        if(!active(phase))return Vec3d.ZERO;
        ImportedAnimationClip.Vec3 v=FP.rotation("fp_camera",sourceTick(phase,tick));
        return new Vec3d(v.x(),v.y(),v.z());
    }

    private static void supportSaya(PlayerEntityModel<?> model,float bodyPitch,float bodyYaw){
        model.leftArm.pitch=(float)Math.toRadians(-36.0+bodyPitch*5.73*.10);
        model.leftArm.yaw=(float)Math.toRadians(-10.0+bodyYaw*5.73*.18);
        model.leftArm.roll=(float)Math.toRadians(-12.0);
    }
    private static void copy(PlayerEntityModel<?> model){
        model.hat.copyTransform(model.head);model.jacket.copyTransform(model.body);
        model.rightSleeve.copyTransform(model.rightArm);model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);model.leftPants.copyTransform(model.leftLeg);
    }
    private static Key[] loadProfile(){
        try(var in=CallistoThrustPose.class.getResourceAsStream(PROFILE)){
            if(in==null)throw new IllegalStateException("Missing Callisto TIBIA_THRUST profile");
            var root=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            if(root.get("duration_ticks").getAsInt()!=14)throw new IllegalStateException("Unexpected Callisto thrust duration");
            var frames=root.getAsJsonArray("keyframes");Key[] out=new Key[frames.size()];
            for(int i=0;i<out.length;i++){
                var frame=frames.get(i).getAsJsonObject();var values=frame.getAsJsonArray("values");
                if(values.size()!=13)throw new IllegalStateException("Callisto thrust key must have 13 channels");
                float[] v=new float[13];for(int j=0;j<13;j++)v[j]=values.get(j).getAsFloat();
                out[i]=new Key(frame.get("progress").getAsFloat(),new Pose(v[0],v[1],v[2],v[3],v[4],v[5],v[6],v[7],v[8],v[9],v[10],v[11],v[12]),Curve.valueOf(frame.get("curve").getAsString()));
            }
            return out;
        }catch(Exception e){throw new IllegalStateException("Could not load Callisto TIBIA_THRUST",e);}
    }
    private static Pose sample(float progress){
        float t=clamp(progress);if(t<=KEYS[0].progress())return KEYS[0].pose();
        for(int i=1;i<KEYS.length;i++)if(t<=KEYS[i].progress()){
            Key a=KEYS[i-1],b=KEYS[i];float span=Math.max(1e-5f,b.progress()-a.progress());
            float x=(t-a.progress())/span;x=curve(b.curve(),x);return lerp(a.pose(),b.pose(),x);
        }
        return KEYS[KEYS.length-1].pose();
    }
    private static Pose lerp(Pose a,Pose b,float t){
        return new Pose(m(a.bp(),b.bp(),t),m(a.by(),b.by(),t),m(a.br(),b.br(),t),m(a.hp(),b.hp(),t),m(a.hy(),b.hy(),t),
                m(a.mp(),b.mp(),t),m(a.my(),b.my(),t),m(a.mr(),b.mr(),t),m(a.op(),b.op(),t),m(a.oy(),b.oy(),t),m(a.or(),b.or(),t),m(a.lp(),b.lp(),t),m(a.tp(),b.tp(),t));
    }
    private static float curve(Curve c,float t){return switch(c){case SMOOTH->t*t*(3-2*t);case SNAP_OUT->1-(float)Math.pow(1-t,3);case WHIP->{float smooth=t*t*(3-2*t);yield 1-(float)Math.pow(1-smooth,3);}};}
    private static float m(float a,float b,float t){return a+(b-a)*t;}
    private static float clamp(float v){return Math.max(0,Math.min(1,v));}
}
