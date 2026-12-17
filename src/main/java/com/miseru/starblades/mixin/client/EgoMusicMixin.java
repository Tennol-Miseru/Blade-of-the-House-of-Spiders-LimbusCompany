package com.miseru.starblades.mixin.client;

import com.miseru.starblades.client.CombatMusic;
import net.minecraft.client.sound.MusicTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MusicTracker.class)
public abstract class EgoMusicMixin {
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void starblades$pauseMusic(CallbackInfo ci){
        if(CombatMusic.playing())ci.cancel();
    }
}
