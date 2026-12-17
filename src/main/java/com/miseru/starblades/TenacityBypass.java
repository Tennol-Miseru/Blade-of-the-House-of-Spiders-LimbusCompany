package com.miseru.starblades;

import com.miseru.starblades.item.ModItems;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;
import net.minecraft.entity.damage.DamageSource;

/**
 * Temporarily suspends Lævatein's Extraordinary Tenacity only for a direct
 * damage call made by Tiansha Star Blade. The exact active effect instance
 * (including duration and amplifier) is restored immediately afterwards.
 */
public final class TenacityBypass {
    private static final Identifier EXTRAORDINARY_TENACITY =
            Identifier.of("laevatein", "extraordinary_tenacity");

    private TenacityBypass() {}

    public static boolean damage(PlayerEntity attacker, LivingEntity target,
                                 DamageSource source, float amount) {
        if (!BladeHandLayout.matches(attacker.getMainHandStack(),ModItems.TIAN_SHA_STAR_BLADE)) {
            return target.damage(source, amount);
        }

        if (!(target instanceof ServerPlayerEntity victim)) {
            return target.damage(source, amount);
        }

        RegistryEntry<StatusEffect> effect = Registries.STATUS_EFFECT
                .getEntry(EXTRAORDINARY_TENACITY)
                .orElse(null);
        if (effect == null) {
            return target.damage(source, amount);
        }

        StatusEffectInstance active = victim.getStatusEffect(effect);
        if (active == null) {
            return target.damage(source, amount);
        }

        StatusEffectInstance backup = new StatusEffectInstance(active);
        victim.removeStatusEffect(effect);
        try {
            return target.damage(source, amount);
        } finally {
            if (!victim.isDead() && !victim.hasStatusEffect(effect)) {
                victim.addStatusEffect(backup);
            }
        }
    }
}
