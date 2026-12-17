package com.miseru.starblades.client;

import net.minecraft.client.model.ModelPart;

public interface ThrustKnee {
    float starblades$bend();
    void starblades$bend(float radians);

    float starblades$twist();
    void starblades$twist(float radians);

    float starblades$spinePitch();
    void starblades$spinePitch(float radians);

    static void elbowSocket(ModelPart arm, net.minecraft.client.util.math.MatrixStack matrices) {
        float angle=((ThrustKnee)(Object)arm).starblades$bend();
        if(angle>=0) return;
        matrices.translate(0,.25,0);
        matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotation(angle));
        matrices.translate(0,-.25,0);
    }

    static void slashElbows(net.minecraft.client.render.entity.model.PlayerEntityModel<?> model,float fold) {
        float bend=-Math.min(1.25f,Math.max(.12f,fold));
        set(model.rightArm,bend);
        model.rightArm.pitch-=bend*.48f;
        set(model.leftArm,-.65f);
        model.leftArm.pitch+=.28f;
    }

    static void set(ModelPart part, float angle) {
        ((ThrustKnee)(Object)part).starblades$bend(angle);
    }
}
