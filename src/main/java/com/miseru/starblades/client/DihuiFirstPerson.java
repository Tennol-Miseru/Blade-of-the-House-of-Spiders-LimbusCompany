package com.miseru.starblades.client;

import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.SwordDance;
import com.miseru.starblades.AutoSheathTimeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;

/** Dedicated first-person pass for Di Hui cuts, Furioso and Callisto-style Reunion. */
public final class DihuiFirstPerson {
    private static PlayerEntityModel<AbstractClientPlayerEntity> model;
    private static boolean slim;
    private static boolean rendering;
    static PlayerEntityModel<?> viewModel() { return model; }
    public static boolean rendering(){return rendering;}
    private DihuiFirstPerson(){}
    public static boolean isViewModel(Object candidate){return candidate==model;}
    private static boolean drawnIdle(AbstractClientPlayerEntity player,int phase){
        var blade=BladeAnimations.activeBlade(player);
        return (phase<0 || phase==SwordDance.BRANCH_IDLE) && blade!=null && BladeAnimations.isBladeDrawn(player,blade);
    }
    private static float smooth(float x){
        x=Math.max(0,Math.min(1,x));
        return x*x*(3-2*x);
    }
    private static void combatView(AbstractClientPlayerEntity p,int phase,float age){
        float sweep=0,lift=0,insert=0,lower=0;
        if(SwordDance.isNormal(phase)){
            sweep=SwordDance.downstroke(phase,age);
            if(SwordDance.dihui(phase)){
                float angle=SwordDance.strikeTilt(phase,0);
                lift=-sweep*(float)Math.abs(Math.sin(angle));
                sweep*= (float)Math.cos(angle)*(angle<0?-1:1);
            }else { lift=-.68f*sweep; sweep*=1.35f; }
        }else if(AutoSheathTimeline.isStow(phase)){
            insert=smooth(age/AutoSheathTimeline.INSERT_TICK);
            lower=smooth((age-AutoSheathTimeline.INSERT_TICK)/(AutoSheathTimeline.STOW_TICKS-AutoSheathTimeline.INSERT_TICK));
        }
        boolean left=BladePresentation.isBladeHand(p,BladeHandLayout.handForSide(p,true),BladeAnimations.activeBlade(p));
        float sign=left?-1:1;
        var hand=left?model.leftArm:model.rightArm;
        var support=left?model.rightArm:model.leftArm;
        hand.setAngles(-1.10f-1.30f*lift+.38f*lower,sign*(.12f-.86f*sweep-.62f*insert),sign*(.06f-.66f*sweep));
        support.setAngles(-.60f-.24f*insert+.38f*lower,sign*(.38f-.38f*insert),sign*(.64f-.24f*insert));
        ThrustKnee.set(hand,-.32f);
        if (SwordDance.dihuiCombo(phase)) DihuiComboPose.cuttingArm(hand,phase,age,left);
        else if (TianshaDancePose.active(phase)) TianshaDancePose.swingArm(hand,phase,age,left);
        ThrustKnee.set(support,-.4f);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
    }
    public static boolean active(AbstractClientPlayerEntity player){
        int phase=BladeAnimations.currentPhase(player.getId());
        float age=BladeAnimations.phaseAge(player.getId(),0);
        return drawnIdle(player,phase)||AutoSheathTimeline.isStow(phase)||SwordDance.dihuiCombo(phase)||TianshaDancePose.active(phase)||FuriosoPose.active(phase)||ReunionPose.active(phase)
                ||HuntPose.active(phase)||SpaceSlashPoseAnimator.thrustActive(phase,age)
                ||SpaceSlashPoseAnimator.active(phase,age)||ImportedSkillPose.active(phase)||CallistoThrustPose.active(phase)
                ||DihuiHoldPose.active(player);
    }
    public static void render(AbstractClientPlayerEntity player,float tickDelta,MatrixStack matrices,VertexConsumerProvider vertices,int light){
        render(player,tickDelta,matrices,vertices,light,null);
    }
    public static void render(AbstractClientPlayerEntity player,float tickDelta,MatrixStack matrices,VertexConsumerProvider vertices,int light,Hand onlyHand){
        var c=MinecraftClient.getInstance();boolean narrow=player.getSkinTextures().model()==net.minecraft.client.util.SkinTextures.Model.SLIM;
        if(model==null||narrow!=slim){slim=narrow;model=new PlayerEntityModel<>(c.getEntityModelLoader().getModelPart(slim?EntityModelLayers.PLAYER_SLIM:EntityModelLayers.PLAYER),slim);}
        int phase=BladeAnimations.currentPhase(player.getId());float age=BladeAnimations.phaseAge(player.getId(),tickDelta);
        model.child=false;
        if(DihuiHoldPose.active(player))DihuiHoldPose.prepareModel(model);
        model.setAngles(player,0,0,player.age+tickDelta,0,0);
        if (onlyHand != null) {
            boolean left = BladeHandLayout.isLeft(player, onlyHand);
            applyLoadedCarry(model, left);
        }
        else if(ReunionPose.active(phase))ReunionPose.applyFirstPerson(model,age);
        else if(HuntPose.active(phase))HuntPose.apply(model,age);
        else if(TianshaDancePose.active(phase))TianshaDancePose.apply(model,phase,age);
        else if(FuriosoPose.active(phase))FuriosoPose.apply(model,phase,age);
        else if(SpaceSlashPoseAnimator.thrustActive(phase,age))SpaceSlashPoseAnimator.applyThrust(model,SpaceSlashPoseAnimator.thrustAge(phase,age));
        else if(SpaceSlashPoseAnimator.active(phase,age))
            SpaceSlashPoseAnimator.applyPose(model,SpaceSlashPoseAnimator.localSeconds(age),1.0f);
        else if(ImportedSkillPose.active(phase))ImportedSkillPose.apply(model,phase,age,true);
        else if(CallistoThrustPose.active(phase))CallistoThrustPose.applyFirstPerson(model,phase,age);
        else if(DihuiHoldPose.active(player))DihuiHoldPose.apply(model,player.age+tickDelta);
        else DihuiComboPose.apply(model,phase,age);
        boolean cut = SwordDance.dihuiCombo(phase) || TianshaDancePose.active(phase);
        boolean combat=onlyHand==null && (cut || drawnIdle(player,phase));
        if(AutoSheathTimeline.isStow(phase))
            SpaceSlashPoseAnimator.applyPose(model,SpaceSlashPoseAnimator.localSeconds(SpaceSlashPoseAnimator.autoStowAge(age)),1);
        if(combat) combatView(player,phase,age);
        rendering=true;matrices.push();try{
            // Camera-space shoulder origin: model +Y is down, -Z is forwards.
            if (onlyHand != null) matrices.translate(BladeHandLayout.isLeft(player, onlyHand) ? -.14 : .21, -.12, -.62);
            else if(combat) matrices.translate(-.075,-.25,-.29);
            else matrices.translate(0,-.45,-.42);
            if(combat){
                // Position the shoulders below the near corners; the fists project farther into view.
                model.rightArm.pivotX=-8;
                model.leftArm.pivotX=8;
                model.rightSleeve.copyTransform(model.rightArm);
                model.leftSleeve.copyTransform(model.leftArm);
            }
            float scale=combat?.72f:.80f;
            matrices.scale(-scale,-scale,scale);
            boolean sheathing=AutoSheathTimeline.isStow(phase) || SpaceSlashPoseAnimator.active(phase,age);
            if (sheathing) {
                var skin=vertices.getBuffer(RenderLayer.getEntityTranslucent(player.getSkinTextures().texture()));
                model.rightArm.render(matrices,skin,light,OverlayTexture.DEFAULT_UV,0xffffffff);
                model.rightSleeve.render(matrices,skin,light,OverlayTexture.DEFAULT_UV,0xffffffff);
                model.leftArm.render(matrices,skin,light,OverlayTexture.DEFAULT_UV,0xffffffff);
                model.leftSleeve.render(matrices,skin,light,OverlayTexture.DEFAULT_UV,0xffffffff);
            }
            for(boolean left:new boolean[]{false,true}){
                Hand hand=BladeHandLayout.handForSide(player,left);
                if (onlyHand != null && hand != onlyHand) continue;
                var stack=BladePresentation.stack(player,hand);
                if(stack.isEmpty())continue;
                matrices.push();try{
                    if (combat) {
                        // Camera X and Y are flipped by the player-model scale above.
                        if (BladePresentation.isSupportHand(player,hand))
                            matrices.translate(left ? .64 : -.64,0,0);
                        else
                            matrices.translate(left ? .34 : -.34,.085,0);
                    }
                    DihuiComboPose.socket(matrices,left?model.leftArm:model.rightArm,left);
                    var mode = ReunionPose.active(phase) || AutoSheathTimeline.isStow(phase) || combat || onlyHand != null || SwordDance.dihuiCombo(phase) || phase == 22 || FuriosoPose.active(phase) || DihuiHoldPose.active(player)
                            ? (left ? ModelTransformationMode.THIRD_PERSON_LEFT_HAND : ModelTransformationMode.THIRD_PERSON_RIGHT_HAND)
                            : (left ? ModelTransformationMode.FIRST_PERSON_LEFT_HAND : ModelTransformationMode.FIRST_PERSON_RIGHT_HAND);
                    c.getItemRenderer().renderItem(stack,mode,
                            light,OverlayTexture.DEFAULT_UV,matrices,vertices,player.getWorld(),player.getId());
                }finally{matrices.pop();}
            }
        }finally{if(combat){model.rightArm.pivotX=-5;model.leftArm.pivotX=5;}matrices.pop();rendering=false;}
    }
    public static void applyLoadedCarry(PlayerEntityModel<?> model, boolean left) {
        var arm = left ? model.leftArm : model.rightArm;
        arm.setAngles(-.20f, left ? -.12f : .12f, left ? -.08f : .08f);
        (left ? model.leftSleeve : model.rightSleeve).copyTransform(arm);
    }
}
