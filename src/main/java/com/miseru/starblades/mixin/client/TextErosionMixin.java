package com.miseru.starblades.mixin.client;
import com.miseru.starblades.client.MetaVisual;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.OrderedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
@Mixin(TextRenderer.class)
public class TextErosionMixin {
    @ModifyVariable(method="drawLayer(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/font/TextRenderer$TextLayerType;II)F", at=@At("HEAD"),argsOnly=true,ordinal=0)
    private String starblades$eraseString(String s) { return MetaVisual.erase(s); }
    @ModifyVariable(method="drawLayer(Lnet/minecraft/text/OrderedText;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/font/TextRenderer$TextLayerType;II)F", at=@At("HEAD"),argsOnly=true,ordinal=0)
    private OrderedText starblades$eraseOrdered(OrderedText s) { return MetaVisual.erase(s); }
}
