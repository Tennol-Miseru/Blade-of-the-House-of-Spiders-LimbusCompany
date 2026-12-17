package com.miseru.starblades;

/** A normal strike creates three independent, complete temporal replays. */
public final class DihuiEchoTimeline {
    private DihuiEchoTimeline() {}
    public static final int COUNT=3, FIRST_DELAY=1, GAP=3;
    public static final double APPROACH_DISTANCE=2.4;
    public static int duration(int phase){return SwordDance.duration(phase);}
    public static int startOffset(int phase,int index){return FIRST_DELAY+(index-1)*(SwordDance.huntCombo(phase)?2:GAP);}
    public static int contactOffset(int phase,int index){return startOffset(phase,index)+SwordDance.contact(phase);}
    public static double approachProgress(int phase,float age){
        double t=Math.max(0,Math.min(1,age/SwordDance.contact(phase)));
        return t*t*(3-2*t);
    }
}
