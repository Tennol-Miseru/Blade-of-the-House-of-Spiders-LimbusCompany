package com.miseru.starblades;

import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import java.util.*;

public final class Awakening extends Item {
    public static final int FIRST=176, SECOND=231, FINAL=358, END=390, CORROSION_END=585, HOLD=20, COOLDOWN=240, LIMIT=12;
    private static final String DEBT="starblades:awakening=";
    private static final Map<UUID,Cast> active=new HashMap<>();
    private record Cast(ServerPlayerEntity owner,ServerWorld world,Vec3d origin,long start,List<LivingEntity> victims,Set<UUID> struck,Map<UUID,Vec3d> pins,boolean corrosion,boolean payHunger){}
    public record Charge(int amount) implements CustomPayload {
        public static final Id<Charge> ID=new Id<>(Identifier.of("starblades","ego_charge"));
        static final PacketCodec<RegistryByteBuf,Charge> CODEC=PacketCodec.tuple(net.minecraft.network.codec.PacketCodecs.VAR_INT,Charge::amount,Charge::new);
        public Id<Charge> getId(){return ID;}
    }
    private static void sync(ServerPlayerEntity p){
        if(ServerPlayNetworking.canSend(p,Charge.ID))ServerPlayNetworking.send(p,new Charge(999-(int)Math.ceil(debt(p))));
    }
    public Awakening(){super(new Item.Settings().maxCount(1).rarity(Rarity.EPIC));}
    public record Scene(long start,int[] ids,boolean corrosion) implements CustomPayload{
        public static final Id<Scene> ID=new Id<>(Identifier.of("starblades","awakening"));
        public static final PacketCodec<RegistryByteBuf,Scene> CODEC=new PacketCodec<>(){
            public Scene decode(RegistryByteBuf b){return new Scene(b.readLong(),b.readIntArray(LIMIT),b.readBoolean());}
            public void encode(RegistryByteBuf b,Scene s){b.writeLong(s.start);b.writeIntArray(s.ids);b.writeBoolean(s.corrosion);}
        };
        public Id<Scene> getId(){return ID;}
    }
    public static boolean casting(Entity e){return active.containsKey(e.getUuid());}
    public static boolean bound(Entity e){
        if(!(e instanceof LivingEntity)||active.isEmpty())return false;
        for(Cast c:active.values())if(c.victims.contains(e)&&e.isAlive()&&e.getWorld()==c.world)return true;
        return false;
    }
    private static double debt(ServerPlayerEntity p){
        for(String s:p.getCommandTags())if(s.startsWith(DEBT))
            try{return Double.parseDouble(s.substring(DEBT.length()));}catch(NumberFormatException ignored){}
        return 0;
    }
    private static boolean save(ServerPlayerEntity p,double amount){
        for(String s:List.copyOf(p.getCommandTags()))if(s.startsWith(DEBT))p.removeCommandTag(s);
        boolean ok=amount<=0||p.addCommandTag(DEBT+amount);
        sync(p);return ok;
    }
    public static void credit(ServerPlayerEntity p,double loss){
        if(casting(p)||!(loss>0)||!Double.isFinite(loss))return;
        double left=debt(p);
        if(left<=0)return;
        save(p,left-loss);
        if(left<=loss)p.sendMessage(Text.literal("§6三千大世界 §f· 觉醒已就绪"),true);
    }
    public static boolean critical(PlayerEntity p){
        return p.getHealth()<p.getMaxHealth()*.30f || (!p.isCreative() && p.getHungerManager().getFoodLevel()<6);
    }
    @Override public int getMaxUseTime(ItemStack stack,LivingEntity user){return HOLD;}
    @Override public ItemStack finishUsing(ItemStack stack,World world,LivingEntity user){
        if(user instanceof ServerPlayerEntity p && debt(p)>0)
            cast(world,p,p.getActiveHand(),true);
        return stack;
    }
    @Override public TypedActionResult<ItemStack> use(World w,PlayerEntity user,Hand hand){
        var stack=user.getStackInHand(hand);
        if(user.getItemCooldownManager().isCoolingDown(this)||casting(user)||bound(user))return TypedActionResult.fail(stack);
        boolean charging=user instanceof ServerPlayerEntity p?debt(p)>0:clientDebt;
        if(!critical(user)&&charging){
            user.setCurrentHand(hand);
            return TypedActionResult.consume(stack);
        }
        return cast(w,user,hand,false);
    }
    public static boolean clientDebt;
    private TypedActionResult<ItemStack> cast(World w,PlayerEntity user,Hand hand,boolean forced){
        var stack=user.getStackInHand(hand);
        if(!(user instanceof ServerPlayerEntity p))return TypedActionResult.success(stack,true);
        if(bound(p)||p.isSpectator()||p.hasVehicle()||BladeSkills.busy(p)||IaidoCombat.busy(p)||!ServerPlayNetworking.canSend(p,Scene.ID))return TypedActionResult.fail(stack);
        if(casting(p)||p.getItemCooldownManager().isCoolingDown(this)||!stack.isOf(this))return TypedActionResult.fail(stack);
        boolean corrosion=forced||critical(p);
        boolean all=corrosion||p.isSneaking();
        var list=w.getEntitiesByClass(LivingEntity.class,p.getBoundingBox().expand(24),e->
            e!=p && !casting(e) && (all || e instanceof Monster && !e.isTeammate(p))
            && (e instanceof MobEntity || e instanceof PlayerEntity || e instanceof Monster)
            && (!(e instanceof PlayerEntity other)||p.getServerWorld().getServer().isPvpEnabled()&&!other.isCreative()&&!other.isSpectator()&&p.shouldDamagePlayer(other))
            && e.isAlive() && e.isAttackable() && !e.isInvulnerable()
            && !bound(e) && p.squaredDistanceTo(e)<=576 && !e.hasVehicle());
        list.sort(Comparator.comparingDouble(e->p.squaredDistanceTo(e)));
        if(list.isEmpty()){
            p.sendMessage(Text.literal("§7领域内没有可选目标"),true);
            return TypedActionResult.fail(stack);
        }
        if(!corrosion&&!save(p,999))return TypedActionResult.fail(stack);
        var cast=new Cast(p,p.getServerWorld(),p.getPos(),w.getTime(),new ArrayList<>(all?list:list.subList(0,Math.min(LIMIT,list.size()))),new HashSet<>(),new HashMap<>(),corrosion,forced&&!p.isCreative());
        active.put(p.getUuid(),cast);
        ServerPlayNetworking.send(p,new Scene(cast.start,cast.victims.stream().limit(LIMIT).mapToInt(Entity::getId).toArray(),corrosion));
        return TypedActionResult.success(stack,false);
    }
    public static void init(){
        PayloadTypeRegistry.playS2C().register(Charge.ID,Charge.CODEC);
        ServerPlayConnectionEvents.JOIN.register((h,s,server)->sync(h.player));
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register((old,p,alive)->sync(p));
        PayloadTypeRegistry.playS2C().register(Scene.ID,Scene.CODEC);
        ServerLifecycleEvents.SERVER_STOPPED.register(s->active.clear());
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e,src,n)->!casting(e)||src.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for(var it=active.values().iterator();it.hasNext();){
                Cast c=it.next();var p=c.owner;long age=c.world.getTime()-c.start;
                int end=c.corrosion?CORROSION_END:END;
                if(p.isRemoved()||!p.isAlive()||p.getWorld()!=c.world||p.isSpectator()||age>=end||p.squaredDistanceTo(c.origin)>16){
                    it.remove();
                    if(c.corrosion && !p.isRemoved() && p.isAlive()){
                        p.getItemCooldownManager().set(com.miseru.starblades.item.ModItems.EGO,COOLDOWN);
                        if(c.payHunger && !p.isCreative() && age>=end){
                            var food=p.getHungerManager();
                            food.setFoodLevel(Math.max(0,food.getFoodLevel()-10));
                            food.setSaturationLevel(Math.min(food.getSaturationLevel(),food.getFoodLevel()));
                        }
                    }
                    if(age>=end && p.isAlive() && p.getWorld()==c.world)
                        for(var e:c.victims)if(e.isAlive()&&e.getWorld()==c.world&&c.struck.contains(e.getUuid())){
                            Vec3d dir=e.getPos().subtract(c.origin).multiply(1,0,1);
                            if(dir.lengthSquared()<.001)dir=Vec3d.fromPolar(0,p.getYaw());
                            e.setVelocity(dir.normalize().multiply(1.25).add(0,.46,0));
                            e.velocityModified=true;
                        }
                    if(!p.isRemoved()&&ServerPlayNetworking.canSend(p,Scene.ID))ServerPlayNetworking.send(p,new Scene(-1,new int[0],false));
                    continue;
                }
                p.setVelocity(Vec3d.ZERO);p.velocityModified=true;p.fallDistance=0;
                if(p.squaredDistanceTo(c.origin)>.01)p.requestTeleport(c.origin.x,c.origin.y,c.origin.z);
                c.victims.removeIf(e->!e.isAlive()||e.isRemoved()||e.isSpectator()||e.getWorld()!=c.world||e.squaredDistanceTo(c.origin)>900);
                for(var mob:c.victims){
                    mob.setVelocity(Vec3d.ZERO);
                    if(mob instanceof ServerPlayerEntity other){
                        var pin=c.pins.computeIfAbsent(other.getUuid(),id->other.getPos());
                        if(other.squaredDistanceTo(pin)>.01)other.requestTeleport(pin.x,pin.y,pin.z);
                        other.velocityModified=true;other.fallDistance=0;
                    }
                    if(age%5==0)c.world.spawnParticles(net.minecraft.particle.ParticleTypes.CRIMSON_SPORE,mob.getX(),mob.getBodyY(.5),mob.getZ(),6,.45,.7,.45,0);
                    float hit=c.corrosion?(age==272?60:age==336?79:age==552?114:0)
                        :(age==FIRST?60:age==SECOND?79:age==FINAL?114:0);
                    if(hit>0){
                        mob.timeUntilRegen=0;
                        if(mob.damage(new com.miseru.starblades.data.SpiderNestDamageConfig.StarBladeHit(p),hit))c.struck.add(mob.getUuid());
                        BladePackets.trail(c.world,0,mob.getBoundingBox().getCenter(),p.getRotationVec(1),3,age==(c.corrosion?336:SECOND)?-.7f:.4f,0);
                    }
                }
            }
        });
    }
}
