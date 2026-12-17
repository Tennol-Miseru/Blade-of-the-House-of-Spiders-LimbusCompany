package com.miseru.starblades.client;

import com.miseru.starblades.BladePackets;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Deterministic, client-rendered large-scale dimensional fracture. */
public final class DimensionalCutRenderer {
    private static final Identifier WHITE=Identifier.of("starblades","textures/misc/blade_trail_white.png");
    private static final int MAX_EFFECTS=4;
    private static final int FRACTURES=34, MAJOR_FRACTURES=4, PANELS=18;
    private static final List<Effect> EFFECTS=new ArrayList<>();
    private record Line(Vec3d from,Vec3d to,double delay,double width,int color){}
    private record Panel(Vec3d offset,Vec3d axisA,Vec3d axisB,double halfA,double halfB,double delay,double fall,double alpha){}
    private static final class Effect {
        final Vec3d center; final float radius; final long startNanos; final double duration;
        final List<Line> lines=new ArrayList<>(FRACTURES+MAJOR_FRACTURES); final List<Panel> panels=new ArrayList<>(PANELS);
        Effect(BladePackets.Rift packet){
            center=new Vec3d(packet.x(),packet.y(),packet.z());radius=packet.radius();startNanos=System.nanoTime();
            duration=Math.max(1,Math.min(200,packet.duration()))/20.0;
            Random random=new Random(packet.seed());
            for(int i=0;i<FRACTURES;i++){
                Vec3d direction=randomDirection(random);
                Vec3d offset=new Vec3d((random.nextDouble()*2-1)*radius*.72,(random.nextDouble()*2-1)*radius*.48,(random.nextDouble()*2-1)*radius*.72);
                double length=radius*(.45+random.nextDouble()*1.15);
                lines.add(new Line(center.add(offset).subtract(direction.multiply(length*.5)),center.add(offset).add(direction.multiply(length*.5)),random.nextDouble()*.055,.075+random.nextDouble()*.065,random.nextBoolean()?0xB9E8FF:0xA88CFF));
            }
            for(int i=0;i<MAJOR_FRACTURES;i++){
                boolean vertical=i%3==0;
                boolean alongX=random.nextBoolean();
                Vec3d direction=vertical?new Vec3d((random.nextDouble()-.5)*.08,1,(random.nextDouble()-.5)*.08).normalize():
                        (alongX?new Vec3d(1,(random.nextDouble()-.5)*.035,0):new Vec3d(0,(random.nextDouble()-.5)*.035,1)).normalize();
                Vec3d offset=new Vec3d((random.nextDouble()-.5)*radius*1.2,(random.nextDouble()-.5)*radius*.4,(random.nextDouble()-.5)*radius*1.2);
                double length=radius*(.8+random.nextDouble()*.9);
                lines.add(new Line(center.add(offset).subtract(direction.multiply(length*.5)),center.add(offset).add(direction.multiply(length*.5)),random.nextDouble()*.035,.125+random.nextDouble()*.085,0xFFFFFF));
            }
            for(int i=0;i<PANELS;i++){
                Vec3d offset=new Vec3d((random.nextDouble()*2-1)*radius*.9,3+random.nextDouble()*15,(random.nextDouble()*2-1)*radius*.9);
                Vec3d normal=randomDirection(random),reference=Math.abs(normal.y)<.86?new Vec3d(0,1,0):new Vec3d(1,0,0);
                Vec3d axisA=normal.crossProduct(reference).normalize(),axisB=normal.crossProduct(axisA).normalize();
                double spin=random.nextDouble()*Math.PI*2;
                Vec3d a=axisA.multiply(Math.cos(spin)).add(axisB.multiply(Math.sin(spin))).normalize(),b=normal.crossProduct(a).normalize();
                panels.add(new Panel(offset,a,b,1.4+random.nextDouble()*4.2,1.8+random.nextDouble()*5.2,.06+random.nextDouble()*.28,4+random.nextDouble()*8,.12+random.nextDouble()*.16));
            }
        }
    }
    private DimensionalCutRenderer(){}
    public static void init(){WorldRenderEvents.AFTER_ENTITIES.register(DimensionalCutRenderer::render);}
    public static void receive(BladePackets.Rift packet){
        if(!Double.isFinite(packet.x())||!Double.isFinite(packet.y())||!Double.isFinite(packet.z())||!Float.isFinite(packet.radius())||packet.radius()<1||packet.radius()>64||packet.duration()<1||packet.duration()>200)return;
        while(EFFECTS.size()>=MAX_EFFECTS)EFFECTS.remove(0);EFFECTS.add(new Effect(packet));
    }
    public static void clear(){EFFECTS.clear();}
    private static Vec3d randomDirection(Random random){Vec3d d=new Vec3d(random.nextDouble()*2-1,random.nextDouble()*2-1,random.nextDouble()*2-1);return d.lengthSquared()<1e-5?new Vec3d(1,0,0):d.normalize();}
    private static double clamp(double v){return Math.max(0,Math.min(1,v));}
    private static Vec3d unit(Vec3d v,Vec3d fallback){return v.lengthSquared()<1e-6?fallback:v.normalize();}
    private static int argb(int a,int r,int g,int b){return (Math.max(0,Math.min(255,a))<<24)|(r<<16)|(g<<8)|b;}
    private static void render(WorldRenderContext context){
        if(context.world()==null||context.consumers()==null||EFFECTS.isEmpty())return;
        long now=System.nanoTime();EFFECTS.removeIf(e->(now-e.startNanos)*1e-9>e.duration);
        if(EFFECTS.isEmpty())return;
        Vec3d camera=context.camera().getPos();
        RenderLayer layer=RenderLayer.getEntityTranslucentEmissive(WHITE,false);
        VertexConsumer consumer=context.consumers().getBuffer(layer);
        for(Effect effect:EFFECTS){
            double age=(now-effect.startNanos)*1e-9;if(effect.center.squaredDistanceTo(camera)>160*160)continue;
            double lineFade=age<2.5?1:clamp((effect.duration-age)/Math.max(.1,effect.duration-2.5));
            for(Line line:effect.lines){
                double local=clamp((age-line.delay)/.12);if(local<=0)continue;
                Vec3d from=line.from,to=line.from.lerp(line.to,local);
                double alpha=lineFade*(.56+.34*Math.sin(Math.PI*local));
                Vec3d axis=to.subtract(from).crossProduct(camera.subtract(from));
                if(axis.lengthSquared()<1e-5)axis=to.subtract(from).crossProduct(new Vec3d(0,1,0));
                BladeTrailRenderer.luminousScar(consumer,from.lerp(to,.5).subtract(camera),
                        to.subtract(from).multiply(.5),unit(axis,new Vec3d(0,0,1)),line.width*32,alpha);
            }
            for(Panel panel:effect.panels){
                double local=clamp((age-panel.delay)/3.25);if(local<=0)continue;
                double eased=local*local*(3-2*local);
                Vec3d center=effect.center.add(panel.offset).add(0,-panel.fall*eased,0).subtract(camera);
                double fadeIn=clamp((age-panel.delay)/.22),fadeOut=local>.78?clamp((1-local)/.22):1;
                double alpha=panel.alpha*fadeIn*fadeOut;
                Vec3d a=center.add(panel.axisA.multiply(-panel.halfA)).add(panel.axisB.multiply(-panel.halfB));
                Vec3d b=center.add(panel.axisA.multiply(panel.halfA)).add(panel.axisB.multiply(-panel.halfB));
                Vec3d c=center.add(panel.axisA.multiply(panel.halfA)).add(panel.axisB.multiply(panel.halfB));
                Vec3d d=center.add(panel.axisA.multiply(-panel.halfA)).add(panel.axisB.multiply(panel.halfB));
                int fill=argb((int)(alpha*112),145,205,255);quad(consumer,a,b,c,d,fill,fill,fill,fill);quad(consumer,d,c,b,a,fill,fill,fill,fill);
                double width=.095+panel.alpha*.12;
                ribbon(consumer,a,b,panel.axisB,width,alpha*.9,0xEAF8FF);ribbon(consumer,b,c,panel.axisA,width,alpha*.9,0x9BD8FF);
                ribbon(consumer,c,d,panel.axisB,width,alpha*.9,0xEAF8FF);ribbon(consumer,d,a,panel.axisA,width,alpha*.9,0x9BD8FF);
                ribbon(consumer,a.lerp(c,.18),a.lerp(c,.82),panel.axisB,width*.45,alpha*.48,0xFFFFFF);
            }
        }
        if(context.consumers() instanceof VertexConsumerProvider.Immediate immediate)immediate.draw(layer);
    }
    /** Three-layer emissive ribbon: wide glow, saturated body and a sharp core. */
    private static void ribbon(VertexConsumer consumer,Vec3d from,Vec3d to,Vec3d axis,double width,double alpha,int rgb){
        int r=(rgb>>16)&255,g=(rgb>>8)&255,b=rgb&255;
        ribbonLayer(consumer,from,to,axis,width*2.65,alpha*.14,r,g,b,18);
        ribbonLayer(consumer,from,to,axis,width*1.55,alpha*.34,r,g,b,62);
        ribbonLayer(consumer,from,to,axis,width,alpha*.92,r,g,b,150);
        ribbonLayer(consumer,from,to,axis,width*.30,alpha*.88,Math.min(255,r+45),Math.min(255,g+45),Math.min(255,b+45),220);
    }

    private static void ribbonLayer(VertexConsumer consumer,Vec3d from,Vec3d to,Vec3d axis,double width,
                                    double alpha,int r,int g,int b,int edgeAlpha){
        Vec3d side=unit(axis,new Vec3d(0,1,0)).multiply(width);
        int bright=argb((int)(alpha*235),r,g,b),soft=argb((int)(alpha*edgeAlpha),r,g,b);
        quad(consumer,from.subtract(side),to.subtract(side),to.add(side),from.add(side),soft,bright,bright,soft);
    }
    private static void quad(VertexConsumer consumer,Vec3d a,Vec3d b,Vec3d c,Vec3d d,int ca,int cb,int cc,int cd){
        Vec3d normal=unit(b.subtract(a).crossProduct(d.subtract(a)),new Vec3d(0,1,0));
        vertex(consumer,a,normal,ca);vertex(consumer,b,normal,cb);vertex(consumer,c,normal,cc);vertex(consumer,d,normal,cd);
    }
    private static void vertex(VertexConsumer consumer,Vec3d pos,Vec3d normal,int color){
        consumer.vertex((float)pos.x,(float)pos.y,(float)pos.z).color((color>>16)&255,(color>>8)&255,color&255,(color>>>24)&255)
                .texture(0,0).overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal((float)normal.x,(float)normal.y,(float)normal.z);
    }
}
