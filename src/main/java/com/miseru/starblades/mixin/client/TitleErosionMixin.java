package com.miseru.starblades.mixin.client;
import com.miseru.starblades.client.MetaVisual;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(MinecraftClient.class)
public class TitleErosionMixin {
    @Inject(method="getWindowTitle",at=@At("RETURN"),cancellable=true)
    private void starblades$eraseTitle(CallbackInfoReturnable<String> cir) { cir.setReturnValue(MetaVisual.erase(cir.getReturnValue())); }
}
