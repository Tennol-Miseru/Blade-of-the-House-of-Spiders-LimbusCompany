package com.miseru.starblades.mixin.client;

import com.miseru.starblades.client.DimensionalSkylight;
import com.miseru.starblades.client.EgoStage;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientWorld.class)
public abstract class DimensionalSkylightMixin {
    @Inject(method="getSkyColor", at=@At("RETURN"), cancellable=true)
    private void starblades$sky(Vec3d pos,float delta,CallbackInfoReturnable<Vec3d> ci){
        float a=DimensionalSkylight.strength(delta);
        if(a>0) ci.setReturnValue(ci.getReturnValue().lerp(new Vec3d(.09,.25,.65),a*.8));
        float blood=EgoStage.afterglow(delta)*(1-a);
        if(blood>0) ci.setReturnValue(ci.getReturnValue().lerp(new Vec3d(.69,.019,.046),blood*.96));
    }
    @Inject(method="getCloudsColor", at=@At("RETURN"), cancellable=true)
    private void starblades$cloud(float delta,CallbackInfoReturnable<Vec3d> ci){
        float a=DimensionalSkylight.strength(delta);
        if(a>0) ci.setReturnValue(ci.getReturnValue().lerp(new Vec3d(.36,.62,.91),a*.7));
        float blood=EgoStage.afterglow(delta)*(1-a);
        if(blood>0) ci.setReturnValue(ci.getReturnValue().lerp(new Vec3d(.94,.133,.077),blood*.87));
    }
}
