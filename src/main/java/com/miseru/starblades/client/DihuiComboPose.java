package com.miseru.starblades.client;

import com.miseru.starblades.SwordDance;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/** Four reference-authored moves share one clock for the skin, wrist and replay. */
public final class DihuiComboPose {
    private static final String[] MOVES = {"rising", "overhead", "diagonal_drop", "three_cuts"};
    private static ImportedAnimationClip move(int phase) {
        return ImportedAnimationClip.load("/assets/starblades/animations/dihui_left_click.json", MOVES[SwordDance.form(phase)]);
    }
    private static float rad(float degrees) { return (float)Math.toRadians(degrees); }
    private static void pose(ModelPart part, ImportedAnimationClip.Vec3 v) {
        part.setAngles(rad(v.x()),rad(v.y()),rad(v.z()));
    }
    private DihuiComboPose() {}

    public static void apply(PlayerEntityModel<?> model, int phase, float tick) {
        if (!SwordDance.dihuiCombo(phase)) return;
        var clip = move(phase);
        float clipTick= tick;
        if(SwordDance.huntCombo(phase)){
            int hit=SwordDance.contact(phase), originalHit=SwordDance.heavy(phase)?8:5;
            clipTick=tick<=hit?tick*originalHit/hit:originalHit+(tick-hit)*(SwordDance.heavy(phase)?16f/12:7f/5);
        }
        pose(model.rightArm,clip.rotation("right_arm",clipTick));
        pose(model.leftArm,clip.rotation("left_arm",clipTick));
        pose(model.rightLeg,clip.rotation("right_leg",clipTick));
        pose(model.leftLeg,clip.rotation("left_leg",clipTick));
        var knees=clip.rotation("knees",clipTick);
        ThrustKnee.set(model.rightLeg,rad(knees.x()));
        ThrustKnee.set(model.leftLeg,rad(knees.y()));
        ThrustKnee.set(model.rightArm,rad(clip.rotation("right_elbow",clipTick).x()));
        ThrustKnee.set(model.leftArm,rad(-30));
        cuttingArm(model.rightArm,phase,tick,false);
        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
    }

    /** 0.2.60 vanilla held-item socket shared by live first-person and replay actors. */
    public static void socket(MatrixStack matrices, ModelPart arm, boolean left) {
        arm.rotate(matrices);
        ThrustKnee.elbowSocket(arm,matrices);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));
        matrices.translate((left?-1:1)/16f,.125f,-.625f);
    }
    /** Kept as an explicit alias for Tian Sha replay call sites. */
    public static void socketLegacy(MatrixStack matrices,ModelPart arm,boolean left){
        socket(matrices,arm,left);
    }

    private static float cuttingPlane(int phase,float tick) {
        float plane=-SwordDance.strikeTilt(phase,0);
        for(int i=1;i<SwordDance.strikeCount(phase);i++) {
            float start=SwordDance.strikeTick(phase,i-1);
            float t=Math.clamp((tick-start)/(SwordDance.strikeTick(phase,i)-start),0,1);
            plane+=(-SwordDance.strikeTilt(phase,i)-plane)*t*t*(3-2*t);
        }
        return plane;
    }

    /** Pose and grip use player-model axes: down is +Y, forward is -Z. */
    public static void cuttingArm(ModelPart arm, int phase, float tick, boolean left) {
        float stroke = SwordDance.downstroke(phase, tick);
        float plane = cuttingPlane(phase,tick);
        float side = left ? -1 : 1;
        arm.setAngles(-1.28f + 1.04f * (float)Math.sin(plane) * stroke,
                side * (.12f - 1.18f * (float)Math.cos(plane) * stroke),
                side * (-.15f - .28f * stroke));
        if (SwordDance.form(phase)==0 || TianshaDancePose.active(phase)) {
            var angles=new org.joml.Quaternionf().rotationZYX(arm.roll,arm.yaw,arm.pitch)
                    .rotateY(palmTurn(phase,tick,side)).getEulerAnglesZYX(new org.joml.Vector3f());
            arm.setAngles(angles.x,angles.y,angles.z);
        }
        ThrustKnee.set(arm, -.36f + .18f * stroke);
    }

    private static float palmTurn(int phase,float tick,float side) {
        if (SwordDance.form(phase)!=0 && !TianshaDancePose.active(phase)) return 0;
        float t=Math.clamp(Math.min(tick/3,(SwordDance.duration(phase)-tick)/3),0,1);
        return side*.95f*t*t*(3-2*t)*(float)Math.cos(cuttingPlane(phase,tick));
    }

    public static void weapon(MatrixStack matrices, int phase, float tick, boolean left) {
        if (!SwordDance.dihuiCombo(phase) && !TianshaDancePose.active(phase)) return;
        float t = SwordDance.downstroke(phase, tick);
        float plane = cuttingPlane(phase,tick);
        float sign = left ? -1 : 1;
        float cp = (float)Math.cos(plane), sp = (float)Math.sin(plane);
        var socket = new org.joml.Quaternionf().rotationZYX(sign*(-.15f-.28f*t),
                sign*(.12f-1.18f*cp*t), -1.28f+1.04f*sp*t)
                .rotateY(palmTurn(phase,tick,sign)).rotateX(-.36f+.18f*t-rad(90)).rotateY(rad(180));
        float angle = rad(66) * t;
        float sn=(float)Math.sin(angle), cs=(float)Math.cos(angle);
        var length=new org.joml.Vector3f(sign*cp*sn, sp*sn, -cs);
        // The sharpened edge is on local -Z; its leading face follows the arc tangent.
        var spine=new org.joml.Vector3f(-sign*cp*cs, -sp*cs, -sn);
        var normal=length.cross(spine,new org.joml.Vector3f());
        var frame=new org.joml.Matrix3f().setColumn(0,normal).setColumn(1,length).setColumn(2,spine);
        var grip=socket.invert().mul(new org.joml.Quaternionf().setFromNormalized(frame));
        float blend=Math.clamp(Math.min(tick/2,(SwordDance.duration(phase)-tick)/3),0,1);
        matrices.translate(.5,.5,.5);
        // Give the forearm more control at either end, then align the edge at contact.
        float contact = Math.clamp(1 - Math.abs(tick - SwordDance.contact(phase)) / 2.5f, 0, 1);
        float alignment = .67f + .33f * contact * contact * (3 - 2 * contact);
        matrices.multiply(new org.joml.Quaternionf().slerp(grip, alignment * blend * blend * (3 - 2 * blend)));
        if(TianshaDancePose.active(phase))
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(16*blend));
        matrices.translate(-.5,-.5,-.5);
    }
}
