package com.miseru.starblades;

/** Director selects an active branch without ever delaying or restarting an actor. */
public final class DimensionalCameraPolicy {
    private DimensionalCameraPolicy(){}
    /** Bits 1..4 identify visible branch actors. Zero means use the owner's shot. */
    public static int choose(double age,int mask){
        if(age<0)return 0;
        int preferred;
        // Show Hunt's paired downslash first, Reunion's aerial descent next,
        // then intercut the three waves and the Tian Sha finisher with Furioso.
        if(age<8&&available(mask,3))preferred=3;
        else if(age<14&&age>=8&&available(mask,4))preferred=4;
        else if(age<6||(age>=12&&age<18)||(age>=24&&age<30)
                ||(age>=BranchSwitchTimeline.LOCKED_DASH_START&&age<BranchSwitchTimeline.LOCKED_END))preferred=2;
        else preferred=1;
        if(available(mask,preferred))return preferred;
        for(int branch:new int[]{1,2,4,3})if(available(mask,branch))return branch;
        return 0;
    }
    private static boolean available(int mask,int branch){return (mask&(1<<branch))!=0;}
}
