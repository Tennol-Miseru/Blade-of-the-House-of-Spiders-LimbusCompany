package com.miseru.starblades.client;

import com.miseru.starblades.BranchChoreography;
import com.miseru.starblades.BladePackets;
import com.miseru.starblades.DimensionalCameraPolicy;
import com.miseru.starblades.DimensionalCutTimeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Random orbit camera for the V-key Furioso sequence.
 * Each server-authored attack phase chooses one orbit angle and hard-cuts to it.
 * The selected angle remains fixed until the next attack phase; camera movement never moves the actor.
 */
public final class TianshaCinematicCamera {
    private record Framing(double right,double forward,double height,double focusHeight) {}
    public record Shot(Vec3d position,float yaw,float pitch) {}

    private static long startTick=Long.MIN_VALUE;
    private static int ownerId=-1;
    private static ClientWorld startWorld;
    private static boolean dimensionalCut;
    private static float orbitYaw,orbitHeight;
    public static void orbitCut(double dx,double dy){
        orbitYaw+=dx*.15f;
        orbitHeight=MathHelper.clamp(orbitHeight+(float)dy*.013f,-1.5f,4f);
    }
    private static int lastShotPhase=Integer.MIN_VALUE;
    private static Framing selectedShot;
    private record Scene(int owner,long startTick,int preludeTicks,ClientWorld world){}
    private static Scene scene;
    private static long lastActorId=-1;
    private static int lastActorStage=-1;
    private static Framing actorFraming;
    private static GhostRenderer.ActorFrame focused;
    private static long focusTick;
    static GhostRenderer.ActorFrame focusedFrame(BladePackets.DimensionalEcho packet){
        return focused!=null && focused.packet()==packet && scene!=null
                && scene.world().getTime()==focusTick ? focused : null;
    }

    public static void receiveScene(BladePackets.DimensionalScene packet){
        var client=MinecraftClient.getInstance();
        if(client.player==null||client.world==null||client.player.getId()!=packet.owner())return;
        if(packet.cancelled()){
            if(scene!=null&&scene.startTick()==packet.startTick())stop();
            return;
        }
        if(client.world.getTime()-packet.startTick()>=DimensionalCutTimeline.totalDuration(packet.preludeTicks()))return;
        stop();
        scene=new Scene(packet.owner(),packet.startTick(),packet.preludeTicks(),client.world);
    }

    private TianshaCinematicCamera() {}

    public static void start(int id,long serverTick){
        MinecraftClient client=MinecraftClient.getInstance();
        if(client.player==null||client.world==null||client.player.getId()!=id)return;
        ownerId=id;startTick=serverTick;startWorld=client.world;dimensionalCut=false;
        lastShotPhase=Integer.MIN_VALUE;selectedShot=null;
    }
    public static void startDimensionalCut(int id,long serverTick){
        MinecraftClient client=MinecraftClient.getInstance();
        if(client.player==null||client.world==null||client.player.getId()!=id)return;
        orbitYaw=orbitHeight=0;
        ownerId=id;startTick=serverTick;startWorld=client.world;dimensionalCut=true;
        lastShotPhase=Integer.MIN_VALUE;selectedShot=null;
    }
    public static void stop(){
        focused=null;scene=null;lastActorId=-1;lastActorStage=-1;actorFraming=null;
        stopAction();
    }
    public static void stopAction(){
        startTick=Long.MIN_VALUE;ownerId=-1;startWorld=null;dimensionalCut=false;
        lastShotPhase=Integer.MIN_VALUE;selectedShot=null;
    }
    public static boolean active(){return sample(0)!=null;}

    /** Pick one random point on an orbit for this attack. It remains fixed until the next phase packet. */
    private static Framing randomOrbitShot(){
        double angle=java.util.concurrent.ThreadLocalRandom.current().nextDouble(0.0,Math.PI*2.0);
        double radius=java.util.concurrent.ThreadLocalRandom.current().nextDouble(2.8,4.2);
        double height=java.util.concurrent.ThreadLocalRandom.current().nextDouble(1.35,2.25);
        double focus=java.util.concurrent.ThreadLocalRandom.current().nextDouble(1.02,1.22);
        return new Framing(Math.cos(angle)*radius,Math.sin(angle)*radius,height,focus);
    }

    public static Shot sample(float tickDelta){
        MinecraftClient client=MinecraftClient.getInstance();
        ClientPlayerEntity player=client.player;
        ClientWorld world=client.world;
        if(scene!=null){
            if(player==null||world!=scene.world()||player.getId()!=scene.owner()||!player.isAlive()){
                stop();return null;
            }
            double age=world.getTime()-scene.startTick()+tickDelta;
            if(age>=DimensionalCutTimeline.totalDuration(scene.preludeTicks())){stop();return null;}
            if(age<0)return null;
            if(age<scene.preludeTicks())return preludeShot(player,world,tickDelta,age);
            return dimensionalShot(player,world,tickDelta,age-scene.preludeTicks());
        }
        if(startTick==Long.MIN_VALUE||player==null||world==null||world!=startWorld
                ||player.getId()!=ownerId||!player.isAlive()){
            stop();return null;
        }
        double age=world.getTime()-startTick+tickDelta;
        double duration=dimensionalCut?DimensionalCutTimeline.END:BranchChoreography.POSE_END;
        if(age<0||age>=duration){stop();return null;}
        if(dimensionalCut)return dimensionalShot(player,world,tickDelta,age);

        int phase=BladeAnimations.currentPhase(ownerId);
        if(phase<0||phase>9){stop();return null;}
        // Hard cut exactly once when the server advances to a new attack phase.
        if(phase!=lastShotPhase||selectedShot==null){
            lastShotPhase=phase;
            selectedShot=randomOrbitShot();
        }
        Framing shot=selectedShot;
        Vec3d base=player.getLerpedPos(MathHelper.clamp(tickDelta,0.0f,1.0f));
        float actorYaw=player.getYaw(MathHelper.clamp(tickDelta,0.0f,1.0f));
        double radians=Math.toRadians(actorYaw);
        Vec3d forward=new Vec3d(-Math.sin(radians),0,Math.cos(radians));
        Vec3d right=new Vec3d(Math.cos(radians),0,Math.sin(radians));
        Vec3d focus=base.add(0,shot.focusHeight(),0);
        Vec3d position=base.add(right.multiply(shot.right())).add(forward.multiply(shot.forward()))
                .add(0,shot.height(),0);

        var hit=world.raycast(new RaycastContext(focus,position,
                RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,player));
        if(hit.getType()==HitResult.Type.BLOCK){
            Vec3d towardCamera=position.subtract(focus);
            if(towardCamera.lengthSquared()>1.0e-6)
                position=hit.getPos().subtract(towardCamera.normalize().multiply(.18));
        }
        Vec3d look=focus.subtract(position);
        double horizontal=Math.sqrt(look.x*look.x+look.z*look.z);
        float cameraYaw=(float)Math.toDegrees(Math.atan2(-look.x,look.z));
        float cameraPitch=(float)-Math.toDegrees(Math.atan2(look.y,horizontal));
        return new Shot(position,cameraYaw,cameraPitch);
    }
    private static Shot preludeShot(ClientPlayerEntity player,ClientWorld world,float tickDelta,double age){
        focused=null;
        var actors=GhostRenderer.sceneActors(scene.owner(),scene.startTick(),tickDelta);
        int mask=0;
        for(var actor:actors)mask|=1<<actor.packet().branchId();
        int branch=DimensionalCameraPolicy.choose(age,mask);
        for(var actor:actors){
            if(actor.packet().branchId()!=branch)continue;
            // Render the same stage and landing that this shot was composed for.
            focused=actor;
            focusTick=world.getTime();
            // Hard cut on actor changes and each Furioso blink. All other motion follows
            // the moving actor in its own camera basis, independent of the real player.
            if(lastActorId!=actor.packet().eventId()||lastActorStage!=actor.stage()||actorFraming==null){
                lastActorId=actor.packet().eventId();lastActorStage=actor.stage();
                if(branch==1){
                    // Alternate flanks so successive shots cannot collapse to the same silhouette.
                    var orbit=randomOrbitShot();
                    double side=(actor.stage()&1)==0?1:-1;
                    actorFraming=new Framing(side*Math.max(2.45,Math.abs(orbit.right())),
                            orbit.forward()*.55,orbit.height(),orbit.focusHeight());
                }else actorFraming=new Framing(3.1,-3.3,1.8,1.05);
            }
            Framing shot=actorFraming;
            double yaw=Math.toRadians(actor.yaw());
            Vec3d forward=new Vec3d(-Math.sin(yaw),0,Math.cos(yaw));
            Vec3d right=new Vec3d(Math.cos(yaw),0,Math.sin(yaw));
            Vec3d focus=actor.position().add(0,shot.focusHeight(),0);
            Vec3d position=actor.position().add(right.multiply(shot.right())).add(forward.multiply(shot.forward())).add(0,shot.height(),0);
            return lookAt(player,world,focus,position);
        }
        // Last four ticks / no visible actor: return to the original player's opening frame.
        return dimensionalShot(player,world,tickDelta,0);
    }

    private static Shot lookAt(ClientPlayerEntity player,ClientWorld world,Vec3d focus,Vec3d position){
        var hit=world.raycast(new RaycastContext(focus,position,
                RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,player));
        if(hit.getType()==HitResult.Type.BLOCK){
            Vec3d towardCamera=position.subtract(focus);
            if(towardCamera.lengthSquared()>1.0e-6)
                position=hit.getPos().subtract(towardCamera.normalize().multiply(.18));
        }
        Vec3d look=focus.subtract(position);
        double horizontal=Math.sqrt(look.x*look.x+look.z*look.z);
        return new Shot(position,(float)Math.toDegrees(Math.atan2(-look.x,look.z)),
                (float)-Math.toDegrees(Math.atan2(look.y,horizontal)));
    }

    private static double smooth(double value){
        double t=MathHelper.clamp(value,0.0,1.0);
        return t*t*(3.0-2.0*t);
    }

    private static Shot dimensionalShot(ClientPlayerEntity player,ClientWorld world,float tickDelta,double age){
        double dashBlend=smooth(age/DimensionalCutTimeline.DASH);
        double sheathBlend=smooth((age-DimensionalCutTimeline.SHEATH_START)
                /(DimensionalCutTimeline.SHEATH_COMPLETE-DimensionalCutTimeline.SHEATH_START));
        double recovery=smooth((age-DimensionalCutTimeline.SHEATH_COMPLETE)
                /(DimensionalCutTimeline.END-DimensionalCutTimeline.SHEATH_COMPLETE));
        double side=2.35+1.9*dashBlend-.85*sheathBlend;
        double back=-3.3+2.1*dashBlend+2.8*sheathBlend-1.4*recovery;
        double height=1.5+orbitHeight-.18*dashBlend+.35*sheathBlend;
        double yaw=Math.toRadians(orbitYaw+player.getYaw(MathHelper.clamp(tickDelta,0.0f,1.0f)));
        Vec3d forward=new Vec3d(-Math.sin(yaw),0,Math.cos(yaw));
        Vec3d right=new Vec3d(Math.cos(yaw),0,Math.sin(yaw));
        Vec3d base=player.getLerpedPos(tickDelta);
        Vec3d focus=base.add(0,1.02,0);
        Vec3d position=base.add(right.multiply(side)).add(forward.multiply(back)).add(0,height,0);
        var hit=world.raycast(new RaycastContext(focus,position,
                RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,player));
        if(hit.getType()==HitResult.Type.BLOCK){
            Vec3d towardCamera=position.subtract(focus);
            if(towardCamera.lengthSquared()>1.0e-6)
                position=hit.getPos().subtract(towardCamera.normalize().multiply(.18));
        }
        Vec3d look=focus.subtract(position);
        double horizontal=Math.sqrt(look.x*look.x+look.z*look.z);
        float cameraYaw=(float)Math.toDegrees(Math.atan2(-look.x,look.z));
        float cameraPitch=(float)-Math.toDegrees(Math.atan2(look.y,horizontal));
        return new Shot(position,cameraYaw,cameraPitch);
    }
}
