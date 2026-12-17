package com.miseru.starblades;
/** Shared server/client sheath clock. Drawing is immediate; auto-stow waits for five idle seconds. */
public final class AutoSheathTimeline {
    private AutoSheathTimeline(){}
    /** Kept as zero-valued compatibility constants so no caller can reintroduce a draw delay. */
    public static final int DRAW_TICKS=0, DRAW_VISIBLE=0, STOW_TICKS=15, INSERT_TICK=8, COMBO_GRACE=100;
    public static boolean isDraw(int phase){return phase==SwordDance.IAIDO_DRAW||phase==SwordDance.DIHUI_DRAW||phase==SwordDance.TIANSHA_DRAW;}
    public static boolean isStow(int phase){return phase==SwordDance.IAIDO_STOW||phase==SwordDance.DIHUI_STOW||phase==SwordDance.TIANSHA_STOW;}
    public static boolean drawnDuringTransition(int phase,long age){return isDraw(phase)?age>=0:isStow(phase)&&age<INSERT_TICK;}
    public static int draw(boolean dihui){return dihui?SwordDance.DIHUI_DRAW:SwordDance.TIANSHA_DRAW;}
    public static int stow(boolean dihui){return dihui?SwordDance.DIHUI_STOW:SwordDance.TIANSHA_STOW;}
}
