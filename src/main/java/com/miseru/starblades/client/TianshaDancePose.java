package com.miseru.starblades.client;

import com.miseru.starblades.SwordDance;
import net.minecraft.client.render.entity.model.PlayerEntityModel;

/** Arm-only slashes synchronized to the three server strike windows. */
public final class TianshaDancePose {
    private TianshaDancePose() {}
    public static boolean active(int phase) {
        return phase==SwordDance.ERASE_DASH || SwordDance.isNormal(phase) && !SwordDance.dihui(phase) && !SwordDance.isDual(phase);
    }
    public static void apply(PlayerEntityModel<?> model, int phase, float tick) {
        swingArm(model.rightArm, phase, tick, false);
        if(phase==SwordDance.ERASE_DASH){
            float k=Math.clamp(Math.min(tick/4,(15-tick)/5),0,1);
            float stroke=SwordDance.downstroke(phase,tick);
            model.leftArm.setAngles(-.42f+.6f*k+.25f*stroke,.22f*k,.32f*k);
            ThrustKnee.set(model.leftArm,-.35f*k);
            model.leftSleeve.copyTransform(model.leftArm);
        }
        model.rightSleeve.copyTransform(model.rightArm);
    }
    public static void swingArm(net.minecraft.client.model.ModelPart arm, int phase, float tick, boolean left) {
        DihuiComboPose.cuttingArm(arm,phase,tick,left);
    }
}
