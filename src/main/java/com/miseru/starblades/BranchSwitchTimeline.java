package com.miseru.starblades;

import java.util.Arrays;

/** Weapon ownership is encoded in phase IDs, not inferred from a previous render packet. */
public final class BranchSwitchTimeline {
    private BranchSwitchTimeline() {}
    public static final int DIHUI_STOW=SwordDance.DIHUI_STOW, TIANSHA_STOW=SwordDance.TIANSHA_STOW, TIANSHA_READY=SwordDance.TIANSHA_READY, TIANSHA_DRAW=SwordDance.TIANSHA_DRAW;
    public static final int INSERT_TICK=AutoSheathTimeline.INSERT_TICK, STOW_LENGTH=AutoSheathTimeline.STOW_TICKS, READY_LENGTH=3;
    public static final int LOCKED_DASH_START=BranchChoreography.WAVE_END;
    public static final int LOCKED_END=LOCKED_DASH_START+BranchChoreography.DASH_LENGTH;
    public record Sequence(int[] phases,int[] offsets,int end,int busyEnd) {}
    public static Sequence returning(int[] phases,int[] offsets,int end,boolean finalDihui) {
        int n=phases.length;
        int[] p=Arrays.copyOf(phases,n+3),t=Arrays.copyOf(offsets,n+3);
        p[n]=SwordDance.BRANCH_IDLE;t[n]=end;
        p[n+1]=finalDihui?DIHUI_STOW:TIANSHA_STOW;t[n+1]=end+AutoSheathTimeline.COMBO_GRACE;
        p[n+2]=TIANSHA_READY;t[n+2]=end+AutoSheathTimeline.COMBO_GRACE+STOW_LENGTH;
        return new Sequence(p,t,end+AutoSheathTimeline.COMBO_GRACE+STOW_LENGTH+READY_LENGTH,end);
    }
    public static Sequence cheating(boolean locked) {
        return locked?returning(new int[]{12,13,12,14},
                new int[]{0,12,24,LOCKED_DASH_START},LOCKED_END,true):
                returning(new int[]{12,13,12},BranchChoreography.waveOffsets(false),BranchChoreography.AIR_END,true);
    }
    public static boolean isStow(int phase){return phase==DIHUI_STOW||phase==TIANSHA_STOW;}
    public static boolean isTransition(int phase){return isStow(phase)||phase==TIANSHA_DRAW||phase==TIANSHA_READY;}
    public static boolean drawn(int phase,long age){if(phase==SwordDance.BRANCH_IDLE)return true;return isStow(phase)?age<INSERT_TICK:AutoSheathTimeline.isDraw(phase)&&age>=0;}
}
