package com.miseru.starblades.client;
import com.miseru.starblades.BladePackets;
import com.miseru.starblades.ReunionJumpTimeline;
import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.SwordDance;
import com.miseru.starblades.DihuiEchoTimeline;
import com.miseru.starblades.BranchMotion;
import com.miseru.starblades.item.ModItems;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import java.util.ArrayList;
import java.util.List;

public final class GhostRenderer {
    private record Echo(int owner, Vec3d pos,float yaw,long born,long expiry,int target,Vec3d offset) {}
    private static final List<Echo> echoes=new ArrayList<>();
    private record ReplayFrame(BladePackets.Replay packet,long start){
        boolean blink(){return packet.phase()>=1 && packet.phase()<=9;}
        int life(){return replayDuration(packet.phase())+(blink()?GlitchBeat.FADE:0);}
    }
    private static final List<ReplayFrame> replays=new ArrayList<>();
    private record DimensionalFrame(BladePackets.DimensionalEcho packet,ActorFrame[] landings,int[] offsets){
        DimensionalFrame(BladePackets.DimensionalEcho packet){
            this(packet,new ActorFrame[packet.phases().length],packet.offsets());
        }
        int lifetime(){
            return packet.duration();
        }
        void remember(ActorFrame a){
            if(a!=null && a.stage()>0 && a.stage()<landings.length && landings[a.stage()]==null)
                landings[a.stage()]=a;
        }
    }
    public record ActorFrame(BladePackets.DimensionalEcho packet,Vec3d position,float yaw,float age,int phase,int stage){}
    private static final List<DimensionalFrame> dimensionalEchoes=new ArrayList<>();
    private static final java.util.LinkedHashSet<Long> seenDimensional=new java.util.LinkedHashSet<>();
    private static final java.util.LinkedHashSet<Long> seenReplay=new java.util.LinkedHashSet<>();
    private static boolean synthetic;
    public record SwingSample(int phase,float tick,boolean lunge){}
    private static SwingSample swingSample;
    public static SwingSample swingSample(){return swingSample;}
    private static void poseSwing(AbstractClientPlayerEntity player,int phase,float tick,boolean lunge,float delta){
        swingSample=new SwingSample(phase,tick,lunge);
        try {
            model.setAngles(player,player.limbAnimator.getPos(delta),player.limbAnimator.getSpeed(delta),player.age+delta,0,0);
        } finally { swingSample=null; }
    }
    public static boolean renderingSynthetic(){return synthetic;}
    public static boolean isGhostModel(Object candidate){return candidate==model;}
    public static void receiveReplay(BladePackets.Replay packet){
        var c=MinecraftClient.getInstance();if(c.world==null||packet.phase()<0||packet.phase()>SwordDance.MAX_PHASE)return;
        if(world!=c.world){clear();world=c.world;}
        if(!seenReplay.add(packet.eventId()))return;
        while(seenReplay.size()>1024)seenReplay.removeFirst();
        if(packet.phase()>=1 && packet.phase()<=9){
            // A new attack displaces the older of the two, even with bunched packets.
            boolean kept=false;
            for(int i=replays.size()-1;i>=0;i--){
                var old=replays.get(i);
                if(!old.blink()||old.packet.owner()!=packet.owner())continue;
                if(kept)replays.remove(i);
                else {
                    kept=true;
                    long fadeStart=System.nanoTime()-replayDuration(old.packet.phase())*50_000_000L;
                    replays.set(i,new ReplayFrame(old.packet,Math.min(old.start,fadeStart)));
                }
            }
        }
        if(replays.size()>=128)replays.removeFirst();replays.add(new ReplayFrame(packet,System.nanoTime()));
    }
    public static void receiveDimensionalEcho(BladePackets.DimensionalEcho packet){
        var c=MinecraftClient.getInstance();
        if(c.world==null||packet.branchId()<1||packet.branchId()>4||packet.duration()<1
                ||packet.phases().length<1||packet.phases().length>10)return;
        if(world!=c.world){clear();world=c.world;}
        if(!seenDimensional.add(packet.eventId()))return;
        while(seenDimensional.size()>512)seenDimensional.removeFirst();
        long elapsed=c.world.getTime()-packet.startTick();
        if(elapsed>=packet.duration())return;
        if(dimensionalEchoes.size()>=32)dimensionalEchoes.remove(0);
        dimensionalEchoes.add(new DimensionalFrame(packet));
    }
    private static boolean frozenBlade;
    static boolean frozenBlade(){return frozenBlade;}
    private static int weaponTint;
    static int weaponTint(){return weaponTint;}
    private record Worn(int state,long expiry) {}
    private static final java.util.Map<Integer,Worn> worn=new java.util.HashMap<>();
    public static void receiveWear(BladePackets.Wear packet){
        var c=MinecraftClient.getInstance();if(c.world==null)return;
        if(world!=c.world){clear();world=c.world;}
        if(packet.state()==0)worn.remove(packet.owner());else worn.put(packet.owner(),new Worn(packet.state(),c.world.getTime()+45));
    }
    private static Object world;
    private static PlayerEntityModel<AbstractClientPlayerEntity> model;
    public static void clear(){echoes.clear();replays.clear();seenReplay.clear();dimensionalEchoes.clear();seenDimensional.clear();worn.clear();world=null;model=null;}
    public static void receive(BladePackets.Ghost g){
        var c=MinecraftClient.getInstance();if(c.world==null)return;
        if(world!=c.world){clear();world=c.world;}
        if(g.lifetime()<=0){
            echoes.removeIf(e->e.owner==g.owner());
            return;
        }
        if(g.target()>=0)echoes.removeIf(e->e.owner==g.owner()&&e.target>=0);
        long born=c.world.getTime();
        if(g.target()==BladePackets.PURSUIT_CAMERA_ECHO && c.player!=null && c.player.getId()==g.owner())
            PursuitCamera.start(g,born);
        if(echoes.size()>=128)echoes.remove(0);
        echoes.add(new Echo(g.owner(),new Vec3d(g.x(),g.y(),g.z()),g.yaw(),born,born+g.lifetime(),g.target(),new Vec3d(g.dx(),g.dy(),g.dz())));
    }
    public static boolean localMark(){
        var c=MinecraftClient.getInstance();
        if(c.player==null||c.world==null||world!=c.world)return false;
        for(var echo:echoes)if(echo.owner==c.player.getId() && echo.target>=0 && echo.expiry>=c.world.getTime())return true;
        return false;
    }
    public static void tick(MinecraftClient c){
        if(world!=c.world){clear();world=c.world;}
        if(c.world==null)return;
        echoes.removeIf(e->e.expiry<c.world.getTime());
        replays.removeIf(e->System.nanoTime()-e.start>e.life()*50_000_000L);
        dimensionalEchoes.removeIf(e->c.world.getTime()-e.packet.startTick()>=e.lifetime());
        // Capture even when no world frame renders during a short blink.
        for(var f:dimensionalEchoes){
            if(f.packet.branchId()!=1)continue;
            long age=c.world.getTime()-f.packet.startTick();
            for(int j=1;j<f.offsets.length;j++){
                if(age<f.offsets[j])break;
                if(f.landings[j]==null && (j+1==f.offsets.length || age<f.offsets[j+1]))
                    f.remember(sampleActor(c,f.packet,0));
            }
        }
        worn.values().removeIf(e->e.expiry<c.world.getTime());
    }
    public static int wearState(int owner){var entry=worn.get(owner);return entry==null?0:entry.state();}
    public static void init(){WorldRenderEvents.AFTER_ENTITIES.register(GhostRenderer::render);}
    private static void render(WorldRenderContext ctx){
        var c=MinecraftClient.getInstance(); if(c.world==null||ctx.matrixStack()==null||ctx.consumers()==null)return;
        if(model==null)model=new PlayerEntityModel<AbstractClientPlayerEntity>(c.getEntityModelLoader().getModelPart(EntityModelLayers.PLAYER),false);
        model.child=false;
        Vec3d camera=ctx.camera().getPos();
        for(var frame:replays){var a=frame.packet;
            if(c.world.getEntityById(a.owner()) instanceof AbstractClientPlayerEntity p){
                Vec3d pos=new Vec3d(a.x(),a.y(),a.z());float age=(System.nanoTime()-frame.start)/50_000_000f;
                if(age<frame.life()&&pos.squaredDistanceTo(camera)<96*96){
                    boolean combo=SwordDance.dihuiCombo(a.phase());
                    Vec3d replayPos=a.phase()==SwordDance.FREE_THRUST?pos:combo?approachPosition(pos,a.yaw(),a.phase(),age):visibleReplayPosition(c,p,pos,a.yaw());
                    // Keep the recorded contact point; do not shift it behind the player again.
                    if(replayPos!=null&&(!combo||canDrawReplayBody(replayPos,camera)))drawReplay(ctx,p,replayPos,a,age);
                }
            }
        }
        float delta=c.getRenderTickCounter().getTickDelta(false);
        for(var frame:dimensionalEchoes){
            var actor=TianshaCinematicCamera.focusedFrame(frame.packet());
            if(actor==null)actor=sampleActor(c,frame.packet(),delta);
            if(!(c.world.getEntityById(frame.packet.owner()) instanceof AbstractClientPlayerEntity player)||!player.isAlive())continue;
            if(frame.packet.branchId()==1 && actor!=null){
                frame.remember(actor);
                int stage=GlitchBeat.previous(actor.stage());
                if(stage>0){
                    var saved=frame.landings[stage];
                    int alpha=GlitchBeat.alpha(actor.age()-frame.offsets[actor.stage()]);
                    if(saved!=null&&alpha>0&&saved.position().squaredDistanceTo(camera)<96*96)
                        drawBlink(ctx,player,saved,4,(alpha<<24)|GlitchBeat.color(stage),false);
                }
            }
            if(actor!=null&&actor.position().squaredDistanceTo(camera)<96*96)drawDimensionalEcho(ctx,player,actor);
        }
        // Passive companion afterimages trail behind the carried-blade user.
        // Keep the original RGB tints and soft vertical drift; these are visual
        // only and never participate in hit detection.
        for(var player:c.world.getPlayers()){
            if(FuriosoPose.active(BladeAnimations.currentPhase(player.getId())))continue;
            boolean hasTiansha=BladeHandLayout.available(player,ModItems.TIAN_SHA_STAR_BLADE);
            boolean hasDihui=BladeHandLayout.available(player,ModItems.DI_HUI_STAR_BLADE);
            if(!hasTiansha&&!hasDihui)continue;
            if(BladeAnimations.currentPhase(player.getId())==22 &&
                    BladeAnimations.phaseAge(player.getId(),delta)>=com.miseru.starblades.DimensionalCutTimeline.SHEATH_START)continue;
            if(player.squaredDistanceTo(camera)>32.0*32.0)continue;
            if(player==c.player&&c.options.getPerspective().isFirstPerson())continue;

            double yawRadians=Math.toRadians(player.getBodyYaw());
            // Minecraft forward is (-sin(yaw), 0, cos(yaw)); the opposite
            // vector is the actor's rear. All three copies use this same axis.
            Vec3d rear=new Vec3d(Math.sin(yawRadians),0,-Math.cos(yawRadians));
            Vec3d base=player.getPos();
            float bodyYaw=player.getBodyYaw();

            double bobA=Math.sin(player.age*.71)*.045;
            double bobB=Math.sin(player.age*.71+2.1)*.045;
            double bobC=Math.sin(player.age*.71+4.2)*.045;
            draw(ctx,model,player,base.add(rear.multiply(.24)).add(0,.025+bobA,0),bodyYaw,0x48FF2850,false);
            draw(ctx,model,player,base.add(rear.multiply(.49)).add(0,.075+bobB,0),bodyYaw,0x483DFF70,false);
            draw(ctx,model,player,base.add(rear.multiply(.74)).add(0,.125+bobC,0),bodyYaw,0x484280FF,false);
        }
        long now=c.world.getTime();
        for(var e:echoes)if(c.world.getEntityById(e.owner) instanceof AbstractClientPlayerEntity p){
            Vec3d pos=e.pos;
            if(e.target>=0){
                var target=c.world.getEntityById(e.target);
                if(target==null||!target.isAlive())continue;
                pos=target.getLerpedPos(delta).add(e.offset);
            }else if(e.offset.lengthSquared()>0){
                float age=now-e.born+delta;
                pos=pos.add(e.offset.multiply(Math.min(1,age/(e.expiry-e.born))));
                if(pos.squaredDistanceTo(camera)<4096)
                    drawReplay(ctx,p,pos,new BladePackets.Replay(e.owner,pos.x,pos.y,pos.z,e.yaw,SwordDance.FREE_THRUST,0,false,e.born,false),age);
                continue;
            }
            if(pos.squaredDistanceTo(camera)>=4096||!canDrawGhost(c,pos,camera))continue;
            float remaining=Math.max(0,e.expiry-now);
            float fadeWindow=Math.min(3.0f,Math.max(1.0f,e.expiry-e.born));
            float fade=Math.min(1.0f,remaining/fadeWindow);
            int alpha=(int)(0x66*fade);
            draw(ctx,model,p,pos,e.yaw,(alpha<<24)|0x3CAFFF,true);
        }
    }
    /** Never place an echo body over the real actor or between camera and a real player. */
    private static boolean canDrawGhost(MinecraftClient c,Vec3d pos,Vec3d camera){
        return canDrawBounds(c,camera,new net.minecraft.util.math.Box(pos.add(-1.85,-1.0,-1.85),pos.add(1.85,3.2,1.85)));
    }
    // Doubled weapons can extend outside the body culling volume. Cull only
    // the opaque held item if its conservative reach could hide a real player.
    /** Replay silhouettes are depth-tested against the already-rendered real player. */
    private static boolean canDrawReplayBody(Vec3d pos,Vec3d camera){
        return !new net.minecraft.util.math.Box(pos.add(-1.0,-.5,-1.0),pos.add(1.0,2.5,1.0)).contains(camera);
    }
    private static net.minecraft.util.math.Box silhouetteBounds(Vec3d pos){
        return new net.minecraft.util.math.Box(pos.add(-.55,-.15,-.55),pos.add(.55,2.10,.55));
    }
    /** Basic Di Hui echoes trail behind the real actor along the attack axis, never to its side. */
    private static Vec3d visibleReplayPosition(MinecraftClient c,AbstractClientPlayerEntity player,Vec3d pos,float yaw){
        Vec3d forward=new Vec3d(-Math.sin(Math.toRadians(yaw)),0,Math.cos(Math.toRadians(yaw))).normalize();
        if(!overlapsLivePlayer(c,silhouetteBounds(pos)))return pos;
        Vec3d candidate=pos.subtract(forward.multiply(.92));
        if(!overlapsLivePlayer(c,silhouetteBounds(candidate)))return candidate;
        candidate=pos.subtract(forward.multiply(1.25));
        if(!overlapsLivePlayer(c,silhouetteBounds(candidate)))return candidate;
        return null;
    }
    private static boolean overlapsLivePlayer(MinecraftClient c,net.minecraft.util.math.Box bounds){
        for(var live:c.world.getPlayers())if(live.isAlive()&&bounds.intersects(live.getBoundingBox().expand(.12)))return true;
        return false;
    }
    private static Vec3d approachPosition(Vec3d contact,float yaw,int phase,float age){
        double a=Math.toRadians(yaw);
        Vec3d forward=new Vec3d(-Math.sin(a),0,Math.cos(a));
        return contact.subtract(forward.multiply(DihuiEchoTimeline.APPROACH_DISTANCE*(1-DihuiEchoTimeline.approachProgress(phase,age))));
    }
    private static int replayDuration(int phase){
        if(phase==SwordDance.FREE_THRUST)return SwordDance.FREE_THRUST_TICKS;
        if(SwordDance.dihuiCombo(phase))return DihuiEchoTimeline.duration(phase);
        if(ReunionPose.active(phase))return ReunionPose.replayDuration(phase);
        if(FuriosoPose.active(phase))return FuriosoPose.replayDuration(phase);
        return 8;
    }
    private static boolean canDrawGhostWeapon(MinecraftClient c,Vec3d pos,Vec3d camera){
        return canDrawBounds(c,camera,new net.minecraft.util.math.Box(pos.add(-3.6,-3.6,-3.6),pos.add(3.6,5.5,3.6)));
    }
    private static boolean canDrawBounds(MinecraftClient c,Vec3d camera,net.minecraft.util.math.Box bounds){
        if(bounds.contains(camera))return false;
        for(var p:c.world.getPlayers()){
            if(!p.isAlive())continue;
            var playerBounds=p.getBoundingBox().expand(.22);
            if(bounds.intersects(playerBounds))return false;
            // Conservative view-frustum test: sample the whole actor, not only its center.
            Vec3d center=playerBounds.getCenter();
            if(bounds.raycast(camera,center).isPresent())return false;
            for(double x:new double[]{playerBounds.minX,playerBounds.maxX})
                for(double y:new double[]{playerBounds.minY,playerBounds.maxY})
                    for(double z:new double[]{playerBounds.minZ,playerBounds.maxZ})
                        if(bounds.raycast(camera,new Vec3d(x,y,z)).isPresent())return false;
        }
        return true;
    }
    private static float directionYaw(Vec3d direction){
        return (float)(Math.toDegrees(Math.atan2(direction.z,direction.x))-90.0);
    }

    public static void cancelDimensionalScene(int owner,long startTick){
        dimensionalEchoes.removeIf(e->e.packet().owner()==owner&&e.packet().sceneStart()==startTick);
    }

    /** Both camera and renderer consume this exact visible actor transform and server tick clock. */
    public static List<ActorFrame> sceneActors(int owner,long startTick,float tickDelta){
        var c=MinecraftClient.getInstance();
        List<ActorFrame> result=new ArrayList<>();
        if(c.world==null||world!=c.world)return result;
        for(var frame:dimensionalEchoes){
            var p=frame.packet();
            if(p.owner()!=owner||p.sceneStart()!=startTick)continue;
            var actor=sampleActor(c,p,tickDelta);
            if(actor!=null && actor.age()<branchLength(p))result.add(actor);
        }
        return result;
    }

    private static int branchLength(BladePackets.DimensionalEcho p){
        return switch(p.branchId()){
            case 1 -> com.miseru.starblades.BranchChoreography.POSE_END;
            case 2 -> com.miseru.starblades.BranchSwitchTimeline.LOCKED_END;
            case 3 -> 8;
            default -> ReunionJumpTimeline.ECHO_END;
        };
    }
    private static ActorFrame sampleActor(MinecraftClient c,BladePackets.DimensionalEcho packet,float tickDelta){
        if(c.world==null||!(c.world.getEntityById(packet.owner()) instanceof AbstractClientPlayerEntity player)||!player.isAlive())return null;
        float age=(float)(c.world.getTime()-packet.startTick())+tickDelta;
        if(age<0||age>=packet.duration())return null;
        Vec3d base=new Vec3d(packet.x(),packet.y(),packet.z());
        EchoAction action=actionAt(packet,age);
        Vec3d pos=dimensionalEchoMotion(packet,base,age,action);
        Vec3d targetPos=dimensionalTargetPosition(c,packet);
        float yaw=packet.yaw();
        Vec3d aim=targetPos.subtract(pos).multiply(1,0,1);
        if(aim.lengthSquared()>1.0e-5)yaw=directionYaw(aim);
        return new ActorFrame(packet,pos,yaw,age,action.phase(),action.stage());
    }

    private record EchoAction(int phase,float tick,int stage){}

    /** Current branch skill segment sampled from the server-authored fake-player timeline. */
    private static EchoAction actionAt(BladePackets.DimensionalEcho packet,float age){
        int[] phases=packet.phases(),offsets=packet.offsets();
        int active=0;
        for(int i=1;i<offsets.length;i++){
            if(age>=offsets[i])active=i;else break;
        }
        return new EchoAction(phases[active],Math.max(0,age-offsets[active]),active);
    }

    private static Vec3d dimensionalTargetPosition(MinecraftClient c,BladePackets.DimensionalEcho packet){
        if(c.world!=null&&c.world.getEntityById(packet.targetEntityId()) instanceof LivingEntity target&&target.isAlive())return target.getPos();
        // A dead or unloaded target must not snap the cinematic actor back to its spawn.
        return new Vec3d(packet.targetX(),packet.targetY(),packet.targetZ());
    }

    private static Vec3d dimensionalEchoMotion(BladePackets.DimensionalEcho packet,Vec3d base,float age,EchoAction action){
        Vec3d targetPos=dimensionalTargetPosition(MinecraftClient.getInstance(),packet);

        // Each of the nine contacts advances the orbit independently of repeated form IDs.
        if(packet.branchId()==1){
            if(action.stage()==0)return base;
            double initial=Math.atan2(base.z-packet.targetZ(),base.x-packet.targetX());
            double angle=BranchMotion.angle(initial,action.stage());
            double radius=Math.max(1.75,packet.targetWidth()*.5+.65);
            var world=MinecraftClient.getInstance().world;
            for(int i=0;i<8;i++){
                double a=angle+((i+1)/2)*(i%2==1?1:-1)*Math.PI/4;
                Vec3d point=targetPos.add(Math.cos(a)*radius,0,Math.sin(a)*radius);
                if(world.getBlockCollisions(null,net.minecraft.util.math.Box.of(point.add(0,.91,0),.6,1.78,.6)).iterator().hasNext())continue;
                return point;
            }
            return base;
        }

        if(packet.branchId()==2){
            Vec3d firing=com.miseru.starblades.DimensionalEchoPlan.waveOrigin(base,targetPos,packet.yaw());
            if(action.phase()!=14)return base.lerp(firing,Math.min(1,age/2));
            Vec3d end=targetPos.add(targetPos.subtract(firing).multiply(1,0,1).normalize().multiply(1.7));
            return firing.lerp(end,BranchMotion.thrustProgress((long)action.tick()));
        }

        if(packet.branchId()==3){
            Vec3d forward=targetPos.subtract(base).multiply(1,0,1);
            if(forward.lengthSquared()<1.0e-5)
                forward=new Vec3d(-Math.sin(Math.toRadians(packet.yaw())),0,Math.cos(Math.toRadians(packet.yaw())));
            forward=forward.normalize();
            double u=Math.max(0,Math.min(1,age/4.0));
            double eased=u*u*(3.0-2.0*u);
            return base.lerp(targetPos.subtract(forward.multiply(1.15)),eased);
        }

        if(packet.branchId()==4){
            if(age>=ReunionJumpTimeline.ECHO_TRAVEL_TICKS)return targetPos;
            float t=(float)Math.max(0.0,Math.min(1.0,age/ReunionJumpTimeline.ECHO_TRAVEL_TICKS));
            float eased=t*t*(3f-2f*t);
            return base.lerp(targetPos,eased).add(0,ReunionJumpTimeline.ECHO_ARC_HEIGHT*4.0*t*(1.0-t),0);
        }
        return base;
    }

    private static void glitchLines(WorldRenderContext ctx,Vec3d pos,float k,int tint){
        var layer=RenderLayer.getEntityTranslucentEmissive(net.minecraft.util.Identifier.of("starblades","textures/misc/erase_white.png"),false);
        var v=ctx.consumers().getBuffer(layer);
        var ms=ctx.matrixStack();
        Vec3d d=pos.subtract(ctx.camera().getPos());
        ms.push();
        ms.translate(d.x,d.y+1,d.z);
        ms.multiply(ctx.camera().getRotation());
        var mat=ms.peek().getPositionMatrix();
        for(int i=0;i<12;i++){
            float x=(float)Math.sin(i*37)*.51f*k,y=i*.16f-.86f;
            float half=(i==7?1.65f:.24f+(i%4)*.18f)*k,h=i==7?.019f:.009f;
            int c=i%3==1?0xffffff:tint;
            for(int corner=0;corner<4;corner++)
                v.vertex(mat,x+(corner==0||corner==3?-half:half),y+(corner<2?-h:h),.18f)
                    .color(c>>>16&255,c>>>8&255,c&255,Math.round(225*k)).texture(.5f,.5f)
                    .overlay(OverlayTexture.DEFAULT_UV).light(0xf000f0).normal(0,0,1);
        }
        ms.pop();
        flushGhostLayer(ctx,layer);
    }

    private static void drawBlink(WorldRenderContext ctx,AbstractClientPlayerEntity player,ActorFrame a,
                                  float tick,int tint,boolean flash){
        Vec3d p=a.position();
        var replay=new BladePackets.Replay(a.packet().owner(),p.x,p.y,p.z,a.yaw(),a.phase(),0,false,a.packet().eventId(),false);
        frozenBlade=true;
        try{drawReplay(ctx,player,p,replay,tick,tint,flash);}
        finally{frozenBlade=false;}
    }

    private static void drawDimensionalEcho(WorldRenderContext ctx,AbstractClientPlayerEntity player,ActorFrame actor){
        var packet=actor.packet();
        Vec3d pos=actor.position();
        float yaw=actor.yaw(),age=actor.age();
        int phase=actor.phase();
        float actionTick=Math.min(age,branchLength(packet)-.01f)-packet.offsets()[actor.stage()];
        if(packet.branchId()==1){
            // Scene lifetime owns visibility, including the final held pose.
            int tint=actor.stage()==0?0xb49694ff:GlitchBeat.flashTint(actor.stage(),actionTick);
            drawBlink(ctx,player,actor,actionTick,tint,actor.stage()>0 && actionTick<3);
            return;
        }
        boolean dihuiSheathing=packet.branchId()==2&&phase==SwordDance.DIHUI_STOW;
        Vec3d relative=pos.subtract(ctx.camera().getPos());
        var matrices=ctx.matrixStack();
        matrices.push();
        try{
            matrices.translate(relative.x,relative.y,relative.z);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180-yaw));
            matrices.translate(0,-BranchFinishPose.horseDrop(phase,actionTick),0);
            if(packet.branchId()==3){
                float[] rootPose=HuntPose.sample(actionTick);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(rootPose[HuntPose.YAW]));
                matrices.translate(0,rootPose[HuntPose.BOB]/16.0,-rootPose[HuntPose.FORWARD]/16.0);
            }
            PlayerModelDimensions.apply(matrices);
            model.child=false;
            model.rightArmPose=dihuiSheathing?BipedEntityModel.ArmPose.EMPTY:BipedEntityModel.ArmPose.ITEM;
            model.leftArmPose=BipedEntityModel.ArmPose.ITEM;
            model.setAngles(player,0,0,player.age+age,0,0);

            // The afterimage is a virtual player actor: replay the selected branch's
            // actual imported body clip, not a generic frozen player silhouette.
            switch(packet.branchId()){

                case 2 -> {
                    if(ImportedSkillPose.active(phase))ImportedSkillPose.apply(model,phase,actionTick,false);
                    else if(CallistoThrustPose.active(phase))CallistoThrustPose.apply(model,phase,actionTick);
                }
                case 3 -> HuntPose.apply(model,actionTick);
                case 4 -> ReunionPose.apply(model,phase,actionTick);
                default -> { }
            }
            BranchFinishPose.apply(model,phase,actionTick);
            model.hat.copyTransform(model.head);
            model.jacket.copyTransform(model.body);
            model.leftSleeve.copyTransform(model.leftArm);
            model.rightSleeve.copyTransform(model.rightArm);
            model.leftPants.copyTransform(model.leftLeg);
            model.rightPants.copyTransform(model.rightLeg);
            float fade=1f;
            int alpha=(int)(104*fade);
            int rgb=switch(packet.branchId()){
                case 1->0xA58BFF; case 2->0x58C9FF; case 3->0xF5F7FF; default->0x9A86FF;
            };
            int tint=(alpha<<24)|rgb;
            RenderLayer ghostLayer=RenderLayer.getEntityTranslucentEmissive(player.getSkinTextures().texture(),false);
            VertexConsumer vertices=ctx.consumers().getBuffer(ghostLayer);
            weaponTint=tint;
            model.render(matrices,vertices,0xF000F0,OverlayTexture.DEFAULT_UV,tint);
            flushGhostLayer(ctx,ghostLayer);

            {
                if(!dihuiSheathing){
                    renderEchoItem(ctx,player,matrices,model.rightArm,ModItems.DI_HUI_STAR_BLADE,
                            ModelTransformationMode.THIRD_PERSON_RIGHT_HAND,phase,actionTick,packet.eventId(),false,false);
                }
                renderEchoItem(ctx,player,matrices,model.leftArm,ModItems.DI_HUI_STAR_BLADE,
                        ModelTransformationMode.THIRD_PERSON_LEFT_HAND,phase,actionTick,packet.eventId(),true,true);
            }
        }finally{matrices.pop();}
    }

    /** Render one weapon on the clone's animated hand, with the same item-space pose as the live actor. */
    private static void renderEchoItem(WorldRenderContext ctx,AbstractClientPlayerEntity player,
                                       net.minecraft.client.util.math.MatrixStack matrices,
                                       net.minecraft.client.model.ModelPart arm,net.minecraft.item.Item item,
                                       ModelTransformationMode mode,int phase,float tick,long eventId,
                                       boolean left,boolean sheathOnly){
        matrices.push();
        try{
            DihuiComboPose.socket(matrices,arm,left);
            synthetic=true;
            try{
                Runnable render=()->MinecraftClient.getInstance().getItemRenderer().renderItem(
                        new ItemStack(item),mode,0xF000F0,OverlayTexture.DEFAULT_UV,matrices,
                        ctx.consumers(),player.getWorld(),player.getId());
                if(sheathOnly)BladeRenderContext.run(BladeRenderContext.Purpose.SHEATH_ONLY,render);
                else BladeRenderContext.replay(phase,tick,eventId,render);
            }finally{synthetic=false;}
        }finally{matrices.pop();}
    }

    private static void drawReplay(WorldRenderContext ctx,AbstractClientPlayerEntity player,Vec3d pos,
                                   BladePackets.Replay replay,float age){
        drawReplay(ctx,player,pos,replay,age,0,false);
    }
    private static void drawReplay(WorldRenderContext ctx,AbstractClientPlayerEntity player,Vec3d pos,
                                   BladePackets.Replay replay,float age,int blinkTint,boolean flash){
        boolean persistent=blinkTint!=0;
        var matrices=ctx.matrixStack();
        Vec3d relative=pos.subtract(ctx.camera().getPos());
        matrices.push();
        try{
            matrices.translate(relative.x,relative.y,relative.z);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180-replay.yaw()));
            PlayerModelDimensions.apply(matrices);
            model.child=false;
            boolean combo=SwordDance.dihuiCombo(replay.phase());
            boolean furioso=FuriosoPose.active(replay.phase());
            boolean reunion=ReunionPose.active(replay.phase());
            model.rightArmPose=(furioso||reunion||!replay.left())?BipedEntityModel.ArmPose.ITEM:BipedEntityModel.ArmPose.EMPTY;
            model.leftArmPose=(furioso||reunion||replay.left())?BipedEntityModel.ArmPose.ITEM:BipedEntityModel.ArmPose.EMPTY;
            if (!combo && !persistent) model.setAngles(player,0,0,player.age,0,0);
            // Replays sample the same native clip clock as the live actor.
            float clipLength=replay.phase()==SwordDance.FREE_THRUST?SwordDance.FREE_THRUST_TICKS:combo?SwordDance.duration(replay.phase())
                    :reunion?ReunionPose.clipDuration(replay.phase())
                    :furioso?FuriosoPose.clipDuration(replay.phase()):8;
            float replayTick=Math.min(clipLength,Math.max(0,replay.poseTick()+age));
            if(combo || persistent)poseSwing(player,replay.phase(),replayTick,replay.lunge(),0);
            else if(replay.phase()==SwordDance.FREE_THRUST){
                float thrustAge=SpaceSlashPoseAnimator.thrustAge(replay.phase(),replayTick);
                matrices.translate(0,SpaceSlashPoseAnimator.hipDrop(thrustAge)/16,0);
                SpaceSlashPoseAnimator.applyThrust(model,thrustAge);
            }
            else if(reunion)ReunionPose.apply(model,replay.phase(),replayTick);
            else if(furioso)FuriosoPose.apply(model,replay.phase(),replayTick);
            if(!persistent && (furioso||reunion))BranchFinishPose.apply(model,replay.phase(),replayTick);
            model.hat.copyTransform(model.head);
            model.jacket.copyTransform(model.body);
            model.leftSleeve.copyTransform(model.leftArm);
            model.rightSleeve.copyTransform(model.rightArm);
            model.leftPants.copyTransform(model.leftLeg);
            model.rightPants.copyTransform(model.rightLeg);

            int alpha=persistent?180:(int)(160*Math.max(0,Math.min(1f,(replayDuration(replay.phase())-age)/3f)));
            if(!persistent&&furioso&&replay.phase()>0)
                alpha=GlitchBeat.alpha(age-replayDuration(replay.phase()));
            int tint=persistent?blinkTint:(alpha<<24)|0x9694FF;
            RenderLayer ghostLayer=RenderLayer.getEntityTranslucentEmissive(player.getSkinTextures().texture(),false);
            VertexConsumer vertices=ctx.consumers().getBuffer(ghostLayer);
            weaponTint=tint;
            model.render(matrices,vertices,0xF000F0,OverlayTexture.DEFAULT_UV,tint);
            flushGhostLayer(ctx,ghostLayer);

            if(flash){
                // Separate cyan/magenta channels at arrival; collapse both onto the pose in three ticks.
                float k=1-age/3f;
                for(int sign:new int[]{-1,1}){
                    matrices.push();
                    matrices.translate(sign*k*.24,0,0);
                    int split=(Math.round(k*122)<<24)|(sign<0?0x00ffff:0xff1a82);
                    model.render(matrices,ctx.consumers().getBuffer(ghostLayer),0xf000f0,OverlayTexture.DEFAULT_UV,split);
                    matrices.pop();
                }
                flushGhostLayer(ctx,ghostLayer);
                glitchLines(ctx,pos,k,blinkTint);
            }
            if(reunion){
                matrices.push();
                try{
                    DihuiComboPose.socket(matrices,model.rightArm,false);
                    synthetic=true;
                    try{
                        BladeRenderContext.replay(replay.phase(),replayTick,replay.eventId(),()->MinecraftClient.getInstance().getItemRenderer().renderItem(
                                new ItemStack(ModItems.DI_HUI_STAR_BLADE),ModelTransformationMode.THIRD_PERSON_RIGHT_HAND,
                                0xF000F0,OverlayTexture.DEFAULT_UV,matrices,ctx.consumers(),player.getWorld(),player.getId()));
                    }finally{synthetic=false;}
                }finally{matrices.pop();}
                matrices.push();
                try{
                    DihuiComboPose.socket(matrices,model.leftArm,true);
                    synthetic=true;
                    try{
                        BladeRenderContext.run(BladeRenderContext.Purpose.SHEATH_ONLY,()->MinecraftClient.getInstance().getItemRenderer().renderItem(
                                new ItemStack(ModItems.DI_HUI_STAR_BLADE),ModelTransformationMode.THIRD_PERSON_LEFT_HAND,
                                0xF000F0,OverlayTexture.DEFAULT_UV,matrices,ctx.consumers(),player.getWorld(),player.getId()));
                    }finally{synthetic=false;}
                }finally{matrices.pop();}
                return;
            }
            if(furioso){
                // Furioso always presents Di Hui in the right hand and its saya in the left.
                matrices.push();
                try{
                    DihuiComboPose.socket(matrices,model.rightArm,false);
                    synthetic=true;
                    try{
                        BladeRenderContext.replay(replay.phase(),replayTick,replay.eventId(),()->MinecraftClient.getInstance().getItemRenderer().renderItem(
                                new ItemStack(ModItems.DI_HUI_STAR_BLADE),ModelTransformationMode.THIRD_PERSON_RIGHT_HAND,
                                0xF000F0,OverlayTexture.DEFAULT_UV,matrices,ctx.consumers(),player.getWorld(),player.getId()));
                    }finally{synthetic=false;}
                }finally{matrices.pop();}
                matrices.push();
                try{
                    DihuiComboPose.socket(matrices,model.leftArm,true);
                    synthetic=true;
                    try{
                        BladeRenderContext.run(BladeRenderContext.Purpose.SHEATH_ONLY,()->MinecraftClient.getInstance().getItemRenderer().renderItem(
                                new ItemStack(ModItems.DI_HUI_STAR_BLADE),ModelTransformationMode.THIRD_PERSON_LEFT_HAND,
                                0xF000F0,OverlayTexture.DEFAULT_UV,matrices,ctx.consumers(),player.getWorld(),player.getId()));
                    }finally{synthetic=false;}
                }finally{matrices.pop();}
                return;
            }
            if(combo || replay.phase()==SwordDance.FREE_THRUST){
                for(boolean left:new boolean[]{false,true}){
                    matrices.push();try{
                        DihuiComboPose.socket(matrices,left?model.leftArm:model.rightArm,left);
                        synthetic=true;try{
                            Runnable draw=()->MinecraftClient.getInstance().getItemRenderer().renderItem(new ItemStack(ModItems.DI_HUI_STAR_BLADE),
                                    left?ModelTransformationMode.THIRD_PERSON_LEFT_HAND:ModelTransformationMode.THIRD_PERSON_RIGHT_HAND,
                                    0xF000F0,OverlayTexture.DEFAULT_UV,matrices,ctx.consumers(),player.getWorld(),player.getId());
                            if(left)BladeRenderContext.run(BladeRenderContext.Purpose.SHEATH_ONLY,draw);else BladeRenderContext.replay(replay.phase(),replayTick,replay.eventId(),draw);
                        }finally{synthetic=false;}
                    }finally{matrices.pop();}
                }
                return;
            }
            matrices.push();
            try{
                var arm=replay.left()?model.leftArm:model.rightArm;
                DihuiComboPose.socket(matrices,arm,replay.left());
                synthetic=true;
                try{
                    MinecraftClient.getInstance().getItemRenderer().renderItem(
                            new ItemStack(ModItems.DI_HUI_STAR_BLADE),
                            replay.left()?ModelTransformationMode.THIRD_PERSON_LEFT_HAND:ModelTransformationMode.THIRD_PERSON_RIGHT_HAND,
                            0xF000F0,OverlayTexture.DEFAULT_UV,matrices,ctx.consumers(),player.getWorld(),player.getId());
                }finally{synthetic=false;}
            }finally{matrices.pop();}
        }finally{matrices.pop();}
    }

    /**
     * Match Valencina's PalermoBladeTrailRenderer translucent pass:
     * retain depth testing, use the emissive translucent layer's color-only write mask,
     * and flush only this layer so afterimages never write into the scene depth buffer.
     */
    private static void flushGhostLayer(WorldRenderContext ctx,RenderLayer layer){
        if(ctx.consumers() instanceof VertexConsumerProvider.Immediate immediate){
            immediate.draw(layer);
        }
    }

    private static void draw(WorldRenderContext ctx,PlayerEntityModel<AbstractClientPlayerEntity> model,AbstractClientPlayerEntity p,Vec3d pos,float yaw,int color,boolean ready){
        var ms=ctx.matrixStack(); Vec3d rel=pos.subtract(ctx.camera().getPos());
        ms.push(); ms.translate(rel.x,rel.y,rel.z); ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180-yaw)); PlayerModelDimensions.apply(ms);
        model.child=false;
        int phase=BladeAnimations.currentPhase(p.getId());
        boolean swing=!ready&&SwordDance.isNormal(phase);
        float delta=MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
        if(swing)poseSwing(p,phase,BladeAnimations.phaseAge(p.getId(),delta),
                SwordDance.lunge(p,BladeAnimations.strokeStart(p.getId()),phase),delta);
        else model.setAngles(p,0,0,ready?0:p.age,0,0);
        float seated=ready?0:DimensionalSkylight.kneel(p.getId(),delta);
        if(seated>0){
            SpaceSlashPoseAnimator.kneel(model,seated);
            ms.translate(0,SpaceSlashPoseAnimator.seatedDrop(seated)/16,0);
        }
        if(ready && !swing){model.rightArm.pitch=-1.85f;model.rightArm.yaw=-0.25f;model.leftArm.pitch=-0.7f;model.rightSleeve.copyTransform(model.rightArm);model.leftSleeve.copyTransform(model.leftArm);}
        RenderLayer ghostLayer=RenderLayer.getEntityTranslucentEmissive(p.getSkinTextures().texture(),false);
        VertexConsumer vertices=ctx.consumers().getBuffer(ghostLayer);
        weaponTint=color;
        model.render(ms,vertices,0xF000F0,OverlayTexture.DEFAULT_UV,color);
        flushGhostLayer(ctx,ghostLayer);
        if(seated>0){ThrustKnee.set(model.rightLeg,0);ThrustKnee.set(model.leftLeg,0);}
        if(ready&&canDrawGhostWeapon(MinecraftClient.getInstance(),pos,ctx.camera().getPos())){ms.push();DihuiComboPose.socket(ms,model.rightArm,false);
            synthetic=true;try{MinecraftClient.getInstance().getItemRenderer().renderItem(new ItemStack(ModItems.DI_HUI_STAR_BLADE),ModelTransformationMode.THIRD_PERSON_RIGHT_HAND,0xF000F0,OverlayTexture.DEFAULT_UV,ms,ctx.consumers(),p.getWorld(),p.getId());}finally{synthetic=false;ms.pop();}}
        ms.pop();
    }
}
