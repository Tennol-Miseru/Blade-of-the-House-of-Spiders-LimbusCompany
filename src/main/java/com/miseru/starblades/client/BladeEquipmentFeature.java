package com.miseru.starblades.client;

import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.item.ModItems;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;

import java.util.List;

/**
 * Renders the active empty saya and the reserve loaded blade using the same
 * integrated Geo item model. Renketsuen remains a separate legacy gameplay item.
 */
public final class BladeEquipmentFeature
        extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {

    private final ItemStack backTian = new ItemStack(ModItems.TIAN_SHA_STAR_BLADE);
    private final ItemStack backDi = new ItemStack(ModItems.DI_HUI_STAR_BLADE);
    public BladeEquipmentFeature(PlayerEntityRenderer renderer) {
        super(renderer);
    }

    public static void init() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer player) {
                helper.register(new BladeEquipmentFeature(player));
            }
        });
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider vertices, int light,
                       AbstractClientPlayerEntity player, float limbAngle, float limbDistance,
                       float tickDelta, float animationProgress, float headYaw, float headPitch) {
        if (player.isInvisible()) return;

        matrices.push();
        try {
            getContextModel().body.rotate(matrices);
            renderBladeEquipment(matrices, vertices, light, player);
        } finally {
            matrices.pop();
        }
    }

    private void renderBladeEquipment(MatrixStack matrices, VertexConsumerProvider vertices,
                                      int light, AbstractClientPlayerEntity player) {
        Item active = BladeAnimations.activeBlade(player);
        boolean idle = BladePresentation.idleCarry(player);
        int stored = player == MinecraftClient.getInstance().player
                ? BladeHandLayout.storedBladeMask(player) : GhostRenderer.wearState(player.getId());
        for (Item blade : CARRY_BLADES) {
            boolean held = BladeHandLayout.holds(player, blade);
            boolean drawn = held && BladeAnimations.isBladeDrawn(player, blade);
            if (drawn && !BladeAnimations.supportSaya(player)) renderBeltSaya(matrices, vertices, light, player, blade);
            boolean storedCopy = (stored & (blade == ModItems.DI_HUI_STAR_BLADE
                    ? BladeHandLayout.CARRY_DI : BladeHandLayout.CARRY_TIAN)) != 0;
            boolean handOnBack = idle ? held && BladeHandLayout.handOf(player, blade) == net.minecraft.util.Hand.OFF_HAND
                    : held && BladeHandLayout.managed(player) && blade != active;
            if (handOnBack || (storedCopy && !held && (idle || blade != active))) {
                renderBackLoaded(matrices, vertices, light, player, blade);
            }
        }
    }

    private static final Item[] CARRY_BLADES = {ModItems.TIAN_SHA_STAR_BLADE, ModItems.DI_HUI_STAR_BLADE};

    private void renderBeltSaya(MatrixStack matrices, VertexConsumerProvider vertices, int light,
                                AbstractClientPlayerEntity player, Item blade) {
        boolean leftHip = !BladeHandLayout.isPhysicalLeft(player, blade);
        boolean curved = blade == ModItems.DI_HUI_STAR_BLADE;

        matrices.push();
        try {
            matrices.translate(
                    leftHip ? (curved ? -.145 : -.135) : (curved ? .145 : .135),
                    curved ? .545 : .49,
                    curved ? .275 : .255
            );
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(leftHip ? (curved ? -63 : -57) : (curved ? 63 : 57)));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(leftHip ? (curved ? 10 : 9) : (curved ? -10 : -9)));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180));
            renderIntegratedModel(matrices, vertices, light, player,
                    BladePresentation.visualStack(player, blade), BladeRenderContext.Purpose.SHEATH_ONLY);
        } finally {
            matrices.pop();
        }
    }

    private void renderBackLoaded(MatrixStack matrices, VertexConsumerProvider vertices, int light,
                                  AbstractClientPlayerEntity player, Item blade) {
        boolean curved = blade == ModItems.DI_HUI_STAR_BLADE;
        matrices.push();
        try {
            matrices.translate(curved ? -.22 : -.16, .04, curved ? .234 : .186);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-35));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-90));
            matrices.scale(1.13f, 1.13f, 1.13f);
            renderIntegratedModel(matrices, vertices, light, player,
                    curved ? backDi : backTian, BladeRenderContext.Purpose.BACK);
        } finally {
            matrices.pop();
        }
    }

    private void renderIntegratedModel(MatrixStack matrices, VertexConsumerProvider vertices, int light,
                                       AbstractClientPlayerEntity player, ItemStack stack,
                                       BladeRenderContext.Purpose purpose) {
        if (stack.isEmpty()) return;
        BladeGeoRenderer.equipmentOwner=player;
        try { BladeRenderContext.run(purpose, () ->
                MinecraftClient.getInstance().getItemRenderer().renderItem(
                        stack, ModelTransformationMode.NONE, light, OverlayTexture.DEFAULT_UV,
                        matrices, vertices, player.getWorld(), player.getId()
                )
        ); }finally{BladeGeoRenderer.equipmentOwner=null;}
    }

}
