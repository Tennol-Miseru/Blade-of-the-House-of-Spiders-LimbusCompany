package com.miseru.starblades.client;

import com.miseru.starblades.BranchChoreography;
import com.miseru.starblades.combat.choreography.LegacyMotionTiming;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Quaternionf;

/** Source-derived poses for the previously empty StarBlades skill/transition slots. */
public final class ImportedSkillPose {
    private static final String LAEV="/assets/starblades/animations/imported/laevatein_missing_skill_slots.json";
    private static final String VAL="/assets/starblades/animations/imported/valencina_missing_skill_slots.json";
    private static final String VAL_WEAPON="/assets/starblades/animations/imported/valencina_missing_skill_weapons.json";
    private static final String RIEN="/assets/starblades/animations/imported/rien_missing_skill_slots.json";
    private ImportedSkillPose(){}

    public static boolean active(int phase){
        return phase==12||phase==13||phase==17||phase==18||phase==19||phase==20||phase==21
                ||phase>=23&&phase<=27;
    }
    public static boolean dihuiPhase(int phase){
        return phase==12||phase==13||phase==18||phase==19||phase==20||phase==21||phase==25||phase==26;
    }

    private record Selection(String resource,String clip,String fpClip){}
    private static Selection select(int phase,boolean firstPerson){
        if(phase==12)return new Selection(LAEV,"seal_slash",null);
        if(phase==13)return new Selection(LAEV,"seal_heavy",null);
        if(phase==17)return new Selection(RIEN,"forkspoon_reflect",null);
        if(phase==18||phase==19)return new Selection(RIEN,"blink_draw",null);
        if(phase==20||phase==21)return new Selection(LAEV,"pierce_rush",null);
        if(phase==23)return new Selection(RIEN,"crescendo_slash_right",null);
        if(phase==24)return new Selection(RIEN,"crescendo_slash_left",null);
        if(phase==25)return new Selection(RIEN,"crescendo_greatsword_cleave",null);
        if(phase==26)return new Selection(RIEN,"crescendo_lance_triple",null);
        if(phase==27)return new Selection(VAL,"disposal_step_6","disposal_step_6_fp");
        return null;
    }
    private static float duration(int phase){
        if(phase==12||phase==13)return BranchChoreography.WAVE;
        if(phase==17)return 10;
        if(phase==18||phase==19)return 18;
        if(phase==20||phase==21)return LegacyMotionTiming.duration(phase);
        if(phase==23||phase==24)return LegacyMotionTiming.duration(phase);
        if(phase==25||phase==26||phase==27)return LegacyMotionTiming.duration(phase);
        return 1;
    }
    private static float sourceTick(ImportedAnimationClip clip,int phase,float age){
        return Math.max(0,Math.min(1,age/Math.max(1,duration(phase))))*clip.durationTicks();
    }
    private static float rad(float d){return (float)Math.toRadians(d);}
    private static ImportedAnimationClip.Vec3 track(ImportedAnimationClip c,String a,String b,float t){
        ImportedAnimationClip.Vec3 v=c.rotation(a,t);
        return v.equals(ImportedAnimationClip.Vec3.ZERO)?c.rotation(b,t):v;
    }

    public static void apply(PlayerEntityModel<?> model,int phase,float age,boolean firstPerson){
        Selection s=select(phase,firstPerson);if(s==null)return;
        String name=firstPerson&&s.fpClip()!=null?s.fpClip():s.clip();
        ImportedAnimationClip clip=s.resource().equals(RIEN)
                ?ImportedAnimationClip.loadLinear(s.resource(),name)
                :ImportedAnimationClip.load(s.resource(),name);
        float t=sourceTick(clip,phase,age);
        ImportedAnimationClip.Vec3 torso=track(clip,"torso","torso",t);
        ImportedAnimationClip.Vec3 arm=track(clip,"right_arm","rightArm",t);
        boolean hasTorso=clip.hasRotation("torso");
        boolean hasArm=clip.hasRotation("right_arm")||clip.hasRotation("rightArm");
        if(hasTorso){
            model.body.pitch=rad(torso.x());model.body.yaw=rad(torso.y());model.body.roll=rad(torso.z());
            shoulder(model.rightArm,-5.0f,torso.y());shoulder(model.leftArm,5.0f,torso.y());
        }
        if(hasArm){model.rightArm.pitch=rad(arm.x());model.rightArm.yaw=rad(arm.y()+torso.y()*.55f);model.rightArm.roll=rad(arm.z()+torso.z()*.35f);}
        // Laevatein pierce_rush contains a small Z-only right-arm pivot track; preserve it.
        if(clip.hasPosition("right_arm")){ImportedAnimationClip.Vec3 pos=clip.position("right_arm",t);model.rightArm.pivotZ+=pos.z();}
        model.leftArm.pitch=rad(-36.0f+torso.x()*.10f);model.leftArm.yaw=rad(-10.0f+torso.y()*.18f);model.leftArm.roll=rad(-12.0f);
        if(clip.hasRotation("head")){ImportedAnimationClip.Vec3 head=clip.rotation("head",t);model.head.pitch=rad(head.x());model.head.yaw=rad(head.y());model.head.roll=rad(head.z());}
        if(clip.hasRotation("right_leg")||clip.hasRotation("rightLeg")){ImportedAnimationClip.Vec3 leg=track(clip,"right_leg","rightLeg",t);model.rightLeg.pitch=rad(leg.x());model.rightLeg.yaw=rad(leg.y());model.rightLeg.roll=rad(leg.z());}
        if(clip.hasRotation("left_leg")||clip.hasRotation("leftLeg")){ImportedAnimationClip.Vec3 leg=track(clip,"left_leg","leftLeg",t);model.leftLeg.pitch=rad(leg.x());model.leftLeg.yaw=rad(leg.y());model.leftLeg.roll=rad(leg.z());}
        if(clip.hasRotation("head"))model.hat.copyTransform(model.head);
        if(hasTorso)model.jacket.copyTransform(model.body);
        if(hasArm)ThrustKnee.slashElbows(model,.22f+.88f*Math.abs((float)Math.cos(model.rightArm.pitch)));
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        if(phase==12 || phase==13){
            float side=phase==12?1:-1;
            float wind=Math.min(1,age/3);
            float cut=Math.max(0,Math.min(1,(age-3)/3));
            float follow=1-Math.max(0,Math.min(1,(age-8)/4));
            float arc=(wind-2*cut)*follow;
            model.body.yaw+=side*.36f*arc;
            model.rightArm.yaw+=side*.52f*arc;
            model.rightArm.pitch-=.68f*arc;
            model.rightArm.roll+=side*.40f*arc;
            model.jacket.copyTransform(model.body);
            model.rightSleeve.copyTransform(model.rightArm);
        }
        if(clip.hasRotation("right_leg")||clip.hasRotation("rightLeg"))model.rightPants.copyTransform(model.rightLeg);
        if(clip.hasRotation("left_leg")||clip.hasRotation("leftLeg"))model.leftPants.copyTransform(model.leftLeg);
    }

    private static void shoulder(net.minecraft.client.model.ModelPart arm,float x,float yaw){
        arm.pivotX=(float)(x*Math.cos(rad(yaw)));
        arm.pivotZ=(float)(-x*Math.sin(rad(yaw)));
    }

    /** Valencina Palermo grip animation for the Tiansha final strike. */
    public static void weapon(MatrixStack matrices,int phase,float age){
        if(phase!=27)return;
        ImportedAnimationClip clip=ImportedAnimationClip.load(VAL_WEAPON,"animation.palermo.disposal_step_6");
        float t=sourceTick(clip,phase,age);
        ImportedAnimationClip.Vec3 r=clip.rotation("grip",t),p=clip.position("grip",t);
        matrices.translate(p.x()/16.0f,p.y()/16.0f,p.z()/16.0f);
        matrices.multiply(new Quaternionf().rotationZYX(rad(r.z()),rad(r.y()),rad(r.x())));
    }
}
