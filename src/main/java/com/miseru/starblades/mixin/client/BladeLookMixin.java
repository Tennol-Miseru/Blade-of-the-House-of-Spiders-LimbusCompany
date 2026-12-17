package com.miseru.starblades.mixin.client;

import com.miseru.starblades.client.BladeAnimations;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class BladeLookMixin {
    @Inject(method="changeLookDirection", at=@At("HEAD"), cancellable=true)
    private void starblades$lockLook(double dx,double dy,CallbackInfo ci){
        var player=MinecraftClient.getInstance().player;
        if(player==null || (Object)this!=player)return;
        if(com.miseru.starblades.client.EgoStage.active()){ci.cancel();return;}
        if(BladeAnimations.currentPhase(player.getId())==22){
            com.miseru.starblades.client.TianshaCinematicCamera.orbitCut(dx,dy);
            ci.cancel();
        }else if(BladeAnimations.pursuitLocked()){
            com.miseru.starblades.client.PursuitCamera.orbit(dx,dy);
            ci.cancel();
        }
    }
}
