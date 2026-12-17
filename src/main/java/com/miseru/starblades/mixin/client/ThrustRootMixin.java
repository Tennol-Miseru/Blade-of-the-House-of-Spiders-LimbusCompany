package com.miseru.starblades.mixin.client;

import com.miseru.starblades.client.*;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityRenderer.class)
public abstract class ThrustRootMixin {
    @Inject(method="setupTransforms(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/client/util/math/MatrixStack;FFFF)V",at=@At("TAIL"))
    private void starblades$lower(AbstractClientPlayerEntity p, MatrixStack m,float progress,float yaw,float delta,float scale,CallbackInfo ci){
        float age=BladeAnimations.phaseAge(p.getId(),delta);
        m.translate(0,-BranchFinishPose.horseDrop(BladeAnimations.currentPhase(p.getId()),age),0);
        float k=DimensionalSkylight.kneel(p.getId(),delta);
        if(k>0) m.translate(0,-SpaceSlashPoseAnimator.seatedDrop(k)/16,0);
        else if(SpaceSlashPoseAnimator.thrustActive(BladeAnimations.currentPhase(p.getId()),age))
            m.translate(0,-SpaceSlashPoseAnimator.hipDrop(SpaceSlashPoseAnimator.thrustAge(BladeAnimations.currentPhase(p.getId()),age))/16,0);
    }
}
