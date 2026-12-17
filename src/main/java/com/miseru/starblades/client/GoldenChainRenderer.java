package com.miseru.starblades.client;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import com.miseru.starblades.item.ModItems;

import java.util.ArrayList;
import java.util.List;

/** Interlocked oval gold links. The core and thin amber aura share one centerline. */
public final class GoldenChainRenderer {
    private static final Identifier WHITE = Identifier.of("starblades","textures/misc/blade_trail_white.png");
    private record Point(float x,float y,float z,int color) {}
    private static final List<Point> METAL = mesh(false);
    private static final List<Point> AURA = mesh(true);

    public static void register() {
        BuiltinItemRendererRegistry.INSTANCE.register(ModItems.GOLDEN_CHAIN,(stack,mode,matrices,buffers,light,overlay)->{
            var layer = RenderLayer.getEntityTranslucentEmissive(WHITE,false);
            var vertices = buffers.getBuffer(layer);
            draw(METAL,matrices.peek(),vertices,overlay);
            draw(AURA,matrices.peek(),vertices,overlay);
        });
    }

    private static void draw(List<Point> mesh, MatrixStack.Entry transform, VertexConsumer vertices,int overlay) {
        for(Point p : mesh)
            vertices.vertex(transform.getPositionMatrix(),p.x,p.y,p.z).color(p.color).texture(.5f,.5f)
                    .overlay(overlay).light(0xf000f0).normal(transform,0,1,0);
    }

    private static List<Point> mesh(boolean aura) {
        var points = new ArrayList<Point>();
        for(int link=0;link<6;link++){
            double t=(link-2.5)*.155;
            double slope=.43+1.1*t;
            double tilt=Math.atan(slope);
            double twist=Math.toRadians(link%2==0?32:-58);
            Point[][] ring=new Point[32][8];
            for(int i=0;i<32;i++){
                double a=i*Math.PI/16, ca=Math.cos(a), sa=Math.sin(a);
                double norm=Math.hypot(ca/.076,sa/.114);
                double nx=ca/.076/norm,ny=sa/.114/norm;
                for(int j=0;j<8;j++){
                    double b=j*Math.PI/4, cb=Math.cos(b),sb=Math.sin(b);
                    double r=aura?.025:.017;
                    double u=.076*ca+r*cb*nx, v=.114*sa+r*cb*ny;
                    double side=u*Math.cos(twist)-r*sb*Math.sin(twist);
                    double depth=u*Math.sin(twist)+r*sb*Math.cos(twist);
                    double x=.48+.43*t+.55*t*t+side*Math.cos(tilt)+v*Math.sin(tilt);
                    double y=.5+t-side*Math.sin(tilt)+v*Math.cos(tilt);
                    double lit=Math.max(0, .44*ny*cb-.53*nx*cb+.70*(nx*cb*Math.sin(twist)+sb*Math.cos(twist)));
                    int color=aura?0x20ffb624:gold(lit);
                    ring[i][j]=new Point((float)x,(float)y,(float)(.5+depth),color);
                }
            }
            for(int i=0;i<32;i++)for(int j=0;j<8;j++){
                int k=(i+1)%32,l=(j+1)%8;
                points.add(ring[i][j]);points.add(ring[k][j]);points.add(ring[k][l]);points.add(ring[i][l]);
            }
        }
        return List.copyOf(points);
    }

    private static int gold(double light) {
        double hot=Math.min(1,light*1.4);
        int r=(int)(191+64*hot),g=(int)(98+148*hot),b=(int)(12+186*hot*hot*hot);
        return 0xff000000 | r<<16 | g<<8 | b;
    }
}
