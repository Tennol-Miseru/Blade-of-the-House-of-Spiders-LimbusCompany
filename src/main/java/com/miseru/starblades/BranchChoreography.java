package com.miseru.starblades;

import java.util.*;

/** Accelerated Rien V-key timing: 6-tick opening, eight 4-tick forms, then the unchanged 32-tick ninth finisher. */
public final class BranchChoreography {
    private BranchChoreography() {}
    public static final int OPEN=4, CUT=5, CONTACT=2, CUT_COUNT=8, FINISH=16, FINISH_SWING=10, FINISH_CONTACT=5;
    public static final int FINAL_START=OPEN+CUT*CUT_COUNT, END=FINAL_START+FINISH;
    // Both the live player and the dimensional echo hold the ninth pose for one second after impact.
    public static final int POSE_END=FINAL_START+FINISH_CONTACT+20;
    public static final int WAVE=12, WAVE_CONTACT=5, WAVE_END=3*WAVE, DASH_CONTACT=4, DASH_LENGTH=10;
    public static final int CHEATING_END=WAVE_END+DASH_LENGTH, AIR_END=WAVE_END+3;
    /**
     * Furioso-style form selection: every cut independently chooses any of the
     * eight forms. Only an immediate repeat is excluded; non-adjacent repeats
     * and missing forms are intentional. Each selected source clip is sampled
     * directly by FuriosoPose and restarted at the next server-authored beat.
     */
    public static int[] order(Random random) {
        int[] result = new int[CUT_COUNT];
        for(int i=0;i<CUT_COUNT;i++)result[i]=i+1;
        for(int i=CUT_COUNT-1;i>0;i--){
            int j=random.nextInt(i+1),tmp=result[i];
            result[i]=result[j];result[j]=tmp;
        }
        return result;
    }
    public static int[] phases(Random random){int[] result=new int[10];System.arraycopy(order(random),0,result,1,CUT_COUNT);result[9]=9;return result;}
    public static int[] offsets(){int[] result=new int[10];for(int i=1;i<10;i++)result[i]=OPEN+(i-1)*CUT;return result;}
    public static int cutStart(int index){return OPEN+index*CUT;}
    public static int waveHit(int index){return index*WAVE+WAVE_CONTACT;}
    public static int[] waveOffsets(boolean target){return target?new int[]{0,WAVE,2*WAVE,WAVE_END}:new int[]{0,WAVE,2*WAVE};}
    public static int replayLength(int phase){return phase==9?FINISH:phase==16?15:phase==37?ReunionJumpTimeline.ACTION_TICKS:(phase==12||phase==13)?WAVE:(phase>=1&&phase<=8)?CUT:4;}
    public static boolean trailActive(int phase,long elapsed){
        if(phase==12||phase==13)return elapsed>=WAVE_CONTACT-2&&elapsed<=WAVE_CONTACT+2;
        if(phase>=1&&phase<=8)return elapsed>=Math.max(0,CONTACT)&&elapsed<=Math.min(CUT-1,CONTACT+3);
        return switch(phase){case 0,54->false;case 9->elapsed>=3&&elapsed<=14;case 14->elapsed>=2&&elapsed<=6;case 37->elapsed>=9&&elapsed<=12;case 16->elapsed>=10&&elapsed<=14;default->true;};
    }
    public static boolean joined(int a,int b){return (a==0&&b>=1&&b<=8&&b%2==1)||(a>=1&&a<=8&&b>=1&&b<=8&&a%2!=b%2)||(a>=1&&a<=8&&a%2==0&&b==9)||(a==12&&b==13)||(a==13&&b==12);}
}
