package com.miseru.starblades.mixin.client;

import com.miseru.starblades.SwordDance;
import com.miseru.starblades.client.BladeAnimations;
import com.miseru.starblades.client.DimensionalSkylight;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class BladeInputMixin extends Input {
    @Inject(method="tick", at=@At("TAIL"))
    private void starblades$scriptedInput(boolean slowDown,float multiplier,CallbackInfo ci){
        var player=MinecraftClient.getInstance().player;
        if(player==null)return;
        if(com.miseru.starblades.client.EgoStage.active()||BladeAnimations.pursuitLocked()){
            movementForward=movementSideways=0;
            pressingForward=pressingBack=pressingLeft=pressingRight=jumping=sneaking=false;
        }else if(BladeAnimations.currentPhase(player.getId())==SwordDance.SEATED_SLASH
                || DimensionalSkylight.kneel(player.getId(),0)>0){
            sneaking=false;
        }
    }
}
