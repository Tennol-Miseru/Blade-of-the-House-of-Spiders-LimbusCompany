package com.miseru.starblades;

/** Shared phase boundaries for the branch-afterimage prelude and final dimensional cut. */
public final class DimensionalCutTimeline {
    /** Small visual pause after the last branch, before the real thrust. */
    public static final int POST_BRANCH_HOLD=2;
    /** Final-cut movement and damage release happen before the separate 30-tick overhead sheathing clip. */
    public static final int FREEZE_START=3, DASH=5, DASH_END=9, FREEZE_END=10;
    public static final int RELEASE=24, SHEATH_START=RELEASE, SHEATH_LOCK_TICKS=15;
    public static final int SHEATH_COMPLETE=SHEATH_START+SHEATH_LOCK_TICKS;
    public static final int SHEATH_ANIMATION_TICKS=30, END=SHEATH_START+SHEATH_ANIMATION_TICKS;
    public static final int DAMAGE_SEGMENTS=4;
    public static final double FREE_DASH_DISTANCE=7.5, TARGET_OVERTRAVEL=2.0;
    private DimensionalCutTimeline() {}

    /** Prelude length is determined only by the unlocked branch actions captured at cast start. */
    public static int preludeDuration(int... branchDurations){
        if(branchDurations==null||branchDurations.length==0)return 0;
        int total=0;
        for(int duration:branchDurations){
            if(duration<1)throw new IllegalArgumentException("Branch echo duration must be positive");
            total=Math.addExact(total,duration);
        }
        return total+POST_BRANCH_HOLD;
    }
    public static int totalDuration(int prelude){return Math.max(0,prelude)+END;}
    /** Convert the complete Y-skill clock into the final player-cut clock. */
    public static long finalAge(long sequenceAge,int prelude){return sequenceAge-prelude;}
    /** Freeze the encounter area from the first branch echo until the final cut sequence ends. */
    public static boolean frozen(long sequenceAge,int preludeTicks){
        return sequenceAge>=0&&sequenceAge<totalDuration(preludeTicks);
    }
    /** Compatibility helper for the final player-owned cut clock. */
    public static boolean frozen(long finalAge){return finalAge>=0&&finalAge<END;}
    /** Ease-out travel during the existing suspension interval, without changing hit timing. */
    public static double dashProgress(long finalAge){
        double u=Math.max(0,Math.min(1,(double)(finalAge-DASH+1)/(DASH_END-DASH+1)));
        return 1-(1-u)*(1-u);
    }
    public static float segmentDamage(float total){return total/DAMAGE_SEGMENTS;}
}
