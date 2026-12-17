package com.miseru.starblades.mixin.client;

import com.miseru.starblades.client.DimensionalSkylight;
import com.miseru.starblades.client.EgoStage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BackgroundRenderer.class)
public abstract class DimensionalFogMixin {
    @Shadow private static float red;
    @Shadow private static float green;
    @Shadow private static float blue;

    @Inject(method="render", at=@At("TAIL"))
    private static void starblades$atmosphere(Camera camera,float delta,ClientWorld world,int distance,float darkness,CallbackInfo ci){
        float a=DimensionalSkylight.strength(delta)*.72f;
        float blood=EgoStage.afterglow(delta)*.79f*(1-a);
        if((a<=0&&blood<=0) || camera.getSubmersionType()!=CameraSubmersionType.NONE) return;
        float light=MathHelper.clamp(.25f+red*.25f+green*.5f+blue*.25f, .25f, 1f);
        red=MathHelper.lerp(a,red,.24f*light);
        green=MathHelper.lerp(a,green,.52f*light);
        blue=MathHelper.lerp(a,blue,.9f*light);
        red=MathHelper.lerp(blood,red,.83f*light);
        green=MathHelper.lerp(blood,green,.054f*light);
        blue=MathHelper.lerp(blood,blue,.064f*light);
        RenderSystem.clearColor(red,green,blue,0);
    }
}
