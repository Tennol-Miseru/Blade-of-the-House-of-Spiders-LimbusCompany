package com.miseru.starblades;

import com.miseru.starblades.item.ModItems;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;
import java.util.HashSet;
import net.minecraft.block.Block;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;

public final class TianshaSweep {
    private TianshaSweep(){}
    public static Vec3d side(Vec3d forward,double tilt){
        Vec3d right=new Vec3d(forward.z,0,-forward.x).normalize();
        return right.multiply(Math.cos(tilt)).add(forward.crossProduct(right).multiply(Math.sin(tilt)));
    }
    static void cut(ServerPlayerEntity p,Vec3d center,Vec3d forward,double tilt,boolean first){
        if(!p.getAbilities().allowModifyWorld || p.isSpectator() || !p.isAlive() ||
           !p.getMainHandStack().isOf(ModItems.TIAN_SHA_STAR_BLADE))return;
        var w=p.getServerWorld();
        var start=p.getEyePos();
        boolean down=p.getPitch()>=72;
        if(down&&!first)return;
        Vec3d lateral=side(forward,tilt);
        var visited=new HashSet<BlockPos>();
        int erased=0;
        // Follow the swept blade from its root to its curved tip. A veto stops that ray.
        for(int i=0;i<=(down?0:40);i++){
            double angle=1.52*((i+1)/2)/20*(i%2==0?1:-1);
            Vec3d end=down?start.add(p.getRotationVec(1).multiply(2.9)):
                center.add(forward.multiply(.8+2.1*Math.cos(angle))).add(lateral.multiply(2.1*Math.sin(angle)));
            var ray=new RaycastContext(down?start:center,end,RaycastContext.ShapeType.OUTLINE,RaycastContext.FluidHandling.NONE,p);
            for(int layer=0;layer<(down?1:7);layer++){
                var hit=w.raycast(ray);
                if(hit.getType()!=HitResult.Type.BLOCK)break;
                var pos=hit.getBlockPos();
                if(!visited.add(pos))break;
                if(!down && pos.getY()<p.getY() &&
                    (p.getPitch()<32 || p.getBoundingBox().expand(.45,2,.45).intersects(new Box(pos))))break;
                var state=w.getBlockState(pos);
                if(state.isAir() || state.hasBlockEntity() || state.getHardness(w,pos)<0 ||
                    !w.getWorldBorder().contains(pos)||!w.canPlayerModifyAt(p,pos) ||
                    p.isBlockBreakingRestricted(w,pos,p.interactionManager.getGameMode()))break;
                if(!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(w,p,pos,state,null)){
                    PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(w,p,pos,state,null);
                    break;
                }
                if(w.getBlockState(pos)!=state || !p.getMainHandStack().isOf(ModItems.TIAN_SHA_STAR_BLADE))break;
                // No break event 2001, mining loot, tool callbacks or XP. Keep water in waterlogged cells.
                var replacement=state.getFluidState().getBlockState();
                if(replacement==state || !w.setBlockState(pos,replacement,Block.NOTIFY_ALL|Block.SKIP_DROPS))break;
                BladePackets.trail(w,13,Vec3d.ofCenter(pos),Vec3d.ZERO,1,0,Block.getRawIdFromState(state));
                PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(w,p,pos,state,null);
                if(++erased>=24)return;
            }
        }
    }
}
