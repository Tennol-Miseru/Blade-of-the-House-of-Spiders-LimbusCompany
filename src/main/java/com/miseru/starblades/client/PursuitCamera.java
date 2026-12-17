package com.miseru.starblades.client;

import com.miseru.starblades.BladePackets;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public final class PursuitCamera {
    private static BladePackets.Ghost launch;
    private static long start;
    private static float yaw,pitch;
    private static TianshaCinematicCamera.Shot sideShot;

    private PursuitCamera(){}
    static void start(BladePackets.Ghost echo,long tick){
        launch=echo;
        start=tick;
        sideShot=null;
        yaw=echo.yaw()+25;
        pitch=12;
    }
    public static void orbit(double dx,double dy){
        var world=MinecraftClient.getInstance().world;
        if(world==null || launch==null || world.getTime()-start<launch.lifetime())return;
        yaw+=(float)(dx*.15);
        pitch=MathHelper.clamp(pitch+(float)(dy*.15),-80,80);
    }
    public static TianshaCinematicCamera.Shot sample(float delta){
        var client=MinecraftClient.getInstance();
        if(launch==null || client.player==null || !BladeAnimations.pursuitLocked())return null;
        double age=client.world.getTime()-start+delta;
        Vec3d pivot=client.player.getLerpedPos(delta);
        if(age<launch.lifetime()){
            if(sideShot==null){
                Vec3d path=new Vec3d(launch.dx(),launch.dy(),launch.dz());
                Vec3d center=new Vec3d(launch.x(),launch.y(),launch.z()).add(path.multiply(.5)).add(0,1,0);
                double distance=Math.max(5.5,path.length()*.98);
                double best=-1;
                for(int side:new int[]{1,-1}){
                    for(float elevation:new float[]{12,32,55}){
                        float angle=launch.yaw()+90*side;
                        Vec3d dir=Vec3d.fromPolar(elevation,angle).negate();
                        var hit=client.world.raycast(new RaycastContext(center,center.add(dir.multiply(distance)),
                                RaycastContext.ShapeType.VISUAL,RaycastContext.FluidHandling.NONE,client.player));
                        double gap=center.distanceTo(hit.getPos());
                        double score=gap-elevation*.012;
                        if(score>best){
                            best=score;
                            sideShot=new TianshaCinematicCamera.Shot(center.add(dir.multiply(Math.max(0,gap-.15))),angle,elevation);
                        }
                    }
                }
            }
            return sideShot;
        }
        pivot=pivot.add(0,client.player.getStandingEyeHeight()*.85,0);
        Vec3d offset=Vec3d.fromPolar(pitch,yaw).multiply(-3.6);
        var hit=client.world.raycast(new RaycastContext(pivot,pivot.add(offset),RaycastContext.ShapeType.VISUAL,RaycastContext.FluidHandling.NONE,client.player));
        Vec3d position=pivot.add(offset.normalize().multiply(Math.max(0,pivot.distanceTo(hit.getPos())-.12)));
        return new TianshaCinematicCamera.Shot(position,yaw,pitch);
    }
}
