package com.miseru.starblades.mixin.client;

import com.miseru.starblades.client.EgoStage;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class EgoDaylightMixin {
    @Inject(method="getTimeOfDay()J",at=@At("RETURN"),cancellable=true)
    private void starblades$noon(CallbackInfoReturnable<Long> ci){
        if(((World)(Object)this).isClient && EgoStage.active())
            ci.setReturnValue(Math.floorDiv(ci.getReturnValue(),24000L)*24000L+6000L);
    }
}
