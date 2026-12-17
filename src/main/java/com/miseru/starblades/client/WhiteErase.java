package com.miseru.starblades.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

/** Capture the posed mesh while the tracked entity still exists on the client. */
final class WhiteErase {
    private record Silhouette(Vec3d origin,List<Vector3f> vertices,long born){}
    private static final ArrayDeque<Silhouette> fades=new ArrayDeque<>();
    private static final RenderLayer LAYER=RenderLayer.getEntityTranslucentEmissive(
            Identifier.of("starblades","textures/misc/erase_white.png"),false);
    static void clear(){fades.clear();}

    static void capture(MinecraftClient client,int id){
        var entity=client.world.getEntityById(id);
        if(entity==null)return;
        var points=mesh(client,entity);
        if(points.isEmpty())return;
        if(fades.size()>=24)fades.removeFirst();
        fades.addLast(new Silhouette(entity.getLerpedPos(client.getRenderTickCounter().getTickDelta(false)),points,System.nanoTime()));
    }

    static List<Vector3f> mesh(MinecraftClient client,net.minecraft.entity.Entity entity){
        List<Vector3f> points=new ArrayList<>();
        var sink=new VertexConsumer(){
            public VertexConsumer vertex(float x,float y,float z){
                if(points.size()<65536)points.add(new Vector3f(x,y,z));
                return this;
            }
            public VertexConsumer color(int r,int g,int b,int a){return this;}
            public VertexConsumer texture(float u,float v){return this;}
            public VertexConsumer overlay(int u,int v){return this;}
            public VertexConsumer light(int u,int v){return this;}
            public VertexConsumer normal(float x,float y,float z){return this;}
        };
        float delta=client.getRenderTickCounter().getTickDelta(false);
        var renderer=client.getEntityRenderDispatcher().getRenderer(entity);
        renderer.render(entity,entity.getYaw(),delta,new MatrixStack(),layer->sink,0xf000f0);
        return points;
    }

    static void render(WorldRenderContext ctx){
        long now=System.nanoTime();
        fades.removeIf(f->now-f.born>=850_000_000L);
        if(fades.isEmpty()||ctx.consumers()==null)return;
        var out=ctx.consumers().getBuffer(LAYER);
        for(var f:fades){
            float t=(now-f.born)/850_000_000f;
            int alpha=(int)(255*(1-t*t));
            Vec3d origin=f.origin.subtract(ctx.camera().getPos()).add(0,.16*t,0);
            for(int i=0;i<f.vertices.size()/4*4;i++){
                var v=f.vertices.get(i);
                out.vertex((float)origin.x+v.x,(float)origin.y+v.y,(float)origin.z+v.z)
                        .color(255,255,255,alpha).texture(.5f,.5f).overlay(OverlayTexture.DEFAULT_UV)
                        .light(0xf000f0).normal(0,1,0);
            }
        }
        if(ctx.consumers() instanceof VertexConsumerProvider.Immediate buffers)buffers.draw(LAYER);
    }
}
