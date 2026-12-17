package com.miseru.starblades;

import com.miseru.starblades.item.ModItems;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.util.hit.HitResult;
import org.joml.Vector3f;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Comparator;
import java.util.UUID;

public final class BladeCombat {
    private static final int MARK_TICKS=30*20;
    private BladeCombat() {}

    public static void useDihui(PlayerEntity player) {
        if (!(player.getWorld() instanceof ServerWorld world)) return;
        if(player instanceof net.minecraft.server.network.ServerPlayerEntity p && (BladeSkills.busy(p)))return;
        long now = world.getTime();
        if (!(player instanceof net.minecraft.server.network.ServerPlayerEntity caster)) return;
        UUID pending=BladePlayerState.getPending(player);
        if(pending!=null && now>BladePlayerState.getPendingUntil(player)){
            BladePlayerState.clearPending(player);
            pending=null;
        }
        boolean marking=player.isSneaking() && pending==null;
        LivingEntity target=marking ? findDihuiLookTarget(player,world,18) :
                pending!=null && world.getEntity(pending) instanceof LivingEntity marked && marked.isAlive() ? marked : null;
        if(!marking || target==null){
            if(!marking && target!=null && target.getUuid().equals(pending)){
                if(BladeSkills.dihuiDash(caster,target)) BladePlayerState.clearPending(player);
            } else {
                if(pending!=null){
                    BladePlayerState.clearPending(player);
                    BladePackets.ghost(caster,player.getPos(),player.getYaw(),0);
                }
                BladeSkills.freeThrust(caster);
            }
            return;
        }
        BladePlayerState.setPending(player, target.getUuid(), now + MARK_TICKS);
        if(player instanceof net.minecraft.server.network.ServerPlayerEntity sp) {
            Vec3d dir=target.getPos().subtract(player.getPos()).multiply(1,0,1).normalize();
            float yaw=dir.lengthSquared()<.001?player.getYaw():(float)Math.toDegrees(Math.atan2(-dir.x,dir.z));
            BladePlayerState.setMarkYaw(player,yaw);
            Vec3d offset=BladeSkills.markOffset(yaw,target);
            BladePackets.ghost(sp,target.getPos().add(offset),yaw+180,MARK_TICKS,target.getId(),offset);
        }
        Vec3d p = target.getBoundingBox().getCenter();
        world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z,
                32, 0.45, 0.65, 0.45, 0.01);
        world.spawnParticles(ParticleTypes.END_ROD, p.x, p.y + 0.7, p.z,
                12, 0.25, 0.5, 0.25, 0.015);
        BladeSounds.play(caster,p,"dihui_ring",.65f);
        player.sendMessage(Text.literal("§b残像已留置。再次右键发动必然杀。"), true);
    }

    /**
     * Di Hui's lock-on uses the actual 3D view ray against expanded entity hitboxes.
     * Testing only the entity center made targets on nearby elevations fail even
     * when the crosshair was visibly on their body.
     */
    public static LivingEntity findDihuiLookTarget(PlayerEntity player, ServerWorld world, double range) {
        Vec3d start = player.getEyePos();
        Vec3d direction = player.getRotationVec(1.0F).normalize();
        Vec3d end = start.add(direction.multiply(range));
        Box scan = player.getBoundingBox().stretch(direction.multiply(range)).expand(3.0, 4.0, 3.0);
        LivingEntity best = null;
        double bestDistance = Double.POSITIVE_INFINITY;

        for (Entity entity : world.getOtherEntities(player, scan,
                e -> e instanceof LivingEntity living && living.isAlive() && !living.isSpectator())) {
            if (!(entity instanceof LivingEntity target)) continue;
            var intersection = target.getBoundingBox().expand(0.45, 0.65, 0.45).raycast(start, end);
            if (intersection.isEmpty()) continue;

            Vec3d point = intersection.get();
            HitResult obstruction = world.raycast(new net.minecraft.world.RaycastContext(
                    start, point,
                    net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                    net.minecraft.world.RaycastContext.FluidHandling.NONE, player));
            if (obstruction.getType() != HitResult.Type.MISS) continue;

            double distance = start.squaredDistanceTo(point);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = target;
            }
        }
        return best;
    }

    public static LivingEntity findLookTarget(PlayerEntity player, ServerWorld world, double range) {
        Vec3d start = player.getEyePos();
        Vec3d direction = player.getRotationVec(1.0F).normalize();
        Box scan = player.getBoundingBox().stretch(direction.multiply(range)).expand(2.4, 1.8, 2.4);
        return world.getOtherEntities(player, scan, e -> e instanceof LivingEntity living && living.isAlive())
                .stream()
                .map(e -> (LivingEntity)e)
                .filter(e -> {
                    Vec3d center=e.getBoundingBox().getCenter();
                    Vec3d offset=center.subtract(start);
                    double along=offset.dotProduct(direction);
                    if(along<0||along>range)return false;
                    Vec3d closest=start.add(direction.multiply(along));
                    if(center.squaredDistanceTo(closest)>4.8)return false;
                    return world.raycast(new net.minecraft.world.RaycastContext(start,center,
                            net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                            net.minecraft.world.RaycastContext.FluidHandling.NONE,player)).getType()==net.minecraft.util.hit.HitResult.Type.MISS;
                })
                .min(Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().squaredDistanceTo(start)))
                .orElse(null);
    }

}
