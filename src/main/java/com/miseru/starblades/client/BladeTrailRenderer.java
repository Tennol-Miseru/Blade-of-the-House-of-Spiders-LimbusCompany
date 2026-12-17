package com.miseru.starblades.client;

import com.miseru.starblades.BladePackets;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * Independent implementation of the Palermo sweep principle: sample a blade chain,
 * join consecutive chains with quads, then decay their alpha. Held-sword sweeps
 * use the live GeoBone matrices; separate target-space effects retain authored geometry.
 */
public final class BladeTrailRenderer {
    private static final Identifier WHITE=Identifier.of("starblades","textures/misc/blade_trail_white.png");
    private static final int CHAIN=8, SAMPLES=30, MAX=256, MAX_SWEEPS=384, MAX_SCARS=192;
    private static final double FADE=.24, DIHUI_FADE=.09;
    private static double sweepFade(boolean white){return white?FADE:DIHUI_FADE;}
    private static final Deque<Effect> effects=new ArrayDeque<>();
    private static final Deque<Effect> scars=new ArrayDeque<>();
    private static final Deque<Effect> temporalScars=new ArrayDeque<>();
    private static Object world;
    private record BoneFrame(List<Vec3d> points,long time,boolean active,boolean whiteScar,long sequence,int stage){}
    private record BoneSweep(List<Vec3d> a,List<Vec3d> b,long time,boolean whiteBlade,long sequence){}
    private static final Map<Long,BoneFrame> frames=new HashMap<>();
    private static final Map<UUID,TargetScarEffect> targetScars=new LinkedHashMap<>();
    private static final long TARGET_DEATH_FADE=1_250_000_000L;
    private static final class TargetScarEffect{
        final int entityId;final UUID uuid;int count,seed;Vec3d lastCenter;float lastYaw;long fadeStart=-1;
        TargetScarEffect(BladePackets.TargetScar p){entityId=p.targetId();uuid=p.targetUuid();count=p.count();seed=p.seed();lastCenter=new Vec3d(p.x(),p.y(),p.z());lastYaw=p.yaw();}
    }
    private static final Deque<BoneSweep> sweeps=new ArrayDeque<>();
    public static void submitBoneChain(long key,long sequence,List<Vec3d> points,boolean active,boolean whiteScar){
        submitBoneChain(key,sequence,0,points,active,whiteScar);
    }
    public static void submitBoneChain(long key,long sequence,int stage,List<Vec3d> points,boolean active,boolean whiteScar){
        if(points.size()!=9||shadowPass())return;
        var c=MinecraftClient.getInstance();if(c.world==null)return;tick(c);
        for(var point:points)if(!Double.isFinite(point.x)||!Double.isFinite(point.y)||!Double.isFinite(point.z))return;
        long now=System.nanoTime();var current=List.copyOf(points);var previous=frames.put(key,new BoneFrame(current,now,active,whiteScar,sequence,stage));
        if(previous==null||!active||!previous.active||previous.sequence!=sequence||previous.stage!=stage||previous.whiteScar!=whiteScar||now-previous.time>120_000_000L)return;
        double move=Math.max(previous.points.getFirst().distanceTo(current.getFirst()),previous.points.getLast().distanceTo(current.getLast()));
        if(move<.005||move>3.0)return; // suppress duplicate samples and teleport streaks
        int n=Math.min(8,Math.max(1,(int)Math.ceil(move/.15)));var a=previous.points;
        for(int i=1;i<=n;i++){
            java.util.ArrayList<Vec3d> b=new java.util.ArrayList<>(9);
            for(int j=0;j<9;j++)b.add(previous.points.get(j).lerp(current.get(j),(double)i/n));
            var frameA=List.copyOf(a);var frameB=List.copyOf(b);
            while(sweeps.size()>=MAX_SWEEPS)sweeps.removeFirst();
            sweeps.addLast(new BoneSweep(frameA,frameB,now,whiteScar&&previous.whiteScar,sequence));
            a=b;
        }
    }
    // Iris is optional. Avoid drawing the luminous overlay into its shadow pass.
    private static boolean irisResolved;
    private static Object iris;
    private static java.lang.reflect.Method irisShadow;
    static boolean shadowPass(){
        if(!irisResolved){irisResolved=true;try{
            Class<?> api=Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            iris=api.getMethod("getInstance").invoke(null);irisShadow=api.getMethod("isRenderingShadowPass");
        }catch(ReflectiveOperationException|LinkageError ignored){irisShadow=null;}}
        if(irisShadow==null)return false;
        try{return Boolean.TRUE.equals(irisShadow.invoke(iris));}catch(ReflectiveOperationException|RuntimeException ignored){irisShadow=null;return false;}
    }
    private record Effect(BladePackets.Trail data,long start){}
    public static void init(){WorldRenderEvents.AFTER_ENTITIES.register(BladeTrailRenderer::render);WorldRenderEvents.AFTER_ENTITIES.register(WhiteErase::render);}
    public static void clear(){WhiteErase.clear();effects.clear();frames.clear();sweeps.clear();scars.clear();temporalScars.clear();targetScars.clear();world=null;}
    public static void tick(MinecraftClient c){if(world!=c.world){clear();world=c.world;}}
    public static void receive(BladePackets.Trail t){
        var c=MinecraftClient.getInstance();if(c.world==null)return;
        tick(c);
        if(t.kind()<0||t.kind()>13||!Float.isFinite(t.radius())||t.radius()<=0||t.radius()>8||!Float.isFinite(t.tilt()))return;
        if(!Double.isFinite(t.x())||!Double.isFinite(t.y())||!Double.isFinite(t.z())||!Double.isFinite(t.dx())||!Double.isFinite(t.dy())||!Double.isFinite(t.dz()))return;
        if(t.kind()==11){WhiteErase.capture(c,t.phase());return;}
        // Persistent effects have their own budget; fast blue echoes cannot evict white scars.
        var queue=t.kind()==9?temporalScars:(t.kind()==4||t.kind()==8)?scars:effects;
        int limit=queue==scars?MAX_SCARS:queue==temporalScars?96:MAX;
        while(queue.size()>=limit)queue.removeFirst();queue.addLast(new Effect(t,System.nanoTime()));
    }
    public static void receiveTargetScar(BladePackets.TargetScar packet){
        var c=MinecraftClient.getInstance();if(c.world==null)return;tick(c);
        if(packet.targetId()<0||packet.targetUuid()==null||!Double.isFinite(packet.x())||!Double.isFinite(packet.y())
                ||!Double.isFinite(packet.z())||!Float.isFinite(packet.yaw()))return;
        TargetScarEffect effect=targetScars.get(packet.targetUuid());
        if(packet.clear()){
            if(effect!=null){
                effect.lastCenter=new Vec3d(packet.x(),packet.y(),packet.z());effect.lastYaw=packet.yaw();
                if(effect.fadeStart<0)effect.fadeStart=System.nanoTime();
            }
            return;
        }
        if(effect==null){
            while(targetScars.size()>=128){var it=targetScars.values().iterator();if(it.hasNext()){it.next();it.remove();}else break;}
            effect=new TargetScarEffect(packet);targetScars.put(packet.targetUuid(),effect);
        }else{
            effect.count=Math.max(0,packet.count());
            effect.seed=packet.seed();effect.lastCenter=new Vec3d(packet.x(),packet.y(),packet.z());effect.lastYaw=packet.yaw();
            effect.fadeStart=-1;
        }
    }
    private static double lifetime(int kind){return switch(kind){case 13->.46;case 0->.42;case 5->.20;case 12->.32;case 1->1.0;case 2,6->.24;case 7->.48;case 3->.55;case 4,8->ScarStyle.LIFETIME;case 9->3.2;case 10->.69;default->.48;};}
    private static Vec3d unit(Vec3d v,Vec3d fallback){return v.lengthSquared()<1e-6?fallback:v.normalize();}
    private static double clamp(double n){return Math.max(0,Math.min(1,n));}
    private static void render(WorldRenderContext ctx){
        if(ctx.world()==null||ctx.consumers()==null||shadowPass())return;
        if(world!=ctx.world()){clear();world=ctx.world();return;}
        long now=System.nanoTime();effects.removeIf(e->(now-e.start)*1e-9>lifetime(e.data.kind()));frames.values().removeIf(f->now-f.time>500_000_000L);sweeps.removeIf(f->(now-f.time)*1e-9>sweepFade(f.whiteBlade));scars.removeIf(f->(now-f.start)*1e-9>=ScarStyle.LIFETIME);temporalScars.removeIf(f->(now-f.start)*1e-9>=lifetime(9));if(effects.isEmpty()&&sweeps.isEmpty()&&scars.isEmpty()&&temporalScars.isEmpty()&&targetScars.isEmpty())return;
        var camera=ctx.camera().getPos();
        // Same translucent entity vertex format as the original Palermo renderer.
        var layer=RenderLayer.getEntityTranslucentEmissive(WHITE,false);
        var consumer=ctx.consumers().getBuffer(layer);
        for(var sweep:sweeps){
            if(sweep.b.getLast().squaredDistanceTo(camera)>96*96)continue;
            double alpha=Math.pow(clamp(1-(now-sweep.time)*1e-9/sweepFade(sweep.whiteBlade)),1.35);
            for(int j=0;j<8;j++){
                double ka=j/8.0,kb=(j+1)/8.0;
                int ca=sweep.whiteBlade?whiteArcColor(ka,alpha):arcColor(ka,alpha);
                int cb=sweep.whiteBlade?whiteArcColor(kb,alpha):arcColor(kb,alpha);
                Vec3d a=sweep.a.get(j).subtract(camera);
                Vec3d b=sweep.b.get(j).subtract(camera);
                Vec3d c=sweep.b.get(j+1).subtract(camera);
                Vec3d d=sweep.a.get(j+1).subtract(camera);
                drawLuminousSweep(consumer,a,b,c,d,ca,ca,cb,cb,alpha,sweep.whiteBlade);
            }
        }
        for(Effect e:scars){
            var t=e.data;Vec3d center=new Vec3d(t.x(),t.y(),t.z());
            if(center.squaredDistanceTo(camera)>96*96)continue;
            Vec3d c=center.subtract(camera), d=new Vec3d(t.dx(),t.dy(),t.dz());
            double age=(now-e.start)*1e-9;
            if(t.kind()==4)whiteScar(consumer,c,d,t.radius(),t.tilt(),age);
            else if(t.kind()==8&&d.lengthSquared()>.00001&&d.lengthSquared()<64)
                scarSegment(consumer,c,c.add(d),t.radius(),ScarStyle.alpha(age));
            else if(t.kind()==9&&d.lengthSquared()>.00001&&d.lengthSquared()<9)
                dihuiScarSegment(consumer,c,c.add(d),t.radius(),dihuiScarAlpha(age));
        }
        for(Effect e:temporalScars){
            var t=e.data;Vec3d center=new Vec3d(t.x(),t.y(),t.z());
            if(center.squaredDistanceTo(camera)>96*96)continue;
            Vec3d c=center.subtract(camera),d=new Vec3d(t.dx(),t.dy(),t.dz());
            if(d.lengthSquared()>.00001&&d.lengthSquared()<9)dihuiScarSegment(consumer,c,c.add(d),t.radius(),dihuiScarAlpha((now-e.start)*1e-9));
        }
        for(Effect e:effects){
            var t=e.data;Vec3d center=new Vec3d(t.x(),t.y(),t.z());if(center.squaredDistanceTo(camera)>96*96)continue;
            Vec3d c=center.subtract(camera);Vec3d d=new Vec3d(t.dx(),t.dy(),t.dz());double age=(now-e.start)*1e-9;
            switch(t.kind()){
                case 13->eraseBlock(consumer,ctx.world(),center,c,t.phase(),age);
                case 12->seatedSphere(consumer,c,t.radius(),t.phase(),age);
                case 10->{
                    Entity target=ctx.world().getEntityById(t.phase());
                    Vec3d origin=target==null?c:target.getBoundingBox().getCenter().subtract(camera);
                    if(t.tilt()>0)eraseSlashes(consumer,origin,t.radius(),age,t.phase());
                    else cocoon(consumer,origin,t.radius(),t.dy(),age,t.phase());
                }
                case 0->arc(consumer,c,d,t.radius(),t.tilt(),age,true);
                case 5->arc(consumer,c,d,t.radius(),t.tilt(),age,false);
                case 1->crack(consumer,c,d,t.radius(),t.tilt(),t.phase(),age);
                case 2->wave(consumer,c,d,t.radius(),t.tilt(),age,true);
                case 6->wave(consumer,c,d,t.radius(),t.tilt(),age,false);
                case 7->dashWake(consumer,c,d,t.radius(),age);
                case 3->collapse(consumer,c,t.radius(),age);
            }
        }
        renderTargetScars(ctx,consumer,camera,now);
        if(ctx.consumers() instanceof VertexConsumerProvider.Immediate immediate)immediate.draw(layer);
    }
    private static void eraseBlock(VertexConsumer v,net.minecraft.client.world.ClientWorld world,
                                   Vec3d center,Vec3d relative,int rawId,double age){
        var state=net.minecraft.block.Block.getStateFromRawId(rawId);
        var pos=net.minecraft.util.math.BlockPos.ofFloored(center);
        var shape=state.getOutlineShape(world,pos);
        double t=clamp((age-.065)/.395);
        double fade=1-t*t*(3-2*t);
        int color=((int)(255*fade)<<24)|0xffffff;
        var base=relative.add(-.5,-.5,-.5);
        shape.forEachBox((x,y,z,X,Y,Z)->{
            var a=base.add(x,y,z);var b=base.add(X,y,z);var c=base.add(X,y,Z);var d=base.add(x,y,Z);
            var e=base.add(x,Y,z);var f=base.add(X,Y,z);var g=base.add(X,Y,Z);var h=base.add(x,Y,Z);
            quad(v,a,b,c,d,color,color,color,color);
            quad(v,e,h,g,f,color,color,color,color);
            quad(v,a,e,f,b,color,color,color,color);
            quad(v,d,c,g,h,color,color,color,color);
            quad(v,a,d,h,e,color,color,color,color);
            quad(v,b,f,g,c,color,color,color,color);
        });
    }
    private static void renderTargetScars(WorldRenderContext ctx,VertexConsumer consumer,Vec3d camera,long now){
        for(Iterator<Map.Entry<UUID,TargetScarEffect>> it=targetScars.entrySet().iterator();it.hasNext();){
            TargetScarEffect effect=it.next().getValue();
            Entity raw=ctx.world().getEntityById(effect.entityId);
            LivingEntity target=raw instanceof LivingEntity living&&living.getUuid().equals(effect.uuid)?living:null;
            if(target!=null){
                effect.lastCenter=target.getBoundingBox().getCenter();effect.lastYaw=target.getYaw();
                if(!target.isAlive()||target.isRemoved())if(effect.fadeStart<0)effect.fadeStart=now;
            }
            double alpha=1.0;
            if(effect.fadeStart>=0){
                alpha=clamp(1.0-(now-effect.fadeStart)/(double)TARGET_DEATH_FADE);
                if(alpha<=.001){it.remove();continue;}
            }
            if(target==null&&effect.fadeStart<0)continue;
            Vec3d center=effect.lastCenter;
            if(center.squaredDistanceTo(camera)>96*96)continue;
            drawPersistentTargetScars(consumer,center.subtract(camera),effect.lastYaw,effect.seed,effect.count,alpha,target);
        }
    }

    private static void drawPersistentTargetScars(VertexConsumer consumer,Vec3d center,float yaw,int seed,int count,double alpha,LivingEntity target){
        int visible=Math.max(0,Math.min(5,count));
        if(visible==0)return;
        double span = target == null ? .65 : Math.clamp(target.getWidth() * .98, .42, 1.4);
        double height=target==null?1.8:target.getHeight();
        // The latest five hit indices reconstruct the same marks for every observer.
        for (int i=0;i<visible;i++) {
            long hit=(long)count-visible+i;
            var random=new java.util.SplittableRandom(((long)seed<<32) ^ (hit*0x9e3779b97f4a7c15L));
            double bearing=random.nextDouble(Math.PI*2)-Math.toRadians(yaw);
            double angle=random.nextDouble(Math.PI);
            Vec3d outward=new Vec3d(Math.cos(bearing),0,Math.sin(bearing));
            Vec3d tangent=new Vec3d(-outward.z,0,outward.x);
            Vec3d mid=center.add(outward.multiply(span*.52)).add(0,height*random.nextDouble(-.28,.28),0);
            Vec3d tip=tangent.multiply(Math.cos(angle)).add(0,Math.sin(angle),0)
                    .multiply(span*random.nextDouble(.75,1.12));
            Vec3d normal=outward.crossProduct(tip).normalize();
            luminousScar(consumer,mid,tip,normal,span,alpha);
        }
    }

    static void luminousScar(VertexConsumer consumer,Vec3d mid,Vec3d tip,Vec3d normal,double span,double alpha){
        for (int layer=0; layer<3; layer++) {
            double thickness = layer==0 ? .072 : layer==1 ? .031 : .009;
            int rgb = layer==0 ? 0x102EBE : layer==1 ? 0x1256F5 : 0x82BEFF;
            int color = ((int)(255 * alpha * (layer==0 ? .32 : .97)) << 24) | rgb;
            Vec3d edge = normal.multiply(span * thickness);
            quad(consumer,mid.subtract(tip),mid.subtract(edge),mid.add(tip),mid.add(edge),color,color,color,color);
        }
    }

    /**
     * Draws a blade sweep as a layered emissive surface: broad low-alpha halo,
     * saturated body, and a narrow hot core. The outer layers deliberately exceed
     * the sampled blade envelope so the trail reads as light rather than a thin line.
     */
    private static void drawLuminousSweep(VertexConsumer v,Vec3d a,Vec3d b,Vec3d c,Vec3d d,
                                          int ca,int cb,int cc,int cd,double alpha,boolean white){
        Vec3d[] halo=expandQuad(a,b,c,d,2.05);
        Vec3d[] body=expandQuad(a,b,c,d,1.38);
        Vec3d[] core=expandQuad(a,b,c,d,.70);
        quad(v,halo[0],halo[1],halo[2],halo[3],scaleAlpha(ca,.26),scaleAlpha(cb,.26),scaleAlpha(cc,.26),scaleAlpha(cd,.26));
        quad(v,body[0],body[1],body[2],body[3],scaleAlpha(ca,.53),scaleAlpha(cb,.53),scaleAlpha(cc,.53),scaleAlpha(cd,.53));
        quad(v,a,b,c,d,ca,cb,cc,cd);
        int coreColor=argb((int)(255*clamp(alpha)),white?255:216,white?255:223,255);
        quad(v,core[0],core[1],core[2],core[3],coreColor,coreColor,coreColor,coreColor);
    }

    private static Vec3d[] expandQuad(Vec3d a,Vec3d b,Vec3d c,Vec3d d,double factor){
        Vec3d center=a.add(b).add(c).add(d).multiply(.25);
        return new Vec3d[]{center.add(a.subtract(center).multiply(factor)),
                center.add(b.subtract(center).multiply(factor)),
                center.add(c.subtract(center).multiply(factor)),
                center.add(d.subtract(center).multiply(factor))};
    }

    private static int scaleAlpha(int color,double factor){
        int alpha=(int)(((color>>>24)&255)*factor);
        return (color&0x00FFFFFF)|(Math.max(0,Math.min(255,alpha))<<24);
    }

    /** Fixed white spatial cut. It stays crisp for twelve seconds and fades during the final three. */
    private static void whiteScar(VertexConsumer v,Vec3d c,Vec3d dir,double radius,double tilt,double age){
        double alpha=ScarStyle.alpha(age);
        if(alpha<=.001)return;
        Vec3d forward=unit(dir,new Vec3d(0,0,1));
        Vec3d side=com.miseru.starblades.TianshaSweep.side(forward,tilt);
        Vec3d previous=c.add(forward.multiply(Math.cos(-1.52)*radius)).add(side.multiply(Math.sin(-1.52)*radius));
        for(int i=1;i<=28;i++){
            double t=i/28.0,angle=-1.52+3.04*t;
            Vec3d next=c.add(forward.multiply(Math.cos(angle)*radius)).add(side.multiply(Math.sin(angle)*radius));
            double thickness=Math.clamp(radius*.084,.115,.36);
            Vec3d a=previous.subtract(c).normalize().multiply(thickness*edgeProfile((i-1)/28.));
            Vec3d b=next.subtract(c).normalize().multiply(thickness*edgeProfile(t));
            crescent(v,previous,next,a,b,alpha);
            Vec3d normal=forward.crossProduct(side).multiply(thickness*.28);
            crescent(v,previous,next,normal.multiply(edgeProfile((i-1)/28.)),normal.multiply(edgeProfile(t)),alpha*.65);
            previous=next;
        }
    }

    /** World-fixed path segment, visible from either side; no shader-pack dependency. */
    private static double edgeProfile(double u){
        return u<=0||u>=1?0:Math.pow(Math.sin(Math.PI*u),.80);
    }
    private static void crescent(VertexConsumer v,Vec3d p,Vec3d q,Vec3d a,Vec3d b,double alpha){
        int rim=argb((int)(alpha*245),255,255,255);
        int mid=argb((int)(alpha*157),202,228,255);
        int clear=argb(0,148,185,255);
        Vec3d l=p.subtract(a.multiply(.31)),r=q.subtract(b.multiply(.31));
        quad(v,p,q,r,l,rim,rim,mid,mid);
        quad(v,l,r,q.subtract(b),p.subtract(a),mid,mid,clear,clear);
        quad(v,p.add(a.multiply(.25)),q.add(b.multiply(.25)),q,p,clear,clear,rim,rim);
    }
    private static void scarSegment(VertexConsumer v,Vec3d p,Vec3d q,double width,double alpha){
        Vec3d axis=unit(q.subtract(p),new Vec3d(0,0,1));
        Vec3d side=unit(axis.crossProduct(new Vec3d(0,1,0)),new Vec3d(1,0,0));
        Vec3d up=unit(axis.crossProduct(side),new Vec3d(0,1,0));
        scarRibbon(v,p,q,side,width,alpha);scarRibbon(v,p,q,up,width,alpha);
    }
    private static double dihuiScarAlpha(double age){
        if(age<2.35)return 1.0;
        return clamp(1.0-(age-2.35)/.85);
    }
    /** Short-lived Di Hui scar: violet halo, saturated blue-violet body, white-hot core. */
    private static void dihuiScarSegment(VertexConsumer v,Vec3d p,Vec3d q,double width,double alpha){
        Vec3d axis=unit(q.subtract(p),new Vec3d(0,0,1));
        Vec3d side=unit(axis.crossProduct(new Vec3d(0,1,0)),new Vec3d(1,0,0));
        Vec3d up=unit(axis.crossProduct(side),new Vec3d(0,1,0));
        ribbon(v,p,q,side,width*4.2,alpha*.20,0x5742D8);
        ribbon(v,p,q,up,width*3.0,alpha*.28,0x765BFF);
        ribbon(v,p,q,side,width*1.9,alpha*.72,0x9D86FF);
        ribbon(v,p,q,up,width*1.25,alpha*.86,0xD5CBFF);
        Vec3d core=side.multiply(width*.38);
        int color=argb((int)Math.round(255*alpha),255,250,255);
        quad(v,p.subtract(core),q.subtract(core),q.add(core),p.add(core),color,color,color,color);
    }

    private static void cocoon(VertexConsumer v,Vec3d origin,double radius,double height,double age,int seed){
        int count=23;
        for(int i=0;i<count;i++){
            double time=age-(i%4)*.025;
            if(time<=0)continue;
            double alpha=clamp((.53-time)/.27);
            double sweep=Math.min(1,time/(.11+.025*(i%4)));
            double az=i*2.39996+seed*.31, tilt=.3+1.12*((i*7)%13)/12.;
            double shell=radius*(.86+.34*((i*11)%19)/18.);
            Vec3d across=new Vec3d(Math.cos(az),0,Math.sin(az)).multiply(shell);
            Vec3d rise=new Vec3d(-Math.sin(az)*Math.cos(tilt)*shell,Math.sin(tilt)*Math.max(shell,height*.80),Math.cos(az)*Math.cos(tilt)*shell);
            Vec3d previous=null;
            for(int j=0;j<=18;j++){
                double t=j/18.,a=i*1.33+t*sweep*(3.35+.42*(i%4))+.28*time;
                Vec3d pt=origin.add(0,.24*shell*Math.sin(i*1.73),0).add(across.multiply(Math.cos(a))).add(rise.multiply(Math.sin(a)));
                if(previous!=null && (i%4!=0 || j!=11))scarSegment(v,previous,pt,shell*.031*edgeProfile((j-.5)/18),alpha*(.74+.08*(i%4)));
                previous=pt;
            }
        }
    }

    /** Long, open crescent strokes in three staggered volleys across the target area. */
    private static void eraseSlashes(VertexConsumer v,Vec3d center,double radius,double age,int seed){
        for(int i=0;i<21;i++){
            double time=age-(i%3)*.105-(i%7)*.009;
            if(time<=0 || time>=.40)continue;
            double az=seed*.31+i*2.39996;
            Vec3d horizontal=new Vec3d(Math.cos(az),0,Math.sin(az));
            Vec3d lateral=new Vec3d(-horizontal.z,0,horizontal.x);
            double tilt=.95*Math.sin(i*1.84);
            Vec3d axis=horizontal.multiply(Math.cos(tilt)).add(0,Math.sin(tilt),0);
            Vec3d bow=horizontal.multiply(-Math.sin(tilt)).add(0,Math.cos(tilt),0);
            Vec3d mid=center.add(lateral.multiply(radius*.53*Math.sin(i*2.1))).add(0,radius*.27*Math.cos(i),0);
            double alpha=clamp((.40-time)/.22),growth=clamp(time/.11);
            Vec3d prev=null,prevEdge=null;
            int color=whiteArcColor(.85,alpha);
            for(int j=0;j<=16;j++){
                double u=growth*j/16, bend=Math.sin(Math.PI*u);
                Vec3d pt=mid.add(axis.multiply(radius*(2*u-1))).add(bow.multiply(radius*.27*bend));
                Vec3d edge=pt.add(bow.multiply(radius*.067*bend*bend+.001));
                if(prev!=null)drawLuminousSweep(v,prev,pt,edge,prevEdge,color,color,color,color,alpha,true);
                prev=pt;prevEdge=edge;
            }
        }
    }

    private static void scarRibbon(VertexConsumer v,Vec3d p,Vec3d q,Vec3d axis,double width,double alpha){
        if(alpha<=0)return;
        ribbon(v,p,q,axis,width*3.2,alpha*.22,0xB9DFFF);
        ribbon(v,p,q,axis,width*1.8,alpha*.58,0xE7F5FF);
        Vec3d s=axis.multiply(width*.58);
        int color=argb((int)Math.round(255*alpha),255,255,255);
        quad(v,p.subtract(s),q.subtract(s),q.add(s),p.add(s),color,color,color,color);
    }

    private static void seatedSphere(VertexConsumer v,Vec3d center,double radius,int beat,double age){
        // Three staggered great-circle arcs per beat, each with a different orbital plane.
        for(int i=0;i<3;i++){
            double time=age-i*.028;
            if(time<0 || time>.25)continue;
            int index=beat*3+i;
            double bearing=index*2.399963;
            double tilt=(index%11-5)*Math.PI/10;
            Vec3d forward=new Vec3d(Math.sin(bearing),0,Math.cos(bearing));
            Vec3d side=new Vec3d(forward.z*Math.cos(tilt),Math.sin(tilt),-forward.x*Math.cos(tilt));
            double r=radius*(.90+.09*Math.sin(index*1.7));
            for(int j=0;j<32;j++){
                double u=j/32.0;
                double fade=time-u*.11;
                if(fade<0 || fade>.14)continue;
                double angle=(u-.5)*4.2;
                Vec3d a=forward.multiply(Math.cos(angle)).add(side.multiply(Math.sin(angle)));
                Vec3d b=forward.multiply(Math.cos(angle+4.2/32)).add(side.multiply(Math.sin(angle+4.2/32)));
                double width=.042*Math.sin(Math.PI*(u+.015));
                double alpha=Math.pow(1-fade/.14,1.4);
                drawLuminousSweep(v,center.add(a.multiply(r*(1-width))),center.add(b.multiply(r*(1-width))),
                        center.add(b.multiply(r)),center.add(a.multiply(r)),arcColor(.25,alpha),arcColor(.25,alpha),
                        arcColor(1,alpha),arcColor(1,alpha),alpha,false);
            }
        }
    }

    private static void arc(VertexConsumer v,Vec3d c,Vec3d dir,double radius,double tilt,double age,boolean white){
        Vec3d forward=unit(white?dir:dir.multiply(1,0,1),new Vec3d(0,0,1));
        Vec3d side=com.miseru.starblades.TianshaSweep.side(forward,tilt);
        double grow=white?.175:.10, fade=sweepFade(white);
        double progress=clamp(age/grow);
        for(int i=0;i<SAMPLES;i++){
            double u=(double)i/SAMPLES,w=(double)(i+1)/SAMPLES;
            if(w>progress+1.0/SAMPLES)break;
            double segmentAge=age-w*grow;if(segmentAge>fade)continue;
            double alpha=Math.pow(clamp(1-Math.max(0,segmentAge)/fade),1.35);
            Vec3d[] a=chain(c,forward,side,radius,u),b=chain(c,forward,side,radius,w);
            if(white){
                double front=Math.max(progress,w);
                crescent(v,a[CHAIN-1],b[CHAIN-1],a[CHAIN-1].subtract(c).multiply(.21*edgeProfile(u/front)),
                    b[CHAIN-1].subtract(c).multiply(.21*edgeProfile(w/front)),alpha);
                continue;
            }
            for(int j=0;j<CHAIN-1;j++){
                double k=(double)j/(CHAIN-1),l=(double)(j+1)/(CHAIN-1);
                int ca=white?whiteArcColor(k,alpha):arcColor(k,alpha),cb=white?whiteArcColor(l,alpha):arcColor(l,alpha);
                drawLuminousSweep(v,a[j],b[j],b[j+1],a[j+1],ca,ca,cb,cb,alpha,white);
            }
        }
    }
    private static Vec3d[] chain(Vec3d c,Vec3d f,Vec3d s,double r,double u){
        double angle=-1.52+3.04*u,taper=Math.pow(Math.sin(Math.PI*u),.7);
        Vec3d ray=f.multiply(Math.cos(angle)).add(s.multiply(Math.sin(angle)));
        Vec3d[] a=new Vec3d[CHAIN];
        for(int i=0;i<CHAIN;i++){double k=(double)i/(CHAIN-1);a[i]=c.add(ray.multiply(r*(1-.16*taper*(1-k))));}
        return a;
    }
    private static int arcColor(double k,double alpha){
        double edge=Math.pow(k,2);int r=(int)(28+55*edge),g=(int)(66+58*edge),b=255;
        return argb((int)(alpha*255*Math.pow(k,.45)),r,g,b);
    }
    private static int whiteArcColor(double k,double alpha){
        double edge=Math.pow(k,3);return argb((int)(alpha*255*Math.pow(k,.45)),255,(int)(244+11*edge),255);
    }
    private static void crack(VertexConsumer v,Vec3d c,Vec3d dir,double r,double tilt,int phase,double age){
        Vec3d axis=unit(dir,new Vec3d(1,0,0));Vec3d side=unit(axis.crossProduct(new Vec3d(0,1,0)),new Vec3d(1,0,0));
        Vec3d up=axis.crossProduct(side).normalize();
        Vec3d offset=side.multiply(Math.cos(tilt)).add(up.multiply(Math.sin(tilt)));
        double alpha=age<.075?clamp(age/.075):age<.66?1:Math.pow(clamp(1-(age-.66)/.34),.8);
        double reveal=clamp(age/.09);int n=16;
        for(int i=0;i<n;i++){
            double a=-1+2.0*i/n,b=-1+2.0*(i+1)/n;
            if(Math.min(Math.abs(a),Math.abs(b))>reveal)continue;
            Vec3d p=crackPoint(c,axis,offset,r,a,phase),q=crackPoint(c,axis,offset,r,b,phase);
            double width=.12*(.35+.65*Math.sin(Math.PI*(i+.5)/n));
            ribbon(v,p,q,offset,width*1.5,alpha*.28,0x6152E8);
            ribbon(v,p,q,offset,width*.65,alpha,0x171030);
            ribbon(v,p,q,offset,width,alpha*.7,0x7064FF);
            ribbon(v,p,q,up,width*.7,alpha,0x7064FF);
            ribbon(v,p,q,offset,width*.16,alpha,0xE7DAFF);
            ribbon(v,p,q,up,width*.12,alpha,0xE7DAFF);
            if(i%5==2&&reveal>.75){Vec3d branch=q.add(axis.multiply(.3)).add(offset.multiply((i%2==0?1:-1)*.38));ribbon(v,q,branch,up,.035,alpha*.8,0xB48AFF);}
        }
    }
    private static Vec3d crackPoint(Vec3d c,Vec3d a,Vec3d s,double r,double u,int phase){
        double jitter=Math.sin(u*43+phase*2.1)*.045*Math.sin(Math.PI*(u+1)/2);
        return c.add(a.multiply(u*r)).add(s.multiply(jitter));
    }
    /** Detached emissive streaks along the actual dash segment (not a forward crescent). */
    private static void dashWake(VertexConsumer v,Vec3d c,Vec3d d,double r,double age){
        double length=d.length();if(length<.01||length>40)return;
        Vec3d axis=d.normalize(),side=unit(axis.crossProduct(new Vec3d(0,1,0)),new Vec3d(1,0,0));
        Vec3d up=unit(side.crossProduct(axis),new Vec3d(0,1,0));
        double alpha=Math.pow(clamp(1-age/.48),1.6);
        for(int j=0;j<3;j++){
            double shift=(j-1)*r*.52;
            Vec3d start=c.add(side.multiply(shift)),end=start.add(d);
            for(int i=0;i<20;i++){
                double a=i/20.0,b=(i+1)/20.0;
                double width=r*(.13+.31*Math.sin(Math.PI*(i+.5)/20.0))*(j==1?1:.45);
                Vec3d p=start.lerp(end,a),q=start.lerp(end,b);
                ribbon(v,p,q,up,width*2,alpha*.20,0x6255FF);
                ribbon(v,p,q,side,width*1.35,alpha*.32,0x7665FF);
                ribbon(v,p,q,up,width,alpha*.83,0xA27DFF);
                ribbon(v,p,q,up,width*.22,alpha,0xE8DAFF);
            }
        }
    }
    private static void wave(VertexConsumer v,Vec3d c,Vec3d d,double r,double tilt,double age,boolean white){
        Vec3d axis=unit(d.multiply(1,0,1),new Vec3d(0,0,1));
        Vec3d side=unit(new Vec3d(-axis.z,0,axis.x),new Vec3d(1,0,0));
        Vec3d up=new Vec3d(0,1,0);
        if(tilt!=0)side=side.multiply(Math.cos(tilt)).add(up.multiply(Math.sin(tilt)));
        c=c.add(axis.multiply(clamp(age/.05)*.65));
        double alpha=clamp(1-age/.16);
        // A forward-facing, diagonal crescent: its center projects forward instead of hanging downward.
        for(int i=0;i<28;i++){
            double a=-1.18+i*2.36/28,b=-1.18+(i+1)*2.36/28;
            Vec3d p=c.add(side.multiply(Math.sin(a)*r))
                    .add(axis.multiply(Math.cos(a)*r*.32))
                    .add(up.multiply(Math.sin(a)*r*.24));
            Vec3d q=c.add(side.multiply(Math.sin(b)*r))
                    .add(axis.multiply(Math.cos(b)*r*.32))
                    .add(up.multiply(Math.sin(b)*r*.24));
            double width=.18*Math.sin(Math.PI*(i+.5)/28);
            ribbon(v,p,q,axis,width*1.5,alpha*.35,white?0xFFFFFF:0x1235BC);
            ribbon(v,p,q,axis,width,alpha,white?0xFFFFFF:0x2559FA);
            ribbon(v,p,q,axis,width*.22,alpha,white?0xFFFFFF:0x94C3FF);
            ribbon(v,p,q,up,width*.45,alpha,white?0xEAF7FF:0x878BFF);
        }
    }
    private static void collapse(VertexConsumer v,Vec3d c,double r,double age){
        double t=clamp(age/.48),alpha=Math.pow(1-t,1.5);
        for(int i=0;i<24;i++){double a=i*2.399963,b=(i%7-3)*.29;Vec3d axis=new Vec3d(Math.cos(a),b,Math.sin(a)).normalize();Vec3d p=c.add(axis.multiply(r*(.12+t*.92)));Vec3d q=p.add(axis.multiply(.15+.25*(1-t)));ribbon(v,p,q,unit(axis.crossProduct(new Vec3d(0,1,0)),new Vec3d(1,0,0)),.05*(1-t),alpha,0xFFFFFF);}
        for(int j=0;j<3;j++){
            double angle=j*Math.PI/3;Vec3d a=new Vec3d(Math.cos(angle),0,Math.sin(angle)),b=new Vec3d(0,1,0);
            double radius=r*(.25+.75*Math.sin(Math.PI*t));
            for(int i=0;i<36;i++){
                double x=i*Math.PI*2/36,y=(i+1)*Math.PI*2/36;
                Vec3d p=c.add(a.multiply(Math.cos(x)*radius)).add(b.multiply(Math.sin(x)*radius));
                Vec3d q=c.add(a.multiply(Math.cos(y)*radius)).add(b.multiply(Math.sin(y)*radius));
                ribbon(v,p,q,unit(a.crossProduct(b),new Vec3d(1,0,0)),.07*(1-t),alpha,0xF4FAFF);
            }
        }
    }
    private static void ribbon(VertexConsumer v,Vec3d p,Vec3d q,Vec3d axis,double width,double alpha,int rgb){
        Vec3d s=axis.multiply(width);int bright=argb((int)(alpha*255),(rgb>>16)&255,(rgb>>8)&255,rgb&255),clear=bright&0xFFFFFF;
        quad(v,p.subtract(s),q.subtract(s),q,p,clear,clear,bright,bright);
        quad(v,p,q,q.add(s),p.add(s),bright,bright,clear,clear);
    }
    private static int argb(int a,int r,int g,int b){return (Math.max(0,Math.min(255,a))<<24)|(r<<16)|(g<<8)|b;}
    private static void quad(VertexConsumer v,Vec3d a,Vec3d b,Vec3d c,Vec3d d,int ca,int cb,int cc,int cd){
        Vec3d n=unit(b.subtract(a).crossProduct(d.subtract(a)),new Vec3d(0,1,0));
        vertex(v,a,n,ca,0,0);vertex(v,b,n,cb,1,0);vertex(v,c,n,cc,1,1);vertex(v,d,n,cd,0,1);
    }
    private static void vertex(VertexConsumer v,Vec3d p,Vec3d n,int color,float u,float w){
        v.vertex((float)p.x,(float)p.y,(float)p.z).color((color>>16)&255,(color>>8)&255,color&255,(color>>>24)&255).texture(u,w).overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal((float)n.x,(float)n.y,(float)n.z);
    }
}
