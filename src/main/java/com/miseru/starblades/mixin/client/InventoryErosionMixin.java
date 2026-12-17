package com.miseru.starblades.mixin.client;

import com.miseru.starblades.client.MetaVisual;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only texture draws are intercepted; slots, item stacks, hover and input are untouched. */
@Mixin(DrawContext.class)
public abstract class InventoryErosionMixin {
    @Unique private boolean starblades$inventoryTile;
    @Shadow abstract void drawTexturedQuad(Identifier texture,int x1,int x2,int y1,int y2,int z,float u1,float u2,float v1,float v2);

    @Inject(method="drawTexturedQuad(Lnet/minecraft/util/Identifier;IIIIIFFFF)V",at=@At("HEAD"),cancellable=true)
    private void starblades$inventory(Identifier texture,int x1,int x2,int y1,int y2,int z,float u1,float u2,float v1,float v2,CallbackInfo ci) {
        if(starblades$inventoryTile || !MetaVisual.active() || !texture.getNamespace().equals("minecraft"))return;
        String path=texture.getPath();
        if(!path.equals("textures/gui/container/inventory.png") && !path.equals("textures/gui/container/creative_inventory/tab_inventory.png"))return;
        if(x2<=x1 || y2<=y1)return;
        ci.cancel();
        if(MetaVisual.erosion>=9)return;
        // 11 x 11 stable spatial tiles; gcd(37,121)=1, so all have distinct deletion ranks.
        starblades$inventoryTile=true;
        try {
            for(int row=0;row<11;row++)for(int col=0;col<11;col++){
                if(MetaVisual.missingInventoryTile(row*11+col,121))continue;
                int a=x1+(x2-x1)*col/11,b=x1+(x2-x1)*(col+1)/11;
                int c=y1+(y2-y1)*row/11,d=y1+(y2-y1)*(row+1)/11;
                if(a==b||c==d)continue;
                float ua=u1+(u2-u1)*(a-x1)/(x2-x1),ub=u1+(u2-u1)*(b-x1)/(x2-x1);
                float va=v1+(v2-v1)*(c-y1)/(y2-y1),vb=v1+(v2-v1)*(d-y1)/(y2-y1);
                drawTexturedQuad(texture,a,b,c,d,z,ua,ub,va,vb);
            }
        }finally{starblades$inventoryTile=false;}
    }
    @Inject(method="drawGuiTexture(Lnet/minecraft/util/Identifier;IIII)V",at=@At("HEAD"),cancellable=true)
    private void starblades$emptyEquipment(Identifier texture,int x,int y,int w,int h,CallbackInfo ci){
        if(!MetaVisual.active()||MetaVisual.erosion<9||!texture.getNamespace().equals("minecraft")||!(MinecraftClient.getInstance().currentScreen instanceof InventoryScreen))return;
        String path=texture.getPath();
        if(path.contains("empty_armor_slot")||path.contains("empty_slot")||path.contains("empty_offhand_slot"))ci.cancel();
    }
}
