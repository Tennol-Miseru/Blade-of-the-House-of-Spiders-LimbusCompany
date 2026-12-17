package com.miseru.starblades;

/** Shared server/client sword-dance form metadata. Di Hui: three light strokes followed by three heavy strokes; Tian Sha: three direct strokes per input. */
public final class SwordDance {
    public static final int FREE_THRUST_TICKS=12, THRUST_LINK_TICKS=3;
    private SwordDance() {}
    public static boolean lunge(net.minecraft.entity.LivingEntity player,long startTick,int phase) {
        double yaw=Math.toRadians(player.getYaw());
        double forward=-(player.getX()-player.prevX)*Math.sin(yaw)+(player.getZ()-player.prevZ)*Math.cos(yaw);
        if (forward < -.012 || player.forwardSpeed < -.01f) return false;
        long seed=player.getUuid().getLeastSignificantBits() ^ Long.rotateLeft(startTick*0x9e3779b97f4a7c15L,17) ^ phase;
        return new java.util.SplittableRandom(seed).nextInt(5)==0;
    }
    public static final int FIRST=29, LAST=36, REUNION_OPEN=37, DUAL_FIRST=38, DUAL_LAST=41, IAIDO_DRAW=42, IAIDO_STOW=43, FAST_FIRST=44, FAST_LAST=47, DIHUI_STOW=48, TIANSHA_STOW=49, TIANSHA_READY=50, TIANSHA_DRAW=51, CANCEL_POSE=52, DIHUI_DRAW=53, BRANCH_IDLE=54, HUNT_DOWNSLASH=55, FREE_THRUST=56, SEATED_SLASH=57, HEAVY_FIRST=58, HEAVY_LAST=60, ERASE_DASH=61, HUNT_LIGHT=62, HUNT_HEAVY=65, MAX_PHASE=67;
    // Encode tempo in the pose so remote clients and delayed echoes retain the original timing.
    public static boolean huntCombo(int phase){return phase>=HUNT_LIGHT && phase<=MAX_PHASE;}
    public static int attackPhase(int step,boolean dihui,boolean dual,boolean hunting){
        if(hunting && !dual)return dihui?HUNT_LIGHT+step:fastPhase(step);
        return dihui&&step>=3?HEAVY_FIRST+step-3:phase(step,dihui,dual);
    }
    public static boolean isSheathTransition(int phase){return phase==IAIDO_DRAW||phase==IAIDO_STOW||phase==DIHUI_DRAW||(phase>=DIHUI_STOW&&phase<=TIANSHA_DRAW);}
    public static boolean accelerated(int phase){return phase>=FAST_FIRST&&phase<=FAST_LAST;}
    public static int fastPhase(int step){return FAST_FIRST+Math.floorMod(step,4);}
    private static int basePhase(int phase){if(huntCombo(phase))return phase<HUNT_HEAVY?FIRST+phase-HUNT_LIGHT:HEAVY_FIRST+phase-HUNT_HEAVY;
        return accelerated(phase)?33+phase-FAST_FIRST:phase;}
    public static final int SEATED_TICKS=80;
    public static boolean heavy(int phase){phase=basePhase(phase);return phase>=HEAVY_FIRST && phase<=HEAVY_LAST;}
    public static boolean isNormal(int phase){return huntCombo(phase)||heavy(phase)|| (phase>=FIRST&&phase<=LAST)||isDual(phase)||accelerated(phase);}
    public static boolean isDual(int phase){return phase>=DUAL_FIRST&&phase<=DUAL_LAST;}
    public static boolean dihui(int phase){return huntCombo(phase)||heavy(phase)||(phase>=29&&phase<=32)||(isDual(phase)&&phase<DUAL_LAST); }
    public static int form(int phase){return heavy(phase)?basePhase(phase)-HEAVY_FIRST+1:isDual(phase)?phase-DUAL_FIRST:(basePhase(phase)-FIRST)%4;}
    public static int phase(int step,boolean dihui,boolean dual){
        int n=Math.floorMod(step,4);
        return dual?DUAL_FIRST+n:(dihui?29+n:33+n);
    }
    public static boolean dihuiCombo(int phase){return huntCombo(phase)||heavy(phase)||phase>=29&&phase<=32;}
    public static int duration(int phase){if(phase==ERASE_DASH)return 15;if(huntCombo(phase))return heavy(phase)?18:9;return heavy(phase)?24:dihui(phase)?12:accelerated(phase)?9:18;}
    public static int contact(int phase){if(phase==ERASE_DASH)return 7;if(huntCombo(phase))return heavy(phase)?6:4;return heavy(phase)?8:accelerated(phase)?3:5;}
    public static int strikeCount(int phase){if(phase==ERASE_DASH)return 1;return dihui(phase)?1:3;}
    public static int strikeTick(int phase,int index){return contact(phase)+index*(accelerated(phase)?2:5);}
    public static float strikeTilt(int phase,int index){if(phase==ERASE_DASH)return -.96f;if(!dihui(phase)){
        if(isDual(phase))return index==1?-.95f:.95f;
        return switch((form(phase)+index)%4){case 0->.08f;case 1->-.89f;case 2->.81f;default->-1.45f;};
    }
        return switch(form(phase)){case 0->0f;case 1->-.82f;case 2->.82f;default->-1.56f;};}
    public static float strikeFactor(int phase,int index){return dihui(phase)?1f:index==2?.4f:.3f;}

    private static float ease(float x){
        x=Math.max(0,Math.min(1,x));
        return x*x*(3-2*x);
    }
    /** Negative during anticipation, positive through the low follow-through. */
    public static float downstroke(int phase,float age){
        // Dash ages 4..7, one diagonal arc through contact, then settle low.
        if(phase==ERASE_DASH)return 1.1f*(-ease(age/4)+2*ease((age-5)/4))*(1-ease((age-10)/5));
        if(!dihui(phase)){
            float last=0,pose=0;
            for(int i=0;i<3;i++){
                float end=strikeTick(phase,i)+.5f,goal=i==1?-1:1;
                if(age<=end)return pose+(goal-pose)*ease((age-last)/(end-last));
                last=end;pose=goal;
            }
            return pose*(1-ease((age-last)/(duration(phase)-last)));
        }
        float hit=contact(phase);
        float wind=ease(age/(hit-1));
        float slash=ease((age-hit+1)/2);
        float recover=ease((age-hit-2)/(duration(phase)-hit-2));
        return (heavy(phase)?1.16f:1f)*(-wind+2*slash)*(1-recover);
    }
    public static boolean trailActive(int phase,long elapsed){for(int i=0;i<strikeCount(phase);i++){int t=strikeTick(phase,i);if(elapsed>=t-2&&elapsed<=t+2)return true;}return false;}
    public static float tilt(int phase){if(dihuiCombo(phase))return strikeTilt(phase,0);return switch(form(phase)){case 0->.85f;case 1->-.75f;case 2->(!isDual(phase)&&!dihui(phase))?-.95f:.12f;default->(!isDual(phase)&&dihui(phase))?-.85f:1.45f;};}
    public static float radius(int phase){return form(phase)==3?4.1f:3.5f;}
    public static float factor(int phase){return form(phase)==3?1.25f:1f;}
    public static float branchTilt(int phase){return switch(phase){case 1->.85f;case 2->-.75f;case 3->.12f;case 4->-1.25f;case 5->.95f;case 6->-.95f;case 7->.65f;case 8->-.12f;default->1.45f;};}
    public static String clip(int phase){return (accelerated(phase)?"tiansha_fast_":isDual(phase)?"dual_dance_":dihui(phase)?"sword_dance_":"tiansha_dance_")+form(phase);}
}
