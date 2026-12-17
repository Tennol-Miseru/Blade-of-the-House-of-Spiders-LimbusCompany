package com.miseru.starblades.item;

import com.miseru.starblades.BladeCombat;
import com.miseru.starblades.BladeSkills;
import com.miseru.starblades.BladeStance;
import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.client.BladeGeoRenderer;
import net.minecraft.client.render.item.BuiltinModelItemRenderer;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.function.Consumer;

/**
 * Shared implementation for the two physical katanas.
 *
 * GeckoLib renders the rigid sword/saya geometry only. Player actions use
 * Minecraft's native swing pipeline; no authored action animation controller
 * or competing animation clock is registered here.
 */
public final class BladeGeoItem extends SwordItem implements GeoItem {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final String modelKey;
    private final BladeStance.Role role;

    public BladeGeoItem(Settings settings, String modelKey, int damage, BladeStance.Role role) {
        super(ToolMaterials.NETHERITE,
                settings.attributeModifiers(SwordItem.createAttributeModifiers(ToolMaterials.NETHERITE, damage, -2.4F)));
        if (role == BladeStance.Role.NONE) throw new IllegalArgumentException("A blade item needs a concrete role");
        this.modelKey = modelKey;
        this.role = role;
        SingletonGeoAnimatable.registerSyncedAnimatable(this);
    }

    public String modelKey() {
        return modelKey;
    }

    public BladeStance.Role role() {
        return role;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Intentionally empty: the GeoItem is a rigid model rendered by GeckoLib; player motion is vanilla.
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        if (hand != Hand.MAIN_HAND) return TypedActionResult.pass(stack);
        if (user.isSneaking() && BladeHandLayout.usesBranchWheel(user)) return TypedActionResult.pass(stack);
        if (!world.isClient && user instanceof ServerPlayerEntity player) BladeSkills.activate(player);

        if (user.isSneaking() && !BladeHandLayout.usesBranchWheel(user)) return TypedActionResult.consume(stack);
        return TypedActionResult.success(stack, world.isClient);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        return ActionResult.PASS;
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private BladeGeoRenderer renderer;

            @Override
            public BuiltinModelItemRenderer getGeoItemRenderer() {
                if (renderer == null) renderer = new BladeGeoRenderer(BladeGeoItem.this);
                return renderer;
            }
        });
    }
}
