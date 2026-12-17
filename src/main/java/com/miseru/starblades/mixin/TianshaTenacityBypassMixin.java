package com.miseru.starblades.mixin;

import com.miseru.starblades.TenacityBypass;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Redirects the actual PlayerEntity.attack -> Entity.damage call.
 *
 * Lævatein caps the damage argument at the HEAD of PlayerEntity.damage(),
 * before applyDamage() is entered. Therefore removing the effect inside
 * applyDamage() is too late. Wrapping the call here removes the effect before
 * the cap mixin executes, then restores it after damage resolution.
 */
@Mixin(PlayerEntity.class)
public abstract class TianshaTenacityBypassMixin {
    @Redirect(
            method = "attack",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;damage(Lnet/minecraft/entity/damage/DamageSource;F)Z"
            ),
            require = 1
    )
    private boolean starblades$bypassExtraordinaryTenacity(
            Entity target, DamageSource source, float amount
    ) {
        PlayerEntity attacker = (PlayerEntity) (Object) this;
        if (target instanceof LivingEntity living) {
            return TenacityBypass.damage(attacker, living, source, amount);
        }
        return target.damage(source, amount);
    }
}
