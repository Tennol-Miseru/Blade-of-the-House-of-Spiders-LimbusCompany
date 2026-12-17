package com.miseru.starblades.mixin.client;
import com.miseru.starblades.BladePackets;
import com.miseru.starblades.item.ModItems;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(MinecraftClient.class)
public class AirSlashMixin {
    @Inject(method="doAttack",at=@At("HEAD"),cancellable=true)
    private void starblades$airSlash(CallbackInfoReturnable<Boolean> ci){
        if(com.miseru.starblades.client.BladeAnimations.pursuitLocked()){ci.setReturnValue(false);return;}
        var c=(MinecraftClient)(Object)this;
        if(c.player!=null&&!c.player.isSpectator()&&ClientPlayNetworking.canSend(BladePackets.Action.ID)&&
                (com.miseru.starblades.BladeHandLayout.selected(c.player)!=com.miseru.starblades.BladeStance.Role.NONE)){
            com.miseru.starblades.client.BladeAnimations.noteAttack();
            ClientPlayNetworking.send(new BladePackets.Action(3));ci.setReturnValue(false);
        }
    }
    @org.spongepowered.asm.mixin.Unique private boolean starblades$consumedUse;
    @Inject(method="handleInputEvents",at=@At("HEAD"))
    private void starblades$releaseUse(CallbackInfo ci){
        if(!((MinecraftClient)(Object)this).options.useKey.isPressed())starblades$consumedUse=false;
    }
    @Inject(method="doItemUse",at=@At("HEAD"),cancellable=true)
    private void starblades$lockUse(CallbackInfo ci){
        if(com.miseru.starblades.client.BladeAnimations.pursuitLocked()){ci.cancel();return;}
        var c=(MinecraftClient)(Object)this;
        if(c.player!=null && c.player.getMainHandStack().isOf(ModItems.DI_HUI_STAR_BLADE)
                && !c.player.isSneaking() && !com.miseru.starblades.client.GhostRenderer.localMark()
                && (c.options.attackKey.isPressed() || com.miseru.starblades.SwordDance.isNormal(
                    com.miseru.starblades.client.BladeAnimations.currentPhase(c.player.getId())))
                && ClientPlayNetworking.canSend(BladePackets.Action.ID)){
            if(!starblades$consumedUse)ClientPlayNetworking.send(new BladePackets.Action(BladePackets.DIHUI_COMBO_DASH));
            starblades$consumedUse=true;
            ci.cancel();
            return;
        }
        if(c.player!=null && !c.player.isSpectator()
                && c.player.getMainHandStack().isOf(ModItems.DI_HUI_STAR_BLADE)
                && !com.miseru.starblades.BladeHandLayout.usesBranchWheel(c.player)
                && (c.player.isSneaking() || com.miseru.starblades.client.GhostRenderer.localMark())
                && ClientPlayNetworking.canSend(BladePackets.Action.ID)){
            if(!starblades$consumedUse)ClientPlayNetworking.send(new BladePackets.Action(BladePackets.DIHUI_MARK_USE));
            starblades$consumedUse=true;
            ci.cancel();
        }
    }
    @Inject(method="handleBlockBreaking",at=@At("HEAD"),cancellable=true)
    private void starblades$noVanillaMining(boolean breaking,CallbackInfo ci){
        var c=(MinecraftClient)(Object)this;
        if(c.player!=null&&!c.player.isSpectator()&&ClientPlayNetworking.canSend(BladePackets.Action.ID)&&
                (com.miseru.starblades.BladeHandLayout.selected(c.player)!=com.miseru.starblades.BladeStance.Role.NONE))ci.cancel();
    }
}
