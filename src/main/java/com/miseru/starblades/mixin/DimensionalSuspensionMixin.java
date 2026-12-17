package com.miseru.starblades.mixin;

import com.miseru.starblades.BladeSkills;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suspend non-player entity ticks in the dimensional field for the entire sequence. */
@Mixin(ServerWorld.class)
public abstract class DimensionalSuspensionMixin {
    @Inject(method="tickEntity",at=@At("HEAD"),cancellable=true)
    private void starblades$dimensionalSuspension(Entity entity,CallbackInfo ci){
        if(entity instanceof net.minecraft.entity.player.PlayerEntity)return;
        if(com.miseru.starblades.Awakening.bound(entity)||BladeSkills.dimensionalSuspends((ServerWorld)(Object)this,entity))ci.cancel();
    }
}
