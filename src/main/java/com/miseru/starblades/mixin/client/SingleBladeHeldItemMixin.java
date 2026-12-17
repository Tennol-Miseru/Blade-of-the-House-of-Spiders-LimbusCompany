package com.miseru.starblades.mixin.client;

import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.client.BladePresentation;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(HeldItemFeatureRenderer.class)
public abstract class SingleBladeHeldItemMixin {
    @ModifyVariable(method="renderItem",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private ItemStack starblades$display(ItemStack value, LivingEntity entity, ItemStack original, ModelTransformationMode mode, Arm arm, MatrixStack matrices, VertexConsumerProvider vertices,int light){
        if(value.getItem() instanceof com.miseru.starblades.Awakening)return ItemStack.EMPTY;
        return entity instanceof AbstractClientPlayerEntity p
                ?BladePresentation.stack(p,BladeHandLayout.handForSide(p,arm==Arm.LEFT)):value;
    }
}
