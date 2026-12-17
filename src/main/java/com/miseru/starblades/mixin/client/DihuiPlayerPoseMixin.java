package com.miseru.starblades.mixin.client;

import com.miseru.starblades.SwordDance;
import com.miseru.starblades.client.BladeAnimations;
import com.miseru.starblades.client.DihuiComboPose;
import com.miseru.starblades.client.FuriosoPose;
import com.miseru.starblades.client.HuntPose;
import com.miseru.starblades.client.ReunionPose;
import com.miseru.starblades.client.GhostRenderer;
import com.miseru.starblades.client.DihuiFirstPerson;
import com.miseru.starblades.client.DihuiHoldPose;
import com.miseru.starblades.client.TianshaDancePose;
import com.miseru.starblades.client.SpaceSlashPoseAnimator;
import com.miseru.starblades.client.ImportedSkillPose;
import com.miseru.starblades.client.CallistoThrustPose;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityModel.class)
public abstract class DihuiPlayerPoseMixin {
    @Inject(method="setArmAngle",at=@At("TAIL"))
    private void starblades$elbow(net.minecraft.util.Arm side,net.minecraft.client.util.math.MatrixStack matrices,CallbackInfo ci){
        var model=(PlayerEntityModel<?>)(Object)this;
        com.miseru.starblades.client.ThrustKnee.elbowSocket(side==net.minecraft.util.Arm.LEFT?model.leftArm:model.rightArm,matrices);
    }
    @Unique private boolean starblades$modifiedShoulders;
    @Unique private float starblades$bodyY,starblades$frontY,starblades$rearY;
    @Unique private float starblades$rightY,starblades$leftY,starblades$headY,starblades$headZ;
    @Unique private float starblades$rightX,starblades$rightZ,starblades$leftX,starblades$leftZ;
    @Inject(method="setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V",at=@At("HEAD"))
    private void starblades$restoreSockets(LivingEntity entity,float limbAngle,float limbDistance,float animationProgress,float headYaw,float headPitch,CallbackInfo ci){
        var model=(PlayerEntityModel<?>)(Object)this;
        com.miseru.starblades.client.ThrustKnee.set(model.leftArm,0);
        com.miseru.starblades.client.ThrustKnee.set(model.rightArm,0);
        com.miseru.starblades.client.ThrustKnee.set(model.leftLeg,0);
        com.miseru.starblades.client.ThrustKnee.set(model.rightLeg,0);
        ((com.miseru.starblades.client.ThrustKnee)(Object)model.body).starblades$twist(0);
        ((com.miseru.starblades.client.ThrustKnee)(Object)model.jacket).starblades$twist(0);
        ((com.miseru.starblades.client.ThrustKnee)(Object)model.body).starblades$spinePitch(0);
        ((com.miseru.starblades.client.ThrustKnee)(Object)model.jacket).starblades$spinePitch(0);
        if(entity instanceof AbstractClientPlayerEntity player
                && !GhostRenderer.isGhostModel(this)
                && !DihuiFirstPerson.isViewModel(this)
                && DihuiHoldPose.active(player))
            DihuiHoldPose.prepareModel(model);
        if(!starblades$modifiedShoulders)return;
        model.rightArm.pivotX=starblades$rightX;model.rightArm.pivotZ=starblades$rightZ;
        model.leftArm.pivotX=starblades$leftX;model.leftArm.pivotZ=starblades$leftZ;
        model.rightArm.pivotY=starblades$rightY;model.leftArm.pivotY=starblades$leftY;
        model.head.pivotY=starblades$headY;model.head.pivotZ=starblades$headZ;
        model.body.pivotY=starblades$bodyY;
        model.rightLeg.pivotY=starblades$frontY;
        model.leftLeg.pivotY=starblades$rearY;
        starblades$modifiedShoulders=false;
    }
    @Inject(method="setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V",at=@At("TAIL"))
    private void starblades$dihuiPose(LivingEntity entity,float limbAngle,float limbDistance,float animationProgress,float headYaw,float headPitch,CallbackInfo ci){
        var sample=GhostRenderer.isGhostModel(this)?GhostRenderer.swingSample():null;
        if(!(entity instanceof AbstractClientPlayerEntity player)||(GhostRenderer.isGhostModel(this)&&sample==null)||DihuiFirstPerson.isViewModel(this))return;
        int phase=BladeAnimations.currentPhase(player.getId());
        float actionAge=BladeAnimations.phaseAge(player.getId(),Math.max(0,Math.min(1,animationProgress-player.age)));
        float seated=com.miseru.starblades.client.DimensionalSkylight.kneel(player.getId(),Math.max(0,Math.min(1,animationProgress-player.age)));
        if(sample!=null){phase=sample.phase();actionAge=sample.tick();}
        if(sample==null && seated>0){SpaceSlashPoseAnimator.kneel((PlayerEntityModel<?>)(Object)this,seated);return;}
        if (phase < 0) {
            for (var hand : net.minecraft.util.Hand.values()) {
                if (com.miseru.starblades.client.BladePresentation.loadedInHand(player,hand))
                    DihuiFirstPerson.applyLoadedCarry((PlayerEntityModel<?>)(Object)this,
                            com.miseru.starblades.BladeHandLayout.isLeft(player,hand));
            }
        }
        var rig=(PlayerEntityModel<?>)(Object)this;
        var gaitRight=rig.rightLeg.getTransform();
        var gaitLeft=rig.leftLeg.getTransform();
        if(com.miseru.starblades.AutoSheathTimeline.isStow(phase)){
            SpaceSlashPoseAnimator.applyPose(rig,SpaceSlashPoseAnimator.localSeconds(SpaceSlashPoseAnimator.autoStowAge(actionAge)),1);
        }else if(ReunionPose.active(phase)){
            ReunionPose.apply((PlayerEntityModel<?>)(Object)this,phase,actionAge);
        }else if(HuntPose.active(phase)){
            HuntPose.apply((PlayerEntityModel<?>)(Object)this,actionAge);
        }else if(FuriosoPose.active(phase)){
            FuriosoPose.apply((PlayerEntityModel<?>)(Object)this,phase,actionAge);
        }else if(SpaceSlashPoseAnimator.thrustActive(phase,actionAge)){
            SpaceSlashPoseAnimator.applyThrust((PlayerEntityModel<?>)(Object)this,SpaceSlashPoseAnimator.thrustAge(phase,actionAge));
        }else if(SpaceSlashPoseAnimator.active(phase,actionAge)){
            SpaceSlashPoseAnimator.applyPose((PlayerEntityModel<?>)(Object)this,
                    SpaceSlashPoseAnimator.localSeconds(actionAge),1.0f);
        }else if(TianshaDancePose.active(phase)){
            TianshaDancePose.apply((PlayerEntityModel<?>)(Object)this,phase,actionAge);
        }else if(ImportedSkillPose.active(phase)){
            ImportedSkillPose.apply((PlayerEntityModel<?>)(Object)this,phase,actionAge,false);
        }else if(CallistoThrustPose.active(phase)){
            CallistoThrustPose.apply((PlayerEntityModel<?>)(Object)this,phase,actionAge);
        }else if(SwordDance.dihuiCombo(phase)){
            var model=(PlayerEntityModel<?>)(Object)this;
            DihuiComboPose.apply(model,phase,actionAge);
        }
        com.miseru.starblades.client.BranchFinishPose.apply(rig,phase,actionAge);
        if(com.miseru.starblades.AutoSheathTimeline.isStow(phase)
                || phase==22 && actionAge>=com.miseru.starblades.DimensionalCutTimeline.SHEATH_START){
            rig.rightLeg.setTransform(gaitRight);
            rig.leftLeg.setTransform(gaitLeft);
            com.miseru.starblades.client.ThrustKnee.set(rig.rightLeg,0);
            com.miseru.starblades.client.ThrustKnee.set(rig.leftLeg,0);
            rig.rightPants.copyTransform(rig.rightLeg);
            rig.leftPants.copyTransform(rig.leftLeg);
        }
        if(SwordDance.dihuiCombo(phase) || SwordDance.isDual(phase)){
            float stroke=SwordDance.downstroke(phase,actionAge);
            float side=SwordDance.form(phase)%2==0?1:-1;
            float lead=SwordDance.downstroke(phase,actionAge+.8f);
            float follow=SwordDance.downstroke(phase,Math.max(0,actionAge-.55f));
            rig.leftArm.setAngles(-.78f-.18f*lead,side*.20f*lead,.29f);
            rig.leftSleeve.copyTransform(rig.leftArm);
            rig.jacket.copyTransform(rig.body);
            float plane=SwordDance.strikeTilt(phase,0);
            float vertical=SwordDance.dihui(phase)?(float)Math.abs(Math.sin(plane)):1f;
            float horizontal=SwordDance.dihui(phase)?(float)Math.cos(plane)*(plane<0?-1:1):side;
            rig.rightArm.setAngles(-1.38f+1.55f*vertical*stroke,.12f-horizontal*1.45f*stroke,-.25f-horizontal*.72f*stroke);
            com.miseru.starblades.client.ThrustKnee.set(rig.rightArm,-.48f+.41f*follow);
            if (SwordDance.dihuiCombo(phase)) DihuiComboPose.cuttingArm(rig.rightArm,phase,actionAge,false);
            rig.rightSleeve.copyTransform(rig.rightArm);
            rig.rightLeg.setTransform(gaitRight);
            rig.leftLeg.setTransform(gaitLeft);
            com.miseru.starblades.client.ThrustKnee.set(rig.rightLeg,0);
            com.miseru.starblades.client.ThrustKnee.set(rig.leftLeg,0);
            rig.rightPants.copyTransform(rig.rightLeg);
            rig.leftPants.copyTransform(rig.leftLeg);
        }
        boolean erase=phase==SwordDance.ERASE_DASH;
        if (erase || SwordDance.isNormal(phase)) {
            float stroke=SwordDance.downstroke(phase,actionAge);
            float envelope=Math.clamp(Math.min(actionAge/3,(SwordDance.duration(phase)-actionAge)/3),0,1);
            // Single-hit forms alternate stance by input; multi-hit forms transfer between contacts.
            boolean lunge=erase || (sample!=null ? sample.lunge() : SwordDance.lunge(player,BladeAnimations.strokeStart(player.getId()),phase));
            float transfer = !lunge ? 0 : SwordDance.dihui(phase) ? Math.clamp(actionAge/SwordDance.contact(phase),0,1) :
                    Math.clamp((actionAge-SwordDance.contact(phase))/
                            (SwordDance.strikeTick(phase,1)-SwordDance.contact(phase)),0,1);
            if(erase)transfer=Math.clamp(actionAge/6,0,1);
            transfer*=transfer*(3-2*transfer);
            float pitch=envelope*transfer*.54f;
            float twist=-.43f*stroke;
            if (TianshaDancePose.active(phase)) {
                float shoulderLead=SwordDance.downstroke(phase,actionAge+.65f);
                twist-=.21f*shoulderLead*envelope;
                pitch+=.14f*shoulderLead*envelope;
            }
            ((com.miseru.starblades.client.ThrustKnee)(Object)rig.body).starblades$spinePitch(pitch);
            starblades$rightY=rig.rightArm.pivotY;starblades$leftY=rig.leftArm.pivotY;
            starblades$headY=rig.head.pivotY;starblades$headZ=rig.head.pivotZ;
            starblades$bendSocket(rig.head,pitch);
            rig.hat.copyTransform(rig.head);
            if(erase){
                rig.rightLeg.setAngles(0,0,0);
                rig.leftLeg.setAngles(0,0,0);
            }
            float plant=erase?envelope:envelope*(1-Math.clamp(limbDistance*3,0,1));
            float thigh=(.66f+.46f*transfer)*plant;
            float knee=(.97f+.34f*transfer)*plant;
            float legHeight=(float)(6*Math.cos(thigh)+6*Math.cos(knee-thigh));
            float drop=12-legHeight;
            rig.rightLeg.pitch-=thigh;
            rig.leftLeg.pitch+=(float)Math.acos(Math.clamp(legHeight/12,0,1));
            com.miseru.starblades.client.ThrustKnee.set(rig.rightLeg,knee);
            starblades$bodyY=rig.body.pivotY;
            starblades$frontY=rig.rightLeg.pivotY;
            starblades$rearY=rig.leftLeg.pivotY;
            rig.body.pivotY+=drop;
            rig.rightLeg.pivotY+=drop;
            rig.leftLeg.pivotY+=drop;
            rig.head.pivotY+=drop;
            rig.hat.copyTransform(rig.head);
            rig.rightPants.copyTransform(rig.rightLeg);
            rig.leftPants.copyTransform(rig.leftLeg);
            ((com.miseru.starblades.client.ThrustKnee)(Object)rig.body).starblades$twist(twist);
            rig.jacket.copyTransform(rig.body);
            starblades$rightX=rig.rightArm.pivotX; starblades$rightZ=rig.rightArm.pivotZ;
            starblades$leftX=rig.leftArm.pivotX; starblades$leftZ=rig.leftArm.pivotZ;
            starblades$modifiedShoulders=true;
            starblades$turnShoulder(rig.rightArm,twist);
            starblades$turnShoulder(rig.leftArm,twist);
            starblades$bendSocket(rig.rightArm,pitch);
            starblades$bendSocket(rig.leftArm,pitch);
            rig.rightArm.pivotY+=drop;rig.leftArm.pivotY+=drop;
            rig.rightArm.pitch+=pitch*.65f;rig.leftArm.pitch+=pitch*.80f;
            rig.rightSleeve.copyTransform(rig.rightArm);
            rig.leftSleeve.copyTransform(rig.leftArm);
        }
    }
    @Unique private static void starblades$bendSocket(net.minecraft.client.model.ModelPart part,float pitch) {
        float height=part.pivotY-12,depth=part.pivotZ;
        part.pivotY=12+(float)(height*Math.cos(pitch)-depth*Math.sin(pitch));
        part.pivotZ=(float)(height*Math.sin(pitch)+depth*Math.cos(pitch));
    }
    @Unique private static void starblades$turnShoulder(net.minecraft.client.model.ModelPart arm,float twist) {
        float x=arm.pivotX, z=arm.pivotZ;
        arm.pivotX=(float)(x*Math.cos(twist)+z*Math.sin(twist));
        arm.pivotZ=(float)(z*Math.cos(twist)-x*Math.sin(twist));
        arm.yaw+=twist;
    }
}
