package com.miseru.starblades.mixin.client;
import com.miseru.starblades.client.MetaVisual;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(DrawContext.class)
public class HotbarErosionMixin {
    @Inject(method="drawGuiTexture(Lnet/minecraft/util/Identifier;IIII)V",at=@At("HEAD"),cancellable=true)
    private void starblades$hotbar(Identifier texture,int x,int y,int w,int h,CallbackInfo ci) {
        if (!MetaVisual.active() || !texture.getNamespace().equals("minecraft")) return;
        String path=texture.getPath();
        if (path.equals("hud/hotbar")) {
            ci.cancel();
            DrawContext ctx=(DrawContext)(Object)this;
            for(int i=0;i<9;i++) {
                int a=i*w/9,b=(i+1)*w/9;
                if(!MetaVisual.missing(i,0,0,9)) ctx.drawGuiTexture(texture,w,h,a,0,x+a,y,b-a,h);
            }
        } else if(path.startsWith("hud/hotbar_") && MetaVisual.erosion>=9) ci.cancel();
    }
}
