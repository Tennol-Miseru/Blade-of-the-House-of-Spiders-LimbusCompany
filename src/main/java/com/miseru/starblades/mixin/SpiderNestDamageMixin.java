package com.miseru.starblades.mixin;

import com.miseru.starblades.data.SpiderNestDamageConfig;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Applies the Spider Nest multiplier after armour/absorption calculation and before health is reduced. */
@Mixin(LivingEntity.class)
public abstract class SpiderNestDamageMixin {
    @org.spongepowered.asm.mixin.Unique private float sb$healthBefore;
    @org.spongepowered.asm.mixin.injection.Inject(method="damage",at=@At(value="INVOKE",target="Lnet/minecraft/entity/LivingEntity;applyDamage(Lnet/minecraft/entity/damage/DamageSource;F)V"))
    private void sb$before(DamageSource src,float amount,org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci){
        sb$healthBefore=((LivingEntity)(Object)this).getHealth();
    }
    @org.spongepowered.asm.mixin.injection.Inject(method="damage",at=@At(value="INVOKE",target="Lnet/minecraft/entity/LivingEntity;applyDamage(Lnet/minecraft/entity/damage/DamageSource;F)V",shift=At.Shift.AFTER))
    private void sb$after(DamageSource src,float amount,org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci){
        var victim=(LivingEntity)(Object)this;
        if(src.getAttacker() instanceof net.minecraft.server.network.ServerPlayerEntity p && victim!=p)
            com.miseru.starblades.Awakening.credit(p,sb$healthBefore-victim.getHealth());
    }
    @ModifyArgs(method="damage(Lnet/minecraft/entity/damage/DamageSource;F)Z",
        at=@At(value="INVOKE",target="Lnet/minecraft/entity/LivingEntity;applyDamage(Lnet/minecraft/entity/damage/DamageSource;F)V"),require=1)
    private void starblades$scaleSpiderNestDamage(Args args){
        DamageSource source=(DamageSource)args.get(0);float amount=((Float)args.get(1)).floatValue();
        float scaled=SpiderNestDamageConfig.scale((LivingEntity)(Object)this,source,amount);
        if(Float.isFinite(scaled)&&scaled>=0)args.set(1,scaled);
    }
}
