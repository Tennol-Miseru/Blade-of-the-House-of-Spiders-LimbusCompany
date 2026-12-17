package com.miseru.starblades.mixin.client;

import com.miseru.starblades.client.TianshaCinematicCamera;
import com.miseru.starblades.client.BladeAnimations;
import com.miseru.starblades.client.ReunionPose;
import com.miseru.starblades.client.CallistoThrustPose;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.render.Camera;
import net.minecraft.world.BlockView;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies the Furioso third-person shot and source-authored first-person skill camera tracks. */
@Mixin(Camera.class)
public abstract class TianshaCameraMixin {
    @Shadow private boolean thirdPerson;
    @Shadow protected abstract void setPos(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"))
    private void starblades$skillCamera(BlockView area, Entity focusedEntity,
                                          boolean thirdPerson, boolean inverseView,
                                          float tickDelta, CallbackInfo ci) {
        TianshaCinematicCamera.Shot shot = com.miseru.starblades.client.EgoStage.camera(tickDelta);
        if(shot==null)shot= com.miseru.starblades.client.PursuitCamera.sample(tickDelta);
        if(shot==null)shot=TianshaCinematicCamera.sample(tickDelta);
        if (shot != null) {
            this.thirdPerson = true;
            this.setPos(shot.position().x, shot.position().y, shot.position().z);
            this.setRotation(shot.yaw(), shot.pitch());
            return;
        }
        if (thirdPerson || !(focusedEntity instanceof AbstractClientPlayerEntity player)
                || player != MinecraftClient.getInstance().player) return;
        int phase=BladeAnimations.currentPhase(player.getId());
        float age=BladeAnimations.phaseAge(player.getId(),tickDelta);
        if(phase==37)return;
        Vec3d camera=CallistoThrustPose.firstPersonCamera(phase,age);
        if(camera.lengthSquared()>1.0e-10){
            // The donor fp_camera channel is authored in radians and is relative to the live camera basis.
            ((Camera)(Object)this).getRotation().rotateLocalX((float)camera.x)
                    .rotateLocalY((float)camera.y).rotateLocalZ((float)camera.z);
        }
    }
}
