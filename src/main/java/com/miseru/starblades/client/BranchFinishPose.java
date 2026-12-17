package com.miseru.starblades.client;

import com.miseru.starblades.SwordDance;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Quaternionf;

public final class BranchFinishPose {
    private BranchFinishPose(){}
    private record Pose(float lean,float turn,float arm,float spread,float support,float stride,float knee,float wrist){}
    private static final Pose[] CUTS={
        new Pose(.24f,-.68f,-1.4f,-1.05f,.56f,.64f,.86f,-.45f),
        new Pose(.36f,.72f,-.64f,.64f,.8f,.81f,1.1f,.36f),
        new Pose(.12f,-.85f,-1.5f,-1.4f,.22f,.48f,.65f,-1.2f),
        new Pose(.48f,.34f,-.38f,-.36f,.92f,.94f,1.3f,.48f),
        new Pose(-.12f,-.52f,-2.5f,-.75f,.2f,.43f,.6f,-.8f),
        new Pose(.17f,.9f,-1.8f,.9f,.73f,.7f,.94f,.95f),
        new Pose(.38f,-.35f,-2.84f,-.25f,.94f,.98f,1.36f,-.22f),
        new Pose(.26f,.78f,-1.25f,.86f,.38f,.55f,.87f,1.3f),
        new Pose(.04f,-.5f,1.18f,-.32f,-.66f,.32f,.18f,1.22f)
    };
    private static final Pose HUNT=new Pose(.52f,-.34f,-3.48f,-.48f,1.29f,1.12f,1.52f,-.92f);
    private static final Pose WAVE=new Pose(.12f,.42f,-2.95f,-.41f,-1.32f,1.03f,1.44f,-.57f);
    private static final Pose LAND=new Pose(.04f,.54f,-.62f,-.65f,.46f,.36f,.18f,.55f);

    private static Pose pose(int phase){
        if(phase>=1 && phase<=9)return CUTS[phase-1];
        return switch(phase){
            case SwordDance.HUNT_DOWNSLASH -> HUNT;
            case 14 -> WAVE;
            case 37,16 -> LAND;
            default -> null;
        };
    }
    private static float weight(int phase,float tick){
        // The blink itself is the transition. Never blend back to the moving legs.
        if(phase>=1 && phase<=9)return 1f;
        float t=switch(phase){
            case 37 -> (tick-8)/4;
            case 14,16,SwordDance.HUNT_DOWNSLASH -> tick/3;
            default -> 1-Math.abs(tick-2)/3;
        };
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }
    public static float horseDrop(int phase,float tick){
        if(phase!=12 && phase!=13)return 0;
        return .165f;
    }
    public static void apply(PlayerEntityModel<?> m,int phase,float tick){
        if(phase==12 || phase==13){
            float k=horseDrop(phase,tick)/.165f;
            m.leftLeg.setAngles(-1.08f*k,-.18f*k,-.15f*k);
            m.rightLeg.setAngles(.68f*k,.16f*k,.14f*k);
            ThrustKnee.set(m.leftLeg,1.30f*k);
            ThrustKnee.set(m.rightLeg,.10f*k);
            m.leftPants.copyTransform(m.leftLeg);
            m.rightPants.copyTransform(m.rightLeg);
            return;
        }
        Pose p=pose(phase);
        if(p==null)return;
        float k=weight(phase,tick);
        if(k<=0)return;
        float side=phase<=8 && phase%2==0?-1:1;
        m.body.pitch+=(p.lean-m.body.pitch)*k;
        m.body.yaw+=(p.turn-m.body.yaw)*k;
        m.body.roll*=1-k;
        m.head.pitch*=1-k;
        m.head.yaw*=1-k;
        m.rightArm.pitch+=(p.arm-m.rightArm.pitch)*k;
        m.rightArm.roll+=(p.spread-m.rightArm.roll)*k;
        m.rightArm.yaw+=(p.turn*.55f-m.rightArm.yaw)*k;
        m.leftArm.pitch+=(p.support-m.leftArm.pitch)*k;
        m.leftArm.roll+=(.35f-m.leftArm.roll)*k;
        m.leftArm.yaw*=1-k;
        float x=5*(float)Math.cos(m.body.yaw),z=5*(float)Math.sin(m.body.yaw);
        m.rightArm.setPivot(-x,2,z);
        m.leftArm.setPivot(x,2,-z);
        var front=side>0?m.leftLeg:m.rightLeg;
        var rear=side>0?m.rightLeg:m.leftLeg;
        front.pitch+=(-p.stride-front.pitch)*k;
        rear.pitch+=(p.stride*.65f-rear.pitch)*k;
        front.roll=-side*.18f*k;
        rear.roll=side*.18f*k;
        ThrustKnee.set(front,p.knee*k);
        ThrustKnee.set(rear,.08f*k);
        ThrustKnee.set(m.rightArm,-.18f*k);
        ThrustKnee.set(m.leftArm,-.27f*k);
        m.hat.copyTransform(m.head);
        m.jacket.copyTransform(m.body);
        m.rightSleeve.copyTransform(m.rightArm);
        m.leftSleeve.copyTransform(m.leftArm);
        m.rightPants.copyTransform(m.rightLeg);
        m.leftPants.copyTransform(m.leftLeg);
    }
    public static void wrist(MatrixStack matrices,int phase,float tick){
        Pose pose=pose(phase);
        if(pose==null)return;
        float k=weight(phase,tick);
        matrices.translate(.5,.5,.5);
        matrices.multiply(new Quaternionf().rotationX(pose.wrist*k));
        matrices.translate(-.5,-.5,-.5);
    }
}
