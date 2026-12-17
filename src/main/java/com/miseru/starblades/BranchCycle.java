package com.miseru.starblades;
/** Cursor is the last successfully activated branch (0 = no branch yet). */
public final class BranchCycle {
    private BranchCycle() {}
    public static int next(int last, int unlockedMask) {
        if(last<0||last>4)last=0;
        for(int i=1;i<=4;i++) {
            int candidate=1+Math.floorMod(last+i-1,4);
            if((unlockedMask & (1<<(candidate-1)))!=0)return candidate;
        }
        return 0;
    }
}
