package com.miseru.starblades.client;

import net.minecraft.client.util.math.MatrixStack;

/** Vanilla player renderer scale; GhostRenderer explicitly disables the child render path. */
public final class PlayerModelDimensions {
    public static final float ADULT_VISUAL_SCALE=.9375F;
    public static final float FOOT_ANCHOR_Y=1.501F;
    public static final float TARGET_VISUAL_HEIGHT=1.875F;
    private PlayerModelDimensions(){}
    public static void apply(MatrixStack matrices){
        matrices.scale(-ADULT_VISUAL_SCALE,-ADULT_VISUAL_SCALE,ADULT_VISUAL_SCALE);
        matrices.translate(0.0,-FOOT_ANCHOR_Y,0.0);
    }
}
