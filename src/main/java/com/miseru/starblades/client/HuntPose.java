package com.miseru.starblades.client;

import com.miseru.starblades.SwordDance;
import net.minecraft.client.render.entity.model.PlayerEntityModel;

/**
 * Direct port of Valencina v0.1.122 FullBodyChoreography pose 14 (paired overhead
 * downslash). The right hand carries Di Hui; the left hand carries its saya.
 * Values and timing are retained from the donor's five authored keyframes.
 */
public final class HuntPose {
    public static final int YAW=0, BOB=1, FORWARD=2, TORSO_X=3, TORSO_Y=4, TORSO_Z=5;
    public static final int RIGHT_X=6, RIGHT_Y=7, RIGHT_Z=8, LEFT_X=9, LEFT_Y=10, LEFT_Z=11;
    public static final int RIGHT_LEG_X=12, RIGHT_LEG_Y=13, RIGHT_LEG_Z=14;
    public static final int LEFT_LEG_X=15, LEFT_LEG_Y=16, LEFT_LEG_Z=17;
    public static final int HEAD_X=18, HEAD_Y=19, HEAD_Z=20;
    public static final int COORDS=21;

    private static final float[][] DOWNSLASH={
        {0,0,-.2f,-.2f,-4,0,0,-174,-18,-28,-174,18,28,14,-8,-8,-14,8,8,0,0,0},
        {2,0,-.8f,.1f,-8,0,0,-178,-16,-26,-178,16,26,30,-10,-10,-32,10,10,4,0,0},
        {4,0,-1.5f,1.0f,-10,0,0,-18,-12,-10,-24,12,10,48,-12,-12,-42,12,12,8,0,0},
        {6,0,-.8f,.6f,-6,0,0,88,-26,-26,96,26,26,22,-6,-6,-20,6,6,3,0,0},
        {8,0,0,0,0,0,0,118,-26,-28,128,26,28,6,-4,-2,8,4,2,0,0,0}
    };

    private HuntPose(){}
    public static boolean active(int phase){return phase==SwordDance.HUNT_DOWNSLASH;}
    public static boolean trailActive(float age){return age>=1.0f&&age<=6.5f;}
    private static float rad(float degrees){return (float)Math.toRadians(degrees);}
    private static float clamp(float v,float lo,float hi){return Math.max(lo,Math.min(hi,v));}
    private static float smooth(float t){t=clamp(t,0,1);return t*t*(3-2*t);}

    /** Returns the same 21 channels as Valencina FullBodyChoreography.sample(). */
    public static float[] sample(float age){
        float time=clamp(age,0,8);
        int upper=1;
        while(upper<DOWNSLASH.length&&time>DOWNSLASH[upper][0])upper++;
        if(upper>=DOWNSLASH.length)upper=DOWNSLASH.length-1;
        float[] a=DOWNSLASH[upper-1],b=DOWNSLASH[upper];
        float span=b[0]-a[0];
        float fraction=span<=0?1:smooth((time-a[0])/span);
        float[] result=new float[COORDS];
        for(int i=0;i<COORDS;i++)result[i]=a[i+1]+(b[i+1]-a[i+1])*fraction;
        return result;
    }

    /** Applies the source's full-body pose to a vanilla PlayerEntityModel. */
    public static void apply(PlayerEntityModel<?> model,float age){
        float[] a=sample(age);float torsoY=a[TORSO_Y],torsoZ=a[TORSO_Z];
        model.body.pitch+=rad(a[TORSO_X]);
        model.body.yaw+=rad(torsoY);
        model.body.roll+=rad(torsoZ);
        model.rightArm.pitch=rad(a[RIGHT_X]);
        model.rightArm.yaw=rad(a[RIGHT_Y]+torsoY*.65f);
        model.rightArm.roll=rad(a[RIGHT_Z]+torsoZ*.45f);
        model.leftArm.pitch=rad(a[LEFT_X]);
        model.leftArm.yaw=rad(a[LEFT_Y]+torsoY*.65f);
        model.leftArm.roll=rad(a[LEFT_Z]+torsoZ*.45f);
        model.rightLeg.pitch=rad(a[RIGHT_LEG_X]);
        model.rightLeg.yaw=rad(a[RIGHT_LEG_Y]);
        model.rightLeg.roll=rad(a[RIGHT_LEG_Z]);
        model.leftLeg.pitch=rad(a[LEFT_LEG_X]);
        model.leftLeg.yaw=rad(a[LEFT_LEG_Y]);
        model.leftLeg.roll=rad(a[LEFT_LEG_Z]);
        model.head.pitch+=rad(a[HEAD_X]);
        model.head.yaw+=rad(a[HEAD_Y]+torsoY*.45f);
        model.head.roll=rad(a[HEAD_Z]);
        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
    }
}
