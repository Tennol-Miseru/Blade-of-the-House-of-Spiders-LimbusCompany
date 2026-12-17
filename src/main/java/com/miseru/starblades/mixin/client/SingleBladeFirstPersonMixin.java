package com.miseru.starblades.mixin.client;

import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.client.BladePresentation;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.miseru.starblades.client.DihuiFirstPerson;

@Mixin(HeldItemRenderer.class)
public abstract class SingleBladeFirstPersonMixin {
    @Inject(method="renderFirstPersonItem",at=@At("HEAD"),cancellable=true)
    private void starblades$dihuiView(AbstractClientPlayerEntity player,float tickDelta,float pitch,Hand hand,float swingProgress,ItemStack original,float equipProgress,MatrixStack matrices,VertexConsumerProvider vertices,int light,CallbackInfo ci){
        if(com.miseru.starblades.client.EgoStage.active()){ci.cancel();return;}
        if(player.getStackInHand(hand).getItem() instanceof com.miseru.starblades.Awakening)return;
        if (!DihuiFirstPerson.active(player)) {
            if (BladePresentation.loadedInHand(player,hand)) {
                DihuiFirstPerson.render(player,tickDelta,matrices,vertices,light,hand);
                ci.cancel();
            }
            return;
        }
        // Draw the two-arm rig once, even when vanilla visits both hands.
        if(hand==Hand.MAIN_HAND)DihuiFirstPerson.render(player,tickDelta,matrices,vertices,light);
        ci.cancel();
    }
    @ModifyVariable(method="renderFirstPersonItem",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private ItemStack starblades$display(ItemStack value,AbstractClientPlayerEntity player,float tickDelta,float pitch,Hand hand,float swingProgress,ItemStack original,float equipProgress,MatrixStack matrices,VertexConsumerProvider vertices,int light){
        if(player.getStackInHand(hand).getItem() instanceof com.miseru.starblades.Awakening)return ItemStack.EMPTY;
        if(BladeHandLayout.managed(player))return BladePresentation.stack(player,hand);
        ItemStack actual=player.getStackInHand(hand);
        return BladeHandLayout.matches(actual,com.miseru.starblades.item.ModItems.TIAN_SHA_STAR_BLADE)||BladeHandLayout.matches(actual,com.miseru.starblades.item.ModItems.DI_HUI_STAR_BLADE)
                ?BladePresentation.stack(player,hand):value;
    }
}
