package com.miseru.starblades;

import net.minecraft.util.math.Vec3d;
import java.util.List;
import java.util.Random;

/** One target-locked afterimage actor executing an unlocked branch skill. */
public final class DimensionalEchoPlan {
    public record Plan(BladeMode mode,int[] phases,int[] offsets,int duration,boolean tianshaBlade) {
        public Plan {
            phases=phases.clone();
            offsets=offsets.clone();
            if(mode==null||phases.length<1||phases.length>10||phases.length!=offsets.length||duration<1)
                throw new IllegalArgumentException("Invalid branch echo plan");
            int previous=-1;
            for(int i=0;i<phases.length;i++){
                if(phases[i]<0||phases[i]>SwordDance.MAX_PHASE||offsets[i]<0||offsets[i]<=previous||offsets[i]>=duration)
                    throw new IllegalArgumentException("Invalid branch echo timeline");
                previous=offsets[i];
            }
        }
        @Override public int[] phases(){return phases.clone();}
        @Override public int[] offsets(){return offsets.clone();}
    }

    private DimensionalEchoPlan(){}

    /** Keep the wave caster at least five blocks from the target before its closing dash. */
    public static Vec3d waveOrigin(Vec3d base,Vec3d target,float yaw){
        var away=base.subtract(target).multiply(1,0,1);
        if(away.horizontalLength()>=5)return base;
        if(away.lengthSquared()<0.00001){
            double radians=Math.toRadians(yaw);
            away=new Vec3d(Math.sin(radians),0,-Math.cos(radians));
        }
        return new Vec3d(target.x,base.y,target.z).add(away.normalize().multiply(5));
    }

    public static Plan create(BladeMode mode,Random random){
        return switch(mode){
            case UNPREDICTABLE -> new Plan(mode,BranchChoreography.phases(random),
                    BranchChoreography.offsets(),BranchChoreography.POSE_END,false);
            case CHEATING -> new Plan(mode,new int[]{12,13,12,14},
                    new int[]{0,BranchChoreography.WAVE,BranchChoreography.WAVE*2,
                            BranchSwitchTimeline.LOCKED_DASH_START},
                    BranchSwitchTimeline.LOCKED_END,false);
            case ACCELERATE -> new Plan(mode,new int[]{SwordDance.HUNT_DOWNSLASH},new int[]{0},8,false);
            case REUNION -> new Plan(mode,new int[]{37},new int[]{0},ReunionJumpTimeline.ECHO_END,false);
            case BASE -> throw new IllegalArgumentException("BASE has no branch skill");
        };
    }

    public static int preludeDuration(List<Plan> plans){
        int[] durations=new int[plans.size()];
        for(int i=0;i<plans.size();i++)durations[i]=plans.get(i).duration();
        return DimensionalCutTimeline.preludeDuration(durations);
    }
}
