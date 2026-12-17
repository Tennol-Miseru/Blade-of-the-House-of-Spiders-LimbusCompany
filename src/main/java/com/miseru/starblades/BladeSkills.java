package com.miseru.starblades;

import com.miseru.starblades.item.ModItems;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.Hand;
import net.minecraft.util.math.*;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.HitResult;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;
import net.minecraft.block.Blocks;
import net.minecraft.block.Block;
import org.joml.Vector3f;
import java.util.*;

/** Server-authoritative combat timeline. No delayed task survives logout, death or dimension changes. */
public final class BladeSkills {
    private static final Identifier SPEED=Identifier.of("starblades","accelerate");
    private static final Identifier INHERITANCE_DAMAGE=Identifier.of("starblades","inheritance_damage");
    private static final DustParticleEffect BLUE=new DustParticleEffect(new Vector3f(.40f,.31f,1f),.95f);
    private static final DustParticleEffect CORE=new DustParticleEffect(new Vector3f(.78f,.70f,1f),.6f);
    private static final DustParticleEffect WHITE=new DustParticleEffect(new Vector3f(.96f,.98f,1f),.95f);
    private static final DustParticleEffect WHITE_CORE=new DustParticleEffect(new Vector3f(1f,1f,1f),.62f);
    private static final Map<UUID,Long> NEXT=new HashMap<>();
    private static final Map<UUID,Long> UNPREDICTABLE_NEXT=new HashMap<>();
    private static final Map<UUID,Long> SPACE_NEXT=new HashMap<>();

    private record PendingPursuit(ServerPlayerEntity owner,RegistryKey<World> dimension,UUID target,int slot,net.minecraft.item.ItemStack stack,Hand hand,long start,Vec3d origin,Vec3d end,boolean left,Vec3d anchor){}
    private record DashResult(Vec3d from,Vec3d to,Vec3d direction,float yaw,List<Vec3d> path) {}
    private static final Map<UUID,PendingPursuit> PURSUITS=new HashMap<>();
    private static final Map<UUID,Long> ERASE_NEXT=new HashMap<>();
    private static final Map<UUID,Long> AIR_NEXT=new HashMap<>();
    private record BusyState(RegistryKey<World> dimension,long until) {}
    private static final Map<UUID,BusyState> ACTIVE_SKILLS=new HashMap<>();
    private record BranchSession(ServerPlayerEntity player, RegistryKey<World> dimension,int selectedSlot,BladeStance.Role role,long until) {}
    private static final Map<UUID,BranchSession> BRANCH_SESSIONS=new HashMap<>();
    private static final List<Step> QUEUE=new ArrayList<>();
    // Movement is keyed per actor and expires before the existing contact marker.
    private static final Map<UUID,BranchTravel> BRANCH_TRAVEL=new HashMap<>();
    private static final Map<UUID,BranchOrbit> BRANCH_ORBITS=new HashMap<>();
    private record BranchStage(UUID target) {}
    private static final Map<UUID,Map<Integer,BranchStage>> BRANCH_STAGES=new HashMap<>();
    private static final class ReunionJump {
        final RegistryKey<World> dimension;
        final UUID target;
        final long startTick;
        Vec3d forward;
        boolean slammed;
        ReunionJump(RegistryKey<World> dimension,UUID target,Vec3d forward,long startTick){
            this.dimension=dimension;this.target=target;this.forward=forward;this.startTick=startTick;
        }
    }
    private static final Map<UUID,ReunionJump> REUNION_JUMPS=new HashMap<>();
    private record CheatingTravel(RegistryKey<World> dimension,UUID target,Vec3d start,Vec3d end,long startTick,float yaw) {}
    private static final Map<UUID,CheatingTravel> CHEATING_TRAVEL=new HashMap<>();
    private record HuntTravel(RegistryKey<World> dimension,UUID target,Vec3d direction,long startTick,float yaw,List<Vec3d> path) {}
    private static final Map<UUID,HuntTravel> HUNT_TRAVEL=new HashMap<>();
    private record BranchOrbit(RegistryKey<World> dimension, UUID target, double angle, long endTick) {}
    private record BranchTravel(RegistryKey<World> dimension, UUID target, Vec3d start, Vec3d end,
                                long startTick, int slot, float startYaw) {}
    private static final List<Wave> WAVES=new ArrayList<>();
    private static final class Wave {
        final UUID owner; final RegistryKey<World> dimension; final Vec3d direction; final int form; final int replay; final long at; final long eventId; final Vec3d origin; final float yaw; final boolean left; final Set<UUID> hit=new HashSet<>();
        Vec3d pos; int age;
        Wave(ServerPlayerEntity p,Vec3d pos,Vec3d direction,int form,int replay){this.form=form;this.replay=replay;this.at=p.getServerWorld().getTime()+replay*3;this.eventId=IaidoCombat.nextEventId();this.origin=p.getPos();this.yaw=p.getYaw();this.left=BladeHandLayout.isPhysicalLeft(p,ModItems.DI_HUI_STAR_BLADE);this.owner=p.getUuid();this.dimension=p.getWorld().getRegistryKey();this.pos=pos;this.direction=direction;}
    }
    private static final ThreadLocal<Boolean> DIHUI=ThreadLocal.withInitial(()->false);
    private record Step(UUID owner,UUID target,RegistryKey<World> dimension,long at,int kind,int index,int stage,Vec3d anchor) {}
    private static final int FURIOSO=0,WAVE=1,DASH=2,POSE=5,SPACE_VISUAL=6,DASH_PREPARE=8,SWITCH_SOUND=9,HUNT_HIT=10;
    private static final int HUNT_DASH_TICKS=4,HUNT_HIT_TICK=4;
    private static final float HUNT_RADIUS=3.2f;
    private static final float FURIOSO_HIT_DAMAGE=3.5f, FURIOSO_FINISH_DAMAGE=14f;
    private static final float CHEATING_WAVE_DAMAGE=7f, CHEATING_DASH_DAMAGE=14f;
    private static final float REUNION_BASE_DAMAGE=14f, REUNION_MISSING_HEALTH_RATIO=.25f;
    private static final float DIHUI_PURSUIT_DAMAGE=10.5f, DIMENSIONAL_CUT_DAMAGE=28f;
    private static final double DIMENSIONAL_CUT_RADIUS=26.0;
    private static final Map<UUID,DimensionalSequence> DIMENSIONAL_CUTS=new HashMap<>();
    private record DimensionalVisual(int at,int actorIndex,Vec3d center,Vec3d direction,float radius,float tilt,
                                      int trailKind,int phase,String sound,float volume,float pitch) {}
    /** Server-side virtual fake-player actor; its plan drives both the client clone and authoritative contacts. */
    private record DimensionalEchoActor(DimensionalEchoPlan.Plan plan,int offset,Vec3d position,Vec3d targetCenter,
                                        Vec3d direction,float yaw,boolean left,long eventId,int targetEntityId,UUID targetUuid) {}
    private record DimensionalEchoHit(int at,int actorIndex,int branchId,int phase,float damage,float radius,float tilt,
                                       boolean dihui,boolean reunion) {}
    private static final class DimensionalSequence {
        final RegistryKey<World> dimension; final Vec3d origin,freezeCenter; Vec3d anchor, field;
        final Vec3d direction; final UUID target; final long startTick, seed;
        final int preludeTicks,ownerId;
        final float castYaw;
        final List<DimensionalEchoActor> echoes;
        final List<DimensionalVisual> visuals;
        final List<DimensionalEchoHit> hits;
        int nextVisual,nextHit;
        boolean poseStarted,released,lunged,dashStopped;
        Vec3d dashStart,dashEnd,dashDirection,cutCandidate; double passDistance;
        DimensionalSequence(ServerPlayerEntity p, LivingEntity locked, long seed,List<DimensionalEchoPlan.Plan> plans){
            dimension=p.getWorld().getRegistryKey();origin=p.getPos();anchor=origin;
            field=locked==null?origin:locked.getPos();freezeCenter=locked==null?origin:locked.getPos();
            target=locked==null?null:locked.getUuid();
            Vec3d aim=locked==null?horizontalLook(p):field.subtract(origin).multiply(1,0,1);
            direction=aim.lengthSquared()<1e-5?horizontalLook(p):aim.normalize();
            castYaw=p.getYaw();
            startTick=p.getServerWorld().getTime();this.seed=seed;ownerId=p.getId();
            preludeTicks=Math.max(14,DimensionalEchoPlan.preludeDuration(plans));
            echoes=buildDimensionalEchoActors(p,locked,seed,plans,direction,startTick);
            visuals=buildDimensionalEchoVisuals(echoes);
            hits=buildDimensionalEchoHits(p,echoes);
        }
    }
    private static float directionYaw(Vec3d d){return (float)(Math.toDegrees(Math.atan2(d.z,d.x))-90);}

    private static List<DimensionalEchoActor> buildDimensionalEchoActors(ServerPlayerEntity p,LivingEntity locked,long seed,
            List<DimensionalEchoPlan.Plan> plans,Vec3d forward,long startTick){
        List<DimensionalEchoActor> result=new ArrayList<>(plans.size());
        if(locked==null||plans.isEmpty())return result;
        Vec3d targetCenter=locked.getBoundingBox().getCenter();
        int actorOffset=0;
        for(int i=0;i<plans.size();i++){
            DimensionalEchoPlan.Plan plan=plans.get(i);
            Vec3d position=p.getPos();
            Vec3d aim=targetCenter.subtract(position).multiply(1,0,1);
            if(aim.lengthSquared()<1.0e-5)aim=forward;
            aim=aim.normalize();
            float echoYaw=directionYaw(aim);
            var blade=plan.tianshaBlade()?ModItems.TIAN_SHA_STAR_BLADE:ModItems.DI_HUI_STAR_BLADE;
            boolean left=plan.mode()==BladeMode.ACCELERATE?false:BladeHandLayout.isPhysicalLeft(p,blade);
            long eventId=(seed^(0x9E3779B97F4A7C15L*(i+1))^p.getUuid().getLeastSignificantBits())&Long.MAX_VALUE;
            if(eventId==0)eventId=i+1L;
            DimensionalEchoActor actor=new DimensionalEchoActor(plan,actorOffset,position,targetCenter,aim,echoYaw,left,
                    eventId,locked.getId(),locked.getUuid());
            result.add(actor);
            BladePackets.dimensionalEcho(p,eventId,plan.mode().ordinal(),locked.getId(),startTick,startTick+actorOffset,position,
                    echoYaw,left,locked.getPos(),locked.getWidth(),plan.phases(),plan.offsets(),DimensionalEchoPlan.preludeDuration(plans)-actorOffset);
            actorOffset+=plan.duration();
        }
        return result;
    }

    /** Each virtual player actor faces its own target; the server emits contacts on that actor's timeline. */
    private static List<DimensionalVisual> buildDimensionalEchoVisuals(List<DimensionalEchoActor> echoes){
        List<DimensionalVisual> result=new ArrayList<>();
        for(int actorIndex=0;actorIndex<echoes.size();actorIndex++){
            DimensionalEchoActor actor=echoes.get(actorIndex);
            var plan=actor.plan();int[] phases=plan.phases(),offsets=plan.offsets();
            Vec3d center=actor.targetCenter();
            Vec3d forward=actor.direction();
            switch(plan.mode()){
                case UNPREDICTABLE -> {
                    for(int i=0;i<8;i++){
                        int form=phases[i+1];
                        double swing=(i%2==0?.16:-.16)+(form-4.5)*.035;
                        result.add(new DimensionalVisual(actor.offset()+offsets[i+1]+BranchChoreography.CONTACT,
                                actorIndex,center,forward.rotateY((float)swing),2.2f,SwordDance.branchTilt(form),5,form,
                                "dihui_slash",.82f,1.0f+(i%3-1)*.035f));
                    }
                    int last=phases.length-1;
                    result.add(new DimensionalVisual(actor.offset()+offsets[last]+BranchChoreography.FINISH_CONTACT,
                            actorIndex,center,forward.rotateY(.04f),3.0f,1.45f,5,9,"branch_change",1.0f,.72f));
                }
                case CHEATING -> {
                    for(int i=0;i<3;i++){
                        int phase=phases[i];
                        Vec3d origin=DimensionalEchoPlan.waveOrigin(actor.position(),center,actor.yaw()).add(0,1,0);
                        Vec3d path=center.subtract(origin);
                        int flight=Math.min(3,Math.max(1,(int)Math.ceil(path.length()/2)));
                        Vec3d dir=path.normalize();
                        for(int frame=0;frame<flight;frame++){
                            Vec3d pos=origin.lerp(center,(double)frame/flight);
                            result.add(new DimensionalVisual(actor.offset()+offsets[i]+BranchChoreography.WAVE_CONTACT-flight+frame,
                                    -1,pos,dir,1.65f,phase==12?-1.15f:.28f,6,phase,null,0,1));
                        }
                        result.add(new DimensionalVisual(actor.offset()+offsets[i]+BranchChoreography.WAVE_CONTACT,
                                actorIndex,center,dir,1.65f,phase==12?-1.15f:.28f,5,phase,
                                "dihui_heavy",.86f,1.02f+i*.035f));
                    }
                    // Reproduce the complete locked branch: waves followed directly by the closing slash.
                    result.add(new DimensionalVisual(actor.offset()+offsets[3]+BranchChoreography.DASH_CONTACT,
                            actorIndex,center,forward,2.1f,.35f,2,14,"branch_wave",1.0f,.9f));
                }
                case ACCELERATE -> result.add(new DimensionalVisual(actor.offset()+offsets[0]+HUNT_HIT_TICK,
                        actorIndex,center,forward,3.2f,1.0f,5,SwordDance.HUNT_DOWNSLASH,
                        "branch_hunt",.96f,.88f));
                case REUNION -> result.add(new DimensionalVisual(actor.offset()+offsets[0]+10,
                        actorIndex,center.add(forward.multiply(.35)),forward,2.6f,1.1f,5,37,"branch_reunion",.95f,.82f));
                case BASE -> { }
            }
        }
        result.sort(Comparator.comparingInt(DimensionalVisual::at));
        return result;
    }

    /** Every hit belongs to one virtual actor and is resolved against that actor's locked target UUID. */
    private static List<DimensionalEchoHit> buildDimensionalEchoHits(ServerPlayerEntity p,List<DimensionalEchoActor> echoes){
        List<DimensionalEchoHit> result=new ArrayList<>();
        float huntDamage=14f;
        for(int actorIndex=0;actorIndex<echoes.size();actorIndex++){
            DimensionalEchoActor actor=echoes.get(actorIndex);
            var plan=actor.plan();int[] phases=plan.phases(),offsets=plan.offsets();
            switch(plan.mode()){
                case UNPREDICTABLE -> {
                    for(int i=0;i<8;i++){
                        int phase=phases[i+1];
                        result.add(new DimensionalEchoHit(actor.offset()+offsets[i+1]+BranchChoreography.CONTACT,
                                actorIndex,plan.mode().ordinal(),phase,FURIOSO_HIT_DAMAGE,2.2f,SwordDance.branchTilt(phase),true,false));
                    }
                    int last=phases.length-1;
                    result.add(new DimensionalEchoHit(actor.offset()+offsets[last]+BranchChoreography.FINISH_CONTACT,
                            actorIndex,plan.mode().ordinal(),9,FURIOSO_FINISH_DAMAGE,3.0f,1.45f,true,false));
                }
                case CHEATING -> {
                    for(int i=0;i<3;i++)result.add(new DimensionalEchoHit(
                            actor.offset()+offsets[i]+BranchChoreography.WAVE_CONTACT,actorIndex,
                            plan.mode().ordinal(),phases[i],CHEATING_WAVE_DAMAGE,1.65f,phases[i]==12?-1.15f:.28f,true,false));
                    result.add(new DimensionalEchoHit(actor.offset()+offsets[3]+BranchChoreography.DASH_CONTACT,
                            actorIndex,plan.mode().ordinal(),14,CHEATING_DASH_DAMAGE,2.1f,.35f,true,false));
                }
                case ACCELERATE -> result.add(new DimensionalEchoHit(actor.offset()+offsets[0]+HUNT_HIT_TICK,
                        actorIndex,plan.mode().ordinal(),SwordDance.HUNT_DOWNSLASH,huntDamage,
                        HUNT_RADIUS,1.0f,true,false));
                case REUNION -> result.add(new DimensionalEchoHit(actor.offset()+offsets[0]+10,
                        actorIndex,plan.mode().ordinal(),37,REUNION_BASE_DAMAGE,7.15f,1.1f,true,true));
                case BASE -> { }
            }
        }
        result.sort(Comparator.comparingInt(DimensionalEchoHit::at));
        return result;
    }

    private static void emitDimensionalVisual(ServerPlayerEntity p,ServerWorld world,DimensionalSequence sequence,DimensionalVisual visual){
        Vec3d center=visual.center();
        if(visual.actorIndex()>=0&&visual.actorIndex()<sequence.echoes.size()){
            UUID targetId=sequence.echoes.get(visual.actorIndex()).targetUuid();
            if(world.getEntity(targetId) instanceof LivingEntity target&&target.isAlive())center=target.getBoundingBox().getCenter();
        }
        BladePackets.trail(world,visual.trailKind(),center,visual.direction(),visual.radius(),visual.tilt(),visual.phase());
        if(visual.sound()!=null)BladeSounds.play(p,center,visual.sound(),visual.volume());
        if(visual.trailKind()==5)world.spawnParticles(ParticleTypes.END_ROD,center.x,center.y,center.z,
                3,.12,.16,.12,.006);
        else world.spawnParticles(ParticleTypes.CRIT,center.x,center.y,center.z,4,.16,.18,.16,.025);
    }
    // Absolute world ticks must never survive an integrated server restart.
    static void clearServer(){
        NEXT.clear(); UNPREDICTABLE_NEXT.clear(); SPACE_NEXT.clear(); ERASE_NEXT.clear(); AIR_NEXT.clear();
        PURSUITS.clear(); ACTIVE_SKILLS.clear(); BRANCH_SESSIONS.clear(); QUEUE.clear();
        BRANCH_TRAVEL.clear(); BRANCH_ORBITS.clear(); BRANCH_STAGES.clear(); REUNION_JUMPS.clear();
        CHEATING_TRAVEL.clear(); HUNT_TRAVEL.clear(); WAVES.clear(); DIMENSIONAL_CUTS.clear();
        SEATED.clear(); TIAN_MARKS.clear();
        IaidoCombat.clearServer();
    }

    // Keep actual cooldowns across reconnects on the same running server.
    static void interruptPlayer(ServerPlayerEntity p){
        UUID id=p.getUuid();
        ACTIVE_SKILLS.remove(id); BRANCH_SESSIONS.remove(id); PURSUITS.remove(id); SEATED.remove(id);
        BRANCH_TRAVEL.remove(id); BRANCH_ORBITS.remove(id); BRANCH_STAGES.remove(id);
        REUNION_JUMPS.remove(id); CHEATING_TRAVEL.remove(id); HUNT_TRAVEL.remove(id);
        QUEUE.removeIf(a->a.owner.equals(id)); WAVES.removeIf(w->w.owner.equals(id));
        var seq=DIMENSIONAL_CUTS.remove(id);
        if(seq!=null){
            var old=p.getServerWorld().getServer().getWorld(seq.dimension);
            if(old!=null)BladePackets.dimensionalScene(old,seq.ownerId,seq.startTick,seq.preludeTicks,true);
        }
        IaidoCombat.forgetPlayer(id);
    }

    public static boolean busy(ServerPlayerEntity p){
        if(Awakening.casting(p))return true;
        UUID id=p.getUuid();RegistryKey<World> dimension=p.getWorld().getRegistryKey();
        BusyState active=ACTIVE_SKILLS.get(id);
        if(active!=null){
            if(active.dimension().equals(dimension)&&p.getServerWorld().getTime()<active.until())return true;
            ACTIVE_SKILLS.remove(id);
        }
        return QUEUE.stream().anyMatch(s->s.owner.equals(id)&&s.dimension.equals(dimension)&&s.kind!=SWITCH_SOUND)
                ||WAVES.stream().anyMatch(w->w.replay==0&&w.owner.equals(id)&&w.dimension.equals(dimension));
    }
    /** Cancel a queued auto-sheath sound when a fresh attack resets the idle timer. */
    public static void cancelPendingSheath(ServerPlayerEntity p){
        UUID id=p.getUuid();
        QUEUE.removeIf(step->step.owner.equals(id)&&step.kind==SWITCH_SOUND);
    }
    private static void markBusy(ServerPlayerEntity p,long duration){
        ACTIVE_SKILLS.put(p.getUuid(),new BusyState(p.getWorld().getRegistryKey(),p.getServerWorld().getTime()+duration));
    }
    public static boolean isDihuiDamage(){return DIHUI.get();}
    private static void swingNative(ServerPlayerEntity player,boolean dihui){
        Hand hand=BladeHandLayout.handOf(player,dihui?ModItems.DI_HUI_STAR_BLADE:ModItems.TIAN_SHA_STAR_BLADE);
        if(hand!=null)player.swingHand(hand);
    }

    private static boolean holdsDihui(ServerPlayerEntity p){
        return BladeHandLayout.holds(p,ModItems.DI_HUI_STAR_BLADE);
    }
    private static boolean holdsTiansha(ServerPlayerEntity p){return BladeHandLayout.holds(p,ModItems.TIAN_SHA_STAR_BLADE);}
    private static boolean branchAttackAvailable(ServerPlayerEntity p){
        return holdsTiansha(p) || BladeHandLayout.selected(p)==BladeStance.Role.DIHUI;
    }
    private static boolean huntLoadout(ServerPlayerEntity p){
        return BladeHandLayout.managed(p)&&branchAttackAvailable(p)
                &&BladeHandLayout.available(p,ModItems.DI_HUI_STAR_BLADE);
    }
    private static Hand tianshaHand(ServerPlayerEntity p){return BladeHandLayout.handOf(p,ModItems.TIAN_SHA_STAR_BLADE);}
    private static Hand dihuiHand(ServerPlayerEntity p){return BladeHandLayout.handOf(p,ModItems.DI_HUI_STAR_BLADE);}
    private static boolean ready(Map<UUID,Long> map,ServerPlayerEntity p,int cooldown){
        long now=p.getServerWorld().getTime(); if(map.getOrDefault(p.getUuid(),0L)>now)return false;
        map.put(p.getUuid(),now+cooldown);return true;
    }
    public static void updateSpeed(ServerPlayerEntity p){
        boolean hasTiansha=holdsTiansha(p);
        boolean active=p.isAlive()&&(hasTiansha||BladeHandLayout.selected(p)==BladeStance.Role.DIHUI)&&BladePlayerState.getMode(p)==BladeMode.ACCELERATE&&BladePlayerState.isUnlocked(p,BladeMode.ACCELERATE);
        var attr=p.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_SPEED);if(attr==null)return;
        if(!active&&BladePlayerState.getAccelerate(p)>0)BladePlayerState.resetAccelerate(p);
        int n=active?BladePlayerState.getAccelerate(p):0;
        var previous=attr.getModifier(SPEED);
        double value=n*.45;
        if(previous!=null&&(n==0||Math.abs(previous.value()-value)>.0001)){attr.removeModifier(SPEED);previous=null;}
        if(n>0&&previous==null)attr.addTemporaryModifier(new EntityAttributeModifier(SPEED,value,EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** +5 attack damage for every permanently inherited branch while Tiansha is held. */
    public static void updateAttackDamage(ServerPlayerEntity p){
        var attr=p.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        if(attr==null)return;
        var stack=p.getMainHandStack();
        boolean tian=BladeHandLayout.matches(stack,ModItems.TIAN_SHA_STAR_BLADE);
        boolean dihui=BladeHandLayout.matches(stack,ModItems.DI_HUI_STAR_BLADE);
        int count=p.isAlive() && (tian||dihui)?BladePlayerState.unlockedCount(p):0;
        double value=(tian?10:7)*.25*count;
        var previous=attr.getModifier(INHERITANCE_DAMAGE);
        if(previous!=null&&(value==0||Math.abs(previous.value()-value)>.0001)){
            attr.removeModifier(INHERITANCE_DAMAGE);
            previous=null;
        }
        if(value>0&&previous==null){
            attr.addTemporaryModifier(new EntityAttributeModifier(INHERITANCE_DAMAGE,value,EntityAttributeModifier.Operation.ADD_VALUE));
        }
    }
    public static void activate(ServerPlayerEntity p){
        if(!p.isAlive()||p.isSpectator()||busy(p)||!BladeHandLayout.managed(p))return;
        if(IaidoCombat.dashDuringSlash(p)||IaidoCombat.queueThrust(p)||IaidoCombat.busy(p))return;
        if(!BladeHandLayout.usesBranchWheel(p)){BladeCombat.useDihui(p);return;}
        BladeMode m=BladePlayerState.tianshaSelection(p);
        if(m==BladeMode.BASE){p.sendMessage(Text.literal("§7尚未继承任何断缘。"),true);return;}
        if(!BladeHandLayout.available(p,ModItems.DI_HUI_STAR_BLADE)){p.sendMessage(Text.literal("§7断缘技能需要装备地慧星刀。"),true);return;}
        if(m==BladeMode.ACCELERATE){
            IaidoCombat.cancel(p);
            ServerWorld world=p.getServerWorld();
            LivingEntity target=BladeCombat.findLookTarget(p,world,18);
            if(target!=null&&!validDimensionalTarget(p,target))target=null;
            if(!startHunt(p,target)){
                p.sendMessage(Text.literal("§7前方路径受阻，狩猎未能发动。"),true);
                return;
            }
            BladePlayerState.commitMode(p,m);
            BladePlayerState.maximizeAccelerate(p);
            updateSpeed(p);
            BladePackets.sync(p);

            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK,p.getX(),p.getBodyY(.55),p.getZ(),12,.3,.4,.3,.02);
            return;
        }
        var w=p.getServerWorld();
        LivingEntity target=BladeCombat.findLookTarget(p,w,m==BladeMode.CHEATING?18:10);
        if(m==BladeMode.UNPREDICTABLE&&(!validFuriosoTarget(p,target)||!p.canSee(target))){
            p.sendMessage(Text.literal("不可预测的变化无常需要锁定一个有效且可见的敌人。"),true);
            return;
        }
        if(m==BladeMode.UNPREDICTABLE&&UNPREDICTABLE_NEXT.getOrDefault(p.getUuid(),0L)>w.getTime())return;
        if(NEXT.getOrDefault(p.getUuid(),0L)>w.getTime())return;
        // Reunion's path must be valid before consuming the cycle or cooldown.
        if(m==BladeMode.REUNION&&!startReunionJump(p,target))return;
        if(!ready(NEXT,p,60))return;
        if(m==BladeMode.UNPREDICTABLE)UNPREDICTABLE_NEXT.put(p.getUuid(),w.getTime()+9*20);
        IaidoCombat.cancel(p);
        BladePlayerState.commitMode(p,m);
        updateSpeed(p);BladePackets.sync(p);

        switch(m){
            case UNPREDICTABLE -> {
                // Accelerated Rien V-key structure: 6-tick opening, eight 4-tick randomized forms, then the unchanged ninth finisher.
                p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(
                        net.minecraft.entity.effect.StatusEffects.RESISTANCE,BranchChoreography.END,4,true,false,false));
                double angleSeed=p.getRandom().nextDouble()*Math.PI*2;
                BRANCH_ORBITS.put(p.getUuid(),new BranchOrbit(w.getRegistryKey(),target.getUuid(),
                        angleSeed,w.getTime()+BranchChoreography.END));
                int[] animationPhases=BranchChoreography.phases(new Random(p.getRandom().nextLong()));
                int[] animationOffsets=BranchChoreography.offsets();
                Map<Integer,BranchStage> initialStages=new HashMap<>();
                initialStages.put(0,new BranchStage(target.getUuid()));
                BRANCH_STAGES.put(p.getUuid(),initialStages);
                for(int i=0;i<BranchChoreography.CUT_COUNT;i++){
                    int form=animationPhases[i+1], at=BranchChoreography.cutStart(i),stage=i+1;
                    // Each beat reacquires a valid target and performs its blink before same-tick impact.
                    scheduleBranch(p,at,POSE,form,stage,target.getPos());
                    scheduleBranch(p,at+BranchChoreography.CONTACT,FURIOSO,form,stage,target.getPos());
                }
                beginBranch(p,BranchSwitchTimeline.returning(animationPhases,animationOffsets,BranchChoreography.POSE_END,true));
                scheduleBranch(p,BranchChoreography.FINAL_START,POSE,9,9,target.getPos());
                scheduleBranch(p,BranchChoreography.FINAL_START+BranchChoreography.FINISH_CONTACT,FURIOSO,9,9,target.getPos());

            }
            case CHEATING -> {
                // Air-cast is intentional: all three forward waves launch even without a target.
                beginBranch(p,BranchSwitchTimeline.cheating(target!=null));
                for(int i=0;i<3;i++)schedule(p,target,BranchChoreography.waveHit(i),WAVE,i,p.getPos());
                if(target!=null){
                    schedule(p,target,BranchSwitchTimeline.LOCKED_DASH_START,DASH_PREPARE,0,target.getPos());
                    schedule(p,target,BranchSwitchTimeline.LOCKED_DASH_START+BranchChoreography.DASH_CONTACT,DASH,0,target.getPos());
                }

            }
            case REUNION -> {
                // Callisto-style jump slam: one 48-tick native action, with the
                // landing contact driven by the server's real airborne state.
                beginBranch(p,BranchSwitchTimeline.returning(new int[]{37},new int[]{0},ReunionJumpTimeline.ACTION_TICKS,true));
            }
            default -> {}
        }
        p.sendMessage(m.text(),true);
    }

    private static Vec3d horizontalLook(ServerPlayerEntity p){
        Vec3d look=p.getRotationVec(1).multiply(1,0,1);
        return look.lengthSquared()<1.0e-5?new Vec3d(0,0,1):look.normalize();
    }
    private static boolean startHunt(ServerPlayerEntity p,LivingEntity target){
        if(p.isSpectator()||p.hasVehicle()||p.hasPassengers())return false;
        ServerWorld world=p.getServerWorld();Vec3d from=p.getPos();
        Vec3d direction=target==null?horizontalLook(p):target.getBoundingBox().getCenter().subtract(p.getBoundingBox().getCenter()).multiply(1,0,1);
        if(direction.lengthSquared()<1.0e-5)direction=horizontalLook(p);else direction=direction.normalize();
        Vec3d to;
        if(target!=null){
            double clearance=Math.max(1.35,(target.getWidth()+p.getWidth())*.5+.55);
            to=target.getPos().add(direction.multiply(clearance));
        }else to=from.add(direction.multiply(4.0));
        List<Vec3d> path=null;
        for(List<Vec3d> candidate:dashPathCandidates(from,to))if(clearDashPath(p,candidate)){path=candidate;break;}
        if(path==null)return false;
        float yaw=directionYaw(direction);faceDimensional(p,yaw);
        BladeSounds.play(p,from,"branch_rush",.8f);
        HUNT_TRAVEL.put(p.getUuid(),new HuntTravel(world.getRegistryKey(),target==null?null:target.getUuid(),direction,
                world.getTime(),yaw,path));
        markBusy(p,8+AutoSheathTimeline.STOW_TICKS);
        BladePackets.poseSequence(p,new int[]{SwordDance.HUNT_DOWNSLASH,SwordDance.DIHUI_STOW},new int[]{0,8});
        schedule(p,target,HUNT_HIT_TICK,HUNT_HIT,0,to);
        return true;
    }

    private static void tickHuntTravels(MinecraftServer server){
        for(var it=HUNT_TRAVEL.entrySet().iterator();it.hasNext();){
            var entry=it.next();var travel=entry.getValue();ServerPlayerEntity p=server.getPlayerManager().getPlayer(entry.getKey());
            if(p==null||!p.isAlive()||p.isSpectator()||p.hasVehicle()||p.hasPassengers()
                    ||!p.getWorld().getRegistryKey().equals(travel.dimension())
                    ||!huntLoadout(p)){it.remove();continue;}
            long age=p.getServerWorld().getTime()-travel.startTick();
            if(age>HUNT_HIT_TICK+1){it.remove();continue;}
            if(age<=0||age>HUNT_DASH_TICKS)continue;
            double u=Math.max(0,Math.min(1,(double)age/HUNT_DASH_TICKS));
            double eased=u*u*(3-2*u);
            Vec3d from=p.getPos(),wanted=pointAlongPath(travel.path(),eased);
            if(!clearDashPath(p,List.of(from,wanted))){it.remove();continue;}
            Vec3d delta=wanted.subtract(from);
            if(delta.lengthSquared()>.0001){
                p.requestTeleport(wanted.x,wanted.y,wanted.z);
                BladePackets.trail(p.getServerWorld(),7,from.add(0,.9,0),delta,1.55f,0,(int)age);
            }
            faceDimensional(p,travel.yaw());p.setVelocity(Vec3d.ZERO);p.velocityModified=true;p.setSprinting(false);
        }
    }

    private static void finishHunt(ServerPlayerEntity p,LivingEntity lockedTarget){
        HuntTravel travel=HUNT_TRAVEL.remove(p.getUuid());
        Vec3d direction=travel==null?horizontalLook(p):travel.direction();
        ServerWorld world=p.getServerWorld();
        LivingEntity primary=lockedTarget!=null&&validDimensionalTarget(p,lockedTarget)?lockedTarget:null;
        Vec3d center=primary!=null?primary.getBoundingBox().getCenter():p.getBoundingBox().getCenter().add(direction.multiply(1.1));
        p.swingHand(BladeHandLayout.handForSide(p,false));
        float damage=14f;
        boolean previous=DIHUI.get();DIHUI.set(true);
        try{
            slash(world,center,direction,1.0,HUNT_RADIUS);
            Set<UUID> hitTargets=new HashSet<>();
            for(Entity entity:world.getOtherEntities(p,new Box(center,center).expand(HUNT_RADIUS),e->e instanceof LivingEntity l&&l.isAlive())){
                if(!(entity instanceof LivingEntity target)||!validDimensionalTarget(p,target)||!hitTargets.add(target.getUuid()))continue;
                Vec3d targetCenter=target.getBoundingBox().getCenter();
                if(targetCenter.squaredDistanceTo(center)>HUNT_RADIUS*HUNT_RADIUS)continue;
                Vec3d delta=targetCenter.subtract(center).multiply(1,0,1);
                if(delta.lengthSquared()>.04&&delta.normalize().dotProduct(direction)<-.55)continue;
                if(world.raycast(new RaycastContext(center,targetCenter,RaycastContext.ShapeType.COLLIDER,
                        RaycastContext.FluidHandling.NONE,p)).getType()!=HitResult.Type.MISS)continue;
                iaidoHit(p,target,damage,true);
            }
            if(primary==null)world.spawnParticles(ParticleTypes.CRIT,center.x,center.y,center.z,12,.25,.22,.25,.02);
            BladeSounds.play(p,center,"branch_hunt",1.0f);
        }finally{DIHUI.set(previous);}
    }

    private static void beginBranch(ServerPlayerEntity p,BranchSwitchTimeline.Sequence timeline){
        BladeSounds.play(p,p.getPos(),"dihui_charge",.8f);
        cancelPendingSheath(p);
        markBusy(p,timeline.busyEnd());
        BRANCH_SESSIONS.put(p.getUuid(),new BranchSession(p,p.getWorld().getRegistryKey(),p.getInventory().selectedSlot,BladeHandLayout.selected(p),p.getServerWorld().getTime()+timeline.busyEnd()));
        BladePackets.poseSequence(p,timeline.phases(),timeline.offsets());
        for(int i=0;i<timeline.phases().length;i++){
            int phase=timeline.phases()[i];
            if(BranchSwitchTimeline.isStow(phase))
                schedule(p,null,timeline.offsets()[i],SWITCH_SOUND,phase,p.getPos());
        }
    }
    private static void tickBranchSessions(MinecraftServer server){
        for(var it=BRANCH_SESSIONS.entrySet().iterator();it.hasNext();){
            var entry=it.next();var id=entry.getKey();var session=entry.getValue();var p=server.getPlayerManager().getPlayer(id);
            boolean valid=p==session.player()&&p.isAlive()&&!p.isSpectator()&&p.getWorld().getRegistryKey().equals(session.dimension())
                    &&p.getInventory().selectedSlot==session.selectedSlot()&&BladeHandLayout.managed(p)&&BladeHandLayout.selected(p)==session.role()&&holdsDihui(p)&&branchAttackAvailable(p);
            if(!valid){
                it.remove();ACTIVE_SKILLS.remove(id);QUEUE.removeIf(a->a.owner.equals(id));
                BRANCH_ORBITS.remove(id);BRANCH_TRAVEL.remove(id);BRANCH_STAGES.remove(id);REUNION_JUMPS.remove(id);CHEATING_TRAVEL.remove(id);HUNT_TRAVEL.remove(id);
                WAVES.removeIf(a->a.owner.equals(id));
                if(p==session.player()&&p.isAlive()&&p.getWorld().getRegistryKey().equals(session.dimension()))BladePackets.pose(p,SwordDance.CANCEL_POSE);
            }else if(p.getServerWorld().getTime()>=session.until()){it.remove();BRANCH_STAGES.remove(id);}
        }
    }
    private static void schedule(ServerPlayerEntity p,LivingEntity target,int delay,int kind,int index,Vec3d anchor){
        QUEUE.add(new Step(p.getUuid(),target==null?null:target.getUuid(),p.getWorld().getRegistryKey(),p.getServerWorld().getTime()+delay,kind,index,-1,anchor));
    }
    private static void scheduleBranch(ServerPlayerEntity p,int delay,int kind,int index,int stage,Vec3d anchor){
        QUEUE.add(new Step(p.getUuid(),null,p.getWorld().getRegistryKey(),p.getServerWorld().getTime()+delay,kind,index,stage,anchor));
    }
    public static void tick(MinecraftServer s){
        tickBranchSessions(s);
        tickPursuits(s);
        tickSeated(s);
        // Resolve movement first so the contact marker observes the final position of its phase.
        tickReunionJumps(s);
        tickBranchTravel(s);
        tickCheatingTravel(s);
        tickHuntTravels(s);
        // Copy the due steps before executing them: damage callbacks can modify player state.
        List<Step> due=new ArrayList<>();var it=QUEUE.iterator();while(it.hasNext()){
            Step a=it.next();var p=s.getPlayerManager().getPlayer(a.owner);if(p==null||!p.isAlive()||!p.getWorld().getRegistryKey().equals(a.dimension)){it.remove();continue;}
            if(p.getServerWorld().getTime()>=a.at){due.add(a);it.remove();}
        }
        for(Step a:due){var p=s.getPlayerManager().getPlayer(a.owner);if(p==null||!p.isAlive())continue;execute(p,a);}
        tickWaves(s);
        tickDimensionalCuts(s);
        if(s.getTicks()%200==0){
            BladePackets.cleanupPoseSequences(s);
            for(var map:List.of(NEXT,UNPREDICTABLE_NEXT,SPACE_NEXT,ERASE_NEXT,AIR_NEXT))map.keySet().removeIf(id->s.getPlayerManager().getPlayer(id)==null);
            ACTIVE_SKILLS.keySet().removeIf(id->s.getPlayerManager().getPlayer(id)==null);
        }
    }
    /** Stop the remaining Unpredictable beats instead of allowing empty-space attacks. */
    private static void abortUnpredictable(ServerPlayerEntity p){
        UUID id=p.getUuid();
        QUEUE.removeIf(step->step.owner().equals(id));
        BRANCH_SESSIONS.remove(id);
        ACTIVE_SKILLS.remove(id);
        BRANCH_ORBITS.remove(id);
        BRANCH_TRAVEL.remove(id);
        BRANCH_STAGES.remove(id);
        BladePackets.pose(p,SwordDance.CANCEL_POSE);
    }

    private static void execute(ServerPlayerEntity p,Step a){
        var w=p.getServerWorld();
        if(a.kind==ERASE_FINISH){finishErase(p,a);return;}
        if(a.kind==SWITCH_SOUND){BladeSounds.play(p,p.getPos(),"sheath_ring",.7f);return;}
        boolean needsDihui=a.kind==DASH||a.kind==DASH_PREPARE||a.kind==SPACE_VISUAL||a.kind==WAVE||a.kind==FURIOSO||a.kind==HUNT_HIT||(a.kind==POSE&&((a.index>=18&&a.index<=22)||(a.index>=1&&a.index<=9)||a.index==12||a.index==13));
        if(a.kind==POSE&&a.index==SwordDance.IAIDO_STOW){if(!holdsDihui(p)&&!holdsTiansha(p))return;}
        else if(a.kind==HUNT_HIT?!huntLoadout(p):needsDihui?!holdsDihui(p):!branchAttackAvailable(p))return;
        if(a.kind!=SPACE_VISUAL&&!(a.kind==POSE&&a.index==SwordDance.IAIDO_STOW)
                &&(a.kind==HUNT_HIT?!huntLoadout(p):(!holdsDihui(p)||!branchAttackAvailable(p))))return;
        LivingEntity t=a.target!=null&&w.getEntity(a.target) instanceof LivingEntity e&&e.isAlive()?e:null;
        if(a.kind==POSE){
            if(a.stage>0&&a.stage<=9){
                Map<Integer,BranchStage> stages=BRANCH_STAGES.computeIfAbsent(p.getUuid(),id->new HashMap<>());
                BranchStage previous=stages.get(a.stage-1);
                LivingEntity selected=null;
                if(previous!=null&&previous.target()!=null
                        &&w.getEntity(previous.target()) instanceof LivingEntity first
                        &&validFuriosoTarget(p,first)&&p.canSee(first))selected=first;
                if(selected==null)selected=findFuriosoTarget(p,previous==null?null:previous.target());
                if(selected==null){return;}
                boolean moved=startBranchTravel(p,selected,a.stage);
                if(!moved&&p.squaredDistanceTo(selected)>4.5*4.5){
                    return;
                }
                Vec3d aim=selected.getBoundingBox().getCenter().subtract(p.getPos()).multiply(1,0,1);
                if(aim.lengthSquared()>1.0e-5)faceDimensional(p,directionYaw(aim));
                stages.put(a.stage,new BranchStage(selected.getUuid()));
                BladePackets.replay(p,p.getPos(),p.getYaw(),a.index,0,false,IaidoCombat.nextEventId());
                return;
            }
            BladePackets.pose(p,a.index);if(a.index==SwordDance.IAIDO_STOW)BladeSounds.play(p,p.getPos(),"sheath_ring",.7f);return;
        }
        Vec3d branchAnchor=null;
        if(a.kind==FURIOSO&&a.stage>0){
            Map<Integer,BranchStage> stages=BRANCH_STAGES.getOrDefault(p.getUuid(),Map.of());
            BranchStage stage=stages.get(a.stage);
            
            LivingEntity living=stage!=null && stage.target()!=null && w.getEntity(stage.target()) instanceof LivingEntity found
                    &&validFuriosoTarget(p,found)?found:null;
            if(living==null||p.squaredDistanceTo(living)>4.5*4.5||!p.canSee(living)){
                living=findFuriosoTarget(p,null);
                if(living==null || (p.squaredDistanceTo(living)>4.5*4.5 && !startBranchTravel(p,living,a.stage))){
                    swingNative(p,true);
                    BladePackets.trail(w,5,p.getEyePos().add(horizontalLook(p)),horizontalLook(p),2.2f,SwordDance.branchTilt(a.index),0);
                    return;
                }
            }
            t=living;
        }
        // Legacy pre-contact pursuit visuals no longer create marks. Only a landed
        // Di Hui damage application may add a persistent target scar.
        if(a.kind==SPACE_VISUAL)return;

        if(a.kind!=WAVE&&t==null&&a.kind!=FURIOSO&&a.kind!=HUNT_HIT)return;
        if(t!=null&&a.kind!=WAVE&&p.squaredDistanceTo(t)>24*24)return;
        // The old authored pose layer is retired; player-owned contacts use vanilla swingHand().
        boolean previous=DIHUI.get();DIHUI.set(needsDihui);try {
        switch(a.kind){
            case FURIOSO -> {
                if(t==null||!validFuriosoTarget(p,t)||p.squaredDistanceTo(t)>4.5*4.5||!p.canSee(t)){
                    return;
                }
                Vec3d aim=t.getBoundingBox().getCenter().subtract(p.getPos()).multiply(1,0,1);
                if(aim.lengthSquared()>1.0e-5)faceDimensional(p,directionYaw(aim));
                swingNative(p,true);
                Vec3d c=t.getBoundingBox().getCenter();
                float tilt=SwordDance.branchTilt(a.index);
                slash(w,c,horizontalLook(p),tilt,a.index==9?3:2.2);
                float damage=a.index==9?FURIOSO_FINISH_DAMAGE:FURIOSO_HIT_DAMAGE;
                iaidoHit(p,t,damage,needsDihui);
                IaidoCombat.echo(p,a.index,a.index==9?BranchChoreography.FINISH_CONTACT:BranchChoreography.CONTACT,
                        p.getPos(),c,horizontalLook(p),3.5f,tilt,damage,3,t.getUuid(),0);
                BladeSounds.play(p,c,a.index==9?"branch_change":a.index%3==0?"dihui_thrust":"dihui_slash",1f);
            }
            case WAVE -> {
                swingNative(p,true);
                Vec3d look=p.getRotationVec(1);
                Vec3d dir=new Vec3d(look.x,MathHelper.clamp(look.y,-.16,.16),look.z).normalize();
                Vec3d from=p.getEyePos().add(dir.multiply(.45)).subtract(0,.25,0);
                for(int replay=0;replay<=3;replay++)if(WAVES.size()<2048)WAVES.add(new Wave(p,from,dir,a.index,replay));
                slash(w,from,dir,-1.15,1.5);
                BladeSounds.play(p,from,"dihui_heavy",.8f);
            }
            case DASH_PREPARE -> startCheatingTravel(p,t);
            case DASH -> {if(finishCheatingTravel(p,t)){swingNative(p,true);iaidoHit(p,t,CHEATING_DASH_DAMAGE,true);slash(w,t.getBoundingBox().getCenter(),p.getRotationVec(1),.35,2.1);BladePackets.trail(w,2,p.getPos().add(0,.9,0),p.getRotationVec(1),1.5f,0,0);BladeSounds.play(p,t.getPos(),"branch_wave",1f);}}
            case HUNT_HIT -> finishHunt(p,t);

        }
        } finally {DIHUI.set(previous);}
    }
    private static void tickWaves(MinecraftServer server){
        for(var it=WAVES.iterator();it.hasNext();){
            Wave wave=it.next(); var p=server.getPlayerManager().getPlayer(wave.owner);
            if(p==null||!p.isAlive()||!holdsDihui(p)||!p.getWorld().getRegistryKey().equals(wave.dimension)||wave.age>=10){it.remove();continue;}
            var w=p.getServerWorld();
            if(w.getTime()<wave.at)continue;
            if(wave.age==0&&wave.replay>0)BladePackets.replay(p,wave.origin,wave.yaw,12+wave.form%2,BranchChoreography.WAVE_CONTACT,wave.left,wave.eventId);
            Vec3d a=wave.pos,b=a.add(wave.direction.multiply(1.4));
            var ray=w.raycast(new RaycastContext(a,b,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,p));
            boolean blocked=ray.getType()!=HitResult.Type.MISS;
            if(blocked)b=ray.getPos();
            if(a.squaredDistanceTo(b)>.0001){
                BladePackets.trail(w,6,a,b.subtract(a),1.75f,wave.form%2==0?1.18f:-1.18f,wave.age);
                for(var e:w.getOtherEntities(p,new Box(a,b).expand(1.2),e->e instanceof LivingEntity l&&l.isAlive())){
                    if(e instanceof LivingEntity l && !wave.hit.contains(l.getUuid()) && distanceToSegment(l.getBoundingBox().getCenter(),a,b)<1.2){
                        Vec3d target=l.getBoundingBox().getCenter();
                        // Do not hit through the wall stopping the wave, even when its broad-phase box overlaps it.
                        if(w.raycast(new RaycastContext(a,target,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,p)).getType()==HitResult.Type.MISS){wave.hit.add(l.getUuid());iaidoHit(p,l,Math.scalb(CHEATING_WAVE_DAMAGE,-wave.replay),true);}
                    }
                }
            }
            wave.pos=b;wave.age++;if(blocked)it.remove();
        }
    }
    private static final int ERASE_FINISH=11;
    private static final Map<LivingEntity,Integer> TIAN_MARKS=new WeakHashMap<>();

    private static void cocoon(ServerWorld world,LivingEntity victim,boolean finisher){
        float radius=Math.min(8,finisher ? Math.max(4.6f,victim.getWidth()*2.8f) : Math.max(1.15f,.72f+victim.getWidth()*.85f));
        BladePackets.trail(world,10,victim.getBoundingBox().getCenter(),new Vec3d(0,victim.getHeight(),0),
                radius,finisher?1:0,victim.getId());
    }

    static void eraseFlurry(ServerPlayerEntity p){
        ServerWorld w=p.getServerWorld();
        LivingEntity target=BladeCombat.findLookTarget(p,w,16);
        if(!ready(ERASE_NEXT,p,22))return;
        if(!validFuriosoTarget(p,target))target=null;
        IaidoCombat.cancel(p);
        markBusy(p,22);
        p.sendMessage(Text.literal("将你抹去，也将我抹去"),true);
        BladePackets.poseSequence(p,new int[]{SwordDance.fastPhase(1),SwordDance.ERASE_DASH},new int[]{0,7});
        if(target==null){
            Vec3d aim=p.getRotationVec(1);
            Vec3d center=p.getEyePos().add(aim.multiply(5));
            BladePackets.trail(w,10,center,new Vec3d(0,2,0),4.6f,1,-1);
            BladeSounds.play(p,p.getPos(),"tiansha_slash",1f);
            schedule(p,null,11,ERASE_FINISH,0,aim);
            return;
        }
        cocoon(w,target,true);
        BladeSounds.play(p,target.getPos(),"tiansha_slash",1f);
        schedule(p,target,11,ERASE_FINISH,0,p.getPos());
    }

    private static void finishErase(ServerPlayerEntity p,Step step){
        if(!BladePlayerState.isTianshaMode(p)||BladeHandLayout.selected(p)!=BladeStance.Role.TIANSHA)return;
        LivingEntity target=null;
        if(step.target!=null){
            if(!(p.getServerWorld().getEntity(step.target) instanceof LivingEntity t)
                    || !validFuriosoTarget(p,t) || !visibleTo(p,t))return;
            target=t;
        }
        // Plan once so crossing the target cannot reverse the remaining stride.
        Vec3d stride=step.anchor;
        if(step.index==0){
            Vec3d aim=target==null?step.anchor:target.getPos().subtract(p.getPos());
            Vec3d heading=aim.multiply(1,0,1).normalize();
            if(heading.lengthSquared()<.01)heading=horizontalLook(p);
            double distance=target==null?5:Math.min(aim.length()+1.4,18);
            stride=heading.multiply(distance/4);
            BladeSounds.play(p,p.getPos(),"branch_rush",.8f);
        }
        Vec3d direction=stride.normalize();
        faceDimensional(p,directionYaw(direction));
        p.move(net.minecraft.entity.MovementType.SELF,stride);
        p.requestTeleport(p.getX(),p.getY(),p.getZ());
        if(step.index<3){
            schedule(p,target,1,ERASE_FINISH,step.index+1,stride);
            return;
        }
        if(target==null){
            swingNative(p,false);
            BladePackets.trail(p.getServerWorld(),0,p.getBoundingBox().getCenter(),direction,3.2f,SwordDance.strikeTilt(SwordDance.ERASE_DASH,0),0);
            BladeSounds.play(p,p.getPos(),"tiansha_heavy",1f);
            return;
        }
        if(p.squaredDistanceTo(target)>12.25||!visibleTo(p,target))return;
        swingNative(p,false);
        BladePackets.trail(p.getServerWorld(),0,target.getBoundingBox().getCenter(),direction,3.2f,SwordDance.strikeTilt(SwordDance.ERASE_DASH,0),0);
        BladeSounds.play(p,target.getPos(),"tiansha_heavy",1f);
        eraseEntity(p,target);
    }

    public static void eraseEntity(ServerPlayerEntity p,net.minecraft.entity.Entity target){
        if(target==null||target.isRemoved()||target==p)return;
        ServerWorld w=p.getServerWorld();
        Vec3d c=target.getPos().add(0,Math.max(.2,target.getHeight()*.5),0);
        BladePackets.trail(w,11,c,Vec3d.ZERO,1,0,target.getId());
        w.spawnParticles(ParticleTypes.END_ROD,c.x,c.y,c.z,18,.3,.45,.3,.02);
        BladePlayerState.addErosion(p,BladePlayerState.isSheathActive(p)?1:2);
        // Snapshot before removal. The nine-hit route and the mode finisher both end here.
        float erasedHealth=target instanceof LivingEntity living ? living.getMaxHealth() : 0;
        if(target instanceof net.minecraft.server.network.ServerPlayerEntity victim)victim.kill();
        else {
            if (target instanceof LivingEntity boss) StarBladesMod.inheritBoss(p,boss);
            target.discard();
        }
        if(erasedHealth>0 && (target.isRemoved()||!target.isAlive()))Awakening.credit(p,erasedHealth);
        BladePackets.sync(p);
    }

    static boolean iaidoHit(ServerPlayerEntity p,LivingEntity t,float damage,boolean dihui){
        damage*=1f+.25f*BladePlayerState.unlockedCount(p);
        if(dihui){
            boolean previous=DIHUI.get();DIHUI.set(true);
            try{
                // Existing marks amplify this contact; a newly landed contact then adds
                // one permanent mark for the next Di Hui hit. Marks are not consumed.

                t.timeUntilRegen=0;
                boolean landed=t.damage(new com.miseru.starblades.data.SpiderNestDamageConfig.StarBladeHit(p),damage);
                if(landed&&t.isAlive()){
                    int newCount=DihuiScarState.add(t);
                    BladePackets.targetScar(p.getServerWorld(),t,newCount);
                }
                return landed;
            }finally{DIHUI.set(previous);}
        }
        return hit(p,t,damage);
    }
    private static boolean hit(ServerPlayerEntity p,LivingEntity t,float damage){
        t.timeUntilRegen=0;
        boolean landed=TenacityBypass.damage(p,t,new com.miseru.starblades.data.SpiderNestDamageConfig.StarBladeHit(p),damage);
        if(landed && !DIHUI.get() && !BladePlayerState.isTianshaMode(p)){
            cocoon(p.getServerWorld(),t,false);
            if(TIAN_MARKS.merge(t,1,Integer::sum)>=9){
                TIAN_MARKS.remove(t);
                eraseEntity(p,t);
            }
        }
        return landed;
    }
    private static double distanceToSegment(Vec3d q,Vec3d a,Vec3d b){Vec3d d=b.subtract(a);double k=MathHelper.clamp(q.subtract(a).dotProduct(d)/Math.max(.0001,d.lengthSquared()),0,1);return q.distanceTo(a.add(d.multiply(k)));}
    private static boolean validFuriosoTarget(ServerPlayerEntity p,LivingEntity target){
        return target!=null&&target!=p&&target.isAlive()&&target.isAttackable()&&!target.isSpectator()&&!target.isTeammate(p)
                &&target.getWorld()==p.getWorld()&&p.squaredDistanceTo(target)<=18.0*18.0;
    }
    private static LivingEntity findFuriosoTarget(ServerPlayerEntity p,UUID previous){
        ServerWorld w=p.getServerWorld();
        List<LivingEntity> candidates=new ArrayList<>();
        for(var entity:w.getOtherEntities(p,p.getBoundingBox().expand(18.0),e->e instanceof LivingEntity)){
            if(entity instanceof LivingEntity living&&validFuriosoTarget(p,living)&&p.canSee(living))candidates.add(living);
        }
        if(candidates.size()>1&&previous!=null)candidates.removeIf(living->living.getUuid().equals(previous));
        if(candidates.isEmpty())return null;
        return candidates.stream().min(java.util.Comparator.comparingDouble(e->p.squaredDistanceTo(e))).orElse(null);
    }
    private static boolean startBranchTravel(ServerPlayerEntity p, LivingEntity t, int slot){
        var w=p.getServerWorld();Vec3d from=p.getPos();
        if(!validFuriosoTarget(p,t)||p.isSpectator()||p.hasVehicle()||p.hasPassengers())return false;
        BranchOrbit orbit=BRANCH_ORBITS.get(p.getUuid());
        if(orbit==null||!orbit.dimension.equals(w.getRegistryKey())){
            orbit=new BranchOrbit(w.getRegistryKey(),t.getUuid(),p.getRandom().nextDouble()*Math.PI*2,w.getTime()+BranchChoreography.END);
            BRANCH_ORBITS.put(p.getUuid(),orbit);
        }else if(orbit.target==null||!orbit.target.equals(t.getUuid())){
            orbit=new BranchOrbit(w.getRegistryKey(),t.getUuid(),orbit.angle,orbit.endTick);
            BRANCH_ORBITS.put(p.getUuid(),orbit);
        }
        double angle=BranchMotion.angle(orbit.angle,slot);
        double radius=Math.max(1.75,t.getWidth()*.5+p.getWidth()*.5+.35);
        // Preserve Rien's golden-angle orbit when clear; if a wall or terrain
        // blocks that exact point, probe nearby offsets instead of dropping
        // the whole Furioso beat.
        double[] alternatives={0,Math.PI/4,-Math.PI/4,Math.PI/2,-Math.PI/2,
                Math.PI*3/4,-Math.PI*3/4,Math.PI};
        Vec3d to=null,delta=null;
        boolean waterTarget=t.isTouchingWater();
        // Water has no walkable floor at the target's elevation. Probe nearby depths
        // and validate the blink destination independently of the bank between us.
        double[] heights=waterTarget?new double[]{0,.5,-.5,1,-1}:new double[]{0};
        search:
        for(double height:heights){
            for(double offset:alternatives){
                Vec3d candidate=t.getPos().add(Math.cos(angle+offset)*radius,height,Math.sin(angle+offset)*radius);
                Vec3d travel=candidate.subtract(from);
                if(travel.lengthSquared()>20*20)continue;
                Box body=p.getBoundingBox().offset(travel);
                if(waterTarget){
                    if(body.minY<w.getBottomY()||body.maxY>w.getTopY()||!w.getWorldBorder().contains(body)
                            ||!w.isRegionLoaded(BlockPos.ofFloored(body.minX,body.minY,body.minZ),
                                                BlockPos.ofFloored(body.maxX,body.maxY,body.maxZ))
                            ||!w.isSpaceEmpty(p,body))continue;
                    Vec3d eyes=candidate.add(0,p.getEyeY()-p.getY(),0);
                    if(w.raycast(new RaycastContext(eyes,t.getBoundingBox().getCenter(),RaycastContext.ShapeType.COLLIDER,
                            RaycastContext.FluidHandling.NONE,p)).getType()!=HitResult.Type.MISS)continue;
                }else if(safeDimensionalEnd(p,candidate).squaredDistanceTo(candidate)>.0001)continue;
                to=candidate;delta=travel;break search;
            }
        }
        if(to==null){
            // No safe teleport point: remain in place and face the target. The caller
            // only permits the strike to continue if the target is already in reach.
            Vec3d aim=t.getPos().subtract(from).multiply(1,0,1);
            if(aim.lengthSquared()>1e-5)faceDimensional(p,directionYaw(aim));
            p.setVelocity(Vec3d.ZERO);p.velocityModified=true;p.setSprinting(false);
            return false;
        }
        BRANCH_TRAVEL.remove(p.getUuid());
        Vec3d departureAim=t.getBoundingBox().getCenter().subtract(from).multiply(1,0,1);
        float departureYaw=departureAim.lengthSquared()>1.0e-5?directionYaw(departureAim):p.getYaw();
        if(delta.lengthSquared()>.0001){
            faceDimensional(p,departureYaw);
            // Send the arrival facing in the blink packet, not the departure yaw.
            Vec3d arrival=t.getBoundingBox().getCenter().subtract(to);
            float arrivalYaw=arrival.horizontalLengthSquared()>1e-5?directionYaw(arrival):departureYaw;
            p.networkHandler.requestTeleport(to.x,to.y,to.z,arrivalYaw,p.getPitch());
            BladeSounds.play(p,to,"branch_rush",.7f);
        }
        Vec3d aim=t.getBoundingBox().getCenter().subtract(to).multiply(1,0,1);
        if(aim.lengthSquared()>1e-5)faceDimensional(p,directionYaw(aim));
        if(delta.lengthSquared()>1e-5)BladePackets.trail(w,6,from.add(0,.9,0),delta,1.55f,0,slot);
        p.setVelocity(Vec3d.ZERO);p.velocityModified=true;p.setSprinting(false);
        return true;
    }
    private static void tickBranchTravel(MinecraftServer server){
        BRANCH_ORBITS.entrySet().removeIf(e->{
            var p=server.getPlayerManager().getPlayer(e.getKey()); var orbit=e.getValue();
            boolean expired=p==null||!p.isAlive()||!p.getWorld().getRegistryKey().equals(orbit.dimension)
                    ||p.getServerWorld().getTime()>=orbit.endTick||!holdsDihui(p)||!branchAttackAvailable(p)
                    ||p.isSpectator()||p.hasVehicle()||p.hasPassengers();
            if(expired)BRANCH_STAGES.remove(e.getKey());
            return expired;
        });
        for(var it=BRANCH_TRAVEL.entrySet().iterator();it.hasNext();){
            var entry=it.next(); var p=server.getPlayerManager().getPlayer(entry.getKey()); var move=entry.getValue();
            if(p==null||!BRANCH_ORBITS.containsKey(entry.getKey())||!p.getWorld().getRegistryKey().equals(move.dimension)){
                it.remove();continue;
            }
            var w=p.getServerWorld();
            if(!(w.getEntity(move.target) instanceof LivingEntity t)||!t.isAlive()||p.squaredDistanceTo(t)>24*24){it.remove();continue;}
            long age=w.getTime()-move.startTick;
            if(age<=0)continue;
            double progress=BranchMotion.progress(move.slot,age);
            Vec3d from=p.getPos(), wanted=move.start.lerp(move.end,progress);
            // Abort if the actor has been externally displaced far from this travel segment.
            Vec3d expected=move.start.lerp(move.end,BranchMotion.progress(move.slot,age-1));
            if(from.squaredDistanceTo(expected)>2.25){it.remove();continue;}
            Vec3d end=safeDimensionalEnd(p,wanted),delta=end.subtract(from);
            if(delta.lengthSquared()>.000001){
                p.requestTeleport(end.x,end.y,end.z);
                BladePackets.trail(w,6,from.add(0,.9,0),delta,1.55f,0,move.slot);
            }
            p.setVelocity(Vec3d.ZERO);p.velocityModified=true;p.setSprinting(false);
            Vec3d aim=t.getPos().subtract(end).multiply(1,0,1);
            if(aim.lengthSquared()>1e-5)faceDimensional(p,BranchMotion.turn(move.startYaw,directionYaw(aim),progress));
            if(end.squaredDistanceTo(wanted)>.0001||age>=BranchMotion.duration(move.slot))it.remove();
        }
    }
    private static boolean startReunionJump(ServerPlayerEntity p,LivingEntity target){
        if(p.isSpectator()||p.hasVehicle()||p.hasPassengers()||!p.isOnGround())return false;
        ServerWorld world=p.getServerWorld();
        LivingEntity selected=target!=null&&validDimensionalTarget(p,target)&&p.canSee(target)
                ?target:findBestReunionTarget(p,ReunionJumpTimeline.TARGET_RANGE);
        Vec3d forward=selected==null?horizontalLook(p):horizontalToward(p,selected.getPos());
        if(forward.lengthSquared()<1.0e-5)forward=horizontalLook(p);
        forward=forward.normalize();

        // Callisto 0.3.12 TIBIA_JUMP_SLAM: launch at 0.95 horizontal / 0.84 vertical.
        REUNION_JUMPS.put(p.getUuid(),new ReunionJump(
                world.getRegistryKey(),selected==null?null:selected.getUuid(),forward,world.getTime()));
        p.setSprinting(false);
        p.setVelocity(forward.x*ReunionJumpTimeline.LAUNCH_HORIZONTAL, ReunionJumpTimeline.LAUNCH_VERTICAL, forward.z*ReunionJumpTimeline.LAUNCH_HORIZONTAL);
        p.velocityModified=true;
        faceDimensional(p,directionYaw(forward));
        return true;
    }

    /** Same forward-cone target selection used by Callisto's 14-block jump-slam acquisition. */
    private static LivingEntity findBestReunionTarget(ServerPlayerEntity p,double range){
        ServerWorld world=p.getServerWorld();
        Vec3d forward=horizontalLook(p);
        Box search=p.getBoundingBox().expand(range,4.0,range);
        LivingEntity best=null;
        double bestScore=Double.POSITIVE_INFINITY;
        for(Entity entity:world.getOtherEntities(p,search,e->e instanceof LivingEntity)){
            if(!(entity instanceof LivingEntity living)||!validDimensionalTarget(p,living)||!p.canSee(living))continue;
            Vec3d delta=living.getPos().subtract(p.getPos()).multiply(1,0,1);
            double distanceSquared=delta.lengthSquared();
            if(distanceSquared<.0001||distanceSquared>range*range)continue;
            Vec3d direction=delta.normalize();
            double dot=direction.dotProduct(forward);
            if(dot<ReunionJumpTimeline.TARGET_FORWARD_DOT)continue;
            double score=distanceSquared*(ReunionJumpTimeline.TARGET_SCORE_DISTANCE_WEIGHT-dot);
            if(score<bestScore){bestScore=score;best=living;}
        }
        return best;
    }

    private static Vec3d horizontalToward(ServerPlayerEntity p,Vec3d targetPosition){
        Vec3d direction=targetPosition.subtract(p.getPos()).multiply(1,0,1);
        return direction.lengthSquared()<1.0e-5?horizontalLook(p):direction.normalize();
    }

    /**
     * Reproduces Callisto's 9-tick target-following launch, downward impulse,
     * landing event (tick 10, fallback tick 30), then the 48-tick recovery clock.
     */
    private static void tickReunionJumps(MinecraftServer server){
        for(var it=REUNION_JUMPS.entrySet().iterator();it.hasNext();){
            var entry=it.next();
            ServerPlayerEntity p=server.getPlayerManager().getPlayer(entry.getKey());
            ReunionJump jump=entry.getValue();
            if(p==null||!p.isAlive()||p.isSpectator()||p.hasVehicle()||p.hasPassengers()
                    ||!holdsDihui(p)||!p.getWorld().getRegistryKey().equals(jump.dimension)){
                it.remove();continue;
            }
            long age=p.getServerWorld().getTime()-jump.startTick;
            if(age<=0)continue;
            LivingEntity target=jump.target!=null&&p.getServerWorld().getEntity(jump.target) instanceof LivingEntity living
                    &&validDimensionalTarget(p,living)?living:null;

            if(!jump.slammed){
                if(target!=null){
                    Vec3d toward=horizontalToward(p,target.getPos());
                    Vec3d blended=jump.forward.multiply(ReunionJumpTimeline.TARGET_TRACK_CURRENT).add(toward.multiply(ReunionJumpTimeline.TARGET_TRACK_NEW));
                    if(blended.lengthSquared()>1.0e-5)jump.forward=blended.normalize();
                }
                if(age<=ReunionJumpTimeline.TARGET_TRACK_TICKS){
                    Vec3d velocity=p.getVelocity();
                    p.setVelocity(velocity.x*ReunionJumpTimeline.VELOCITY_CURRENT+jump.forward.x*ReunionJumpTimeline.VELOCITY_FORWARD,velocity.y,
                            velocity.z*ReunionJumpTimeline.VELOCITY_CURRENT+jump.forward.z*ReunionJumpTimeline.VELOCITY_FORWARD);
                    p.velocityModified=true;
                }
                if(age==ReunionJumpTimeline.DESCENT_TICK){
                    if(target!=null)jump.forward=horizontalToward(p,target.getPos());
                    p.setVelocity(jump.forward.x*ReunionJumpTimeline.DIVE_HORIZONTAL,ReunionJumpTimeline.DIVE_VERTICAL,jump.forward.z*ReunionJumpTimeline.DIVE_HORIZONTAL);
                    p.velocityModified=true;
                }
                faceDimensional(p,directionYaw(jump.forward));

                if(age>=ReunionJumpTimeline.LANDING_TICK&&(p.isOnGround()||age>=ReunionJumpTimeline.LANDING_FAILSAFE_TICK)){
                    performReunionSlam(p,jump.forward,target);
                    jump.slammed=true;
                }
            }
            if(age>=ReunionJumpTimeline.ACTION_TICKS)it.remove();
        }
    }

    /** Callisto-style forward-cone ground slam, preserving Reunion's original target damage formula. */
    private static void performReunionSlam(ServerPlayerEntity p,Vec3d forward,LivingEntity primary){
        ServerWorld world=p.getServerWorld();
        Vec3d center=primary!=null
                ?primary.getPos().add(0,Math.min(.6,primary.getWidth()*.15),0)
                :p.getPos().add(forward.multiply(3.2)).add(0,.25,0);
        final double radius=ReunionJumpTimeline.SLAM_RADIUS;
        Box search=new Box(center.x-radius,p.getY()-ReunionJumpTimeline.SLAM_Y_BELOW,center.z-radius,
                center.x+radius,p.getY()+ReunionJumpTimeline.SLAM_Y_ABOVE,center.z+radius);

        float primaryDamage=REUNION_BASE_DAMAGE;
        if(primary!=null&&primary.isAlive()){
            float missing=primary.getMaxHealth()-primary.getHealth();
            primaryDamage=REUNION_BASE_DAMAGE+Math.min(primary.getMaxHealth()*.60f,
                    missing*REUNION_MISSING_HEALTH_RATIO);
        }

        swingNative(p,true);
        BladePackets.trail(world,5,center,forward,2.6f,1.1f,0);
        for(Entity entity:world.getOtherEntities(p,search,e->e instanceof LivingEntity)){
            if(!(entity instanceof LivingEntity living)||!validDimensionalTarget(p,living))continue;
            Box expanded=living.getBoundingBox().expand(ReunionJumpTimeline.TARGET_BOX_XZ_EXPANSION,ReunionJumpTimeline.TARGET_BOX_Y_EXPANSION,ReunionJumpTimeline.TARGET_BOX_XZ_EXPANSION);
            if(!expanded.intersects(search))continue;

            double closestX=Math.max(expanded.minX,Math.min(center.x,expanded.maxX));
            double closestZ=Math.max(expanded.minZ,Math.min(center.z,expanded.maxZ));
            double dx=closestX-center.x,dz=closestZ-center.z;
            double distanceSquared=dx*dx+dz*dz;
            if(distanceSquared>radius*radius)continue;
            if(distanceSquared>.01){
                double facing=(dx*forward.x+dz*forward.z)/Math.sqrt(distanceSquared);
                if(facing<ReunionJumpTimeline.SLAM_BACKWARD_DOT_LIMIT)continue;
            }

            float damage=primary!=null&&living.getUuid().equals(primary.getUuid())
                    ?primaryDamage:REUNION_BASE_DAMAGE;
            iaidoHit(p,living,damage,true);

            Vec3d push=new Vec3d(dx,0,dz);
            if(push.lengthSquared()<.01)push=forward;
            else push=push.normalize();
            living.addVelocity(push.x*ReunionJumpTimeline.KNOCKBACK_HORIZONTAL,ReunionJumpTimeline.KNOCKBACK_VERTICAL,push.z*ReunionJumpTimeline.KNOCKBACK_HORIZONTAL);
            living.velocityModified=true;
        }

        world.spawnParticles(ParticleTypes.END_ROD,center.x,center.y,center.z,1,0,0,0,0);
        world.spawnParticles(ParticleTypes.CRIT,center.x,center.y,center.z,18,1.6,.18,1.6,.015);
        world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME,center.x,center.y,center.z,30,1.7,.3,1.7,.22);
        BladeSounds.play(p,center,"branch_reunion",1f);

        // Keep the existing three temporal follow-up slashes, now sampling the
        // impact portion of Callisto's 48-tick action pose.
        IaidoCombat.echo(p,16,10,p.getPos(),center,forward,3.5f,1.1f,
                primaryDamage,primary==null?0:3,primary==null?null:primary.getUuid(),0);
    }

    // Only the locked Cheating finisher uses this timeline. The existing Dihui
    // mark dash retains its immediate attack semantics.
    private static void startCheatingTravel(ServerPlayerEntity p,LivingEntity t){
        CHEATING_TRAVEL.remove(p.getUuid());
        if(p.isSpectator()||p.hasVehicle()||p.hasPassengers())return;
        var w=p.getServerWorld(); Vec3d from=p.getPos();
        Vec3d dir=t.getPos().subtract(from).multiply(1,0,1);
        dir=dir.lengthSquared()<1e-5?horizontalLook(p):dir.normalize();
        Vec3d to=t.getPos().add(dir.multiply(1.7));
        if(safeDimensionalEnd(p,to).squaredDistanceTo(to)>.0001)return;
        float yaw=directionYaw(dir);
        BladeSounds.play(p,from,"branch_rush",.8f);
        CHEATING_TRAVEL.put(p.getUuid(),new CheatingTravel(w.getRegistryKey(),t.getUuid(),from,to,w.getTime(),yaw));
        faceDimensional(p,yaw);p.setVelocity(Vec3d.ZERO);p.velocityModified=true;p.setSprinting(false);
    }
    private static void tickCheatingTravel(MinecraftServer server){
        for(var it=CHEATING_TRAVEL.entrySet().iterator();it.hasNext();){
            var entry=it.next();var move=entry.getValue();var p=server.getPlayerManager().getPlayer(entry.getKey());
            if(p==null||!p.isAlive()||!p.getWorld().getRegistryKey().equals(move.dimension)
                    ||!holdsDihui(p)||!branchAttackAvailable(p)||p.isSpectator()||p.hasVehicle()||p.hasPassengers()) {it.remove();continue;}
            var w=p.getServerWorld();long age=w.getTime()-move.startTick;
            if(age>BranchChoreography.DASH_CONTACT||!(w.getEntity(move.target) instanceof LivingEntity t)||!t.isAlive()){it.remove();continue;}
            if(age<=0)continue;
            Vec3d from=p.getPos();Vec3d expected=move.start.lerp(move.end,BranchMotion.thrustProgress(age-1));
            if(from.squaredDistanceTo(expected)>2.25){it.remove();continue;}
            Vec3d wanted=move.start.lerp(move.end,BranchMotion.thrustProgress(age));
            Vec3d end=safeDimensionalEnd(p,wanted),delta=end.subtract(from);
            if(delta.lengthSquared()>1e-6){
                p.requestTeleport(end.x,end.y,end.z);
                BladePackets.trail(w,2,from.add(0,.9,0),delta,1.65f,0,0);
            }
            faceDimensional(p,move.yaw);p.setVelocity(Vec3d.ZERO);p.velocityModified=true;p.setSprinting(false);
            if(end.squaredDistanceTo(wanted)>.0001){it.remove();}
        }
    }
    private static boolean finishCheatingTravel(ServerPlayerEntity p,LivingEntity t){
        var move=CHEATING_TRAVEL.remove(p.getUuid());
        if(move==null||!move.target.equals(t.getUuid())||!move.dimension.equals(p.getWorld().getRegistryKey())
                ||p.getServerWorld().getTime()-move.startTick!=BranchChoreography.DASH_CONTACT
                ||p.getPos().squaredDistanceTo(move.end)>.01||p.squaredDistanceTo(t)>4.5*4.5||!p.canSee(t))return false;
        line(p.getServerWorld(),move.start.add(0,1,0),move.end.add(0,1,0),30);
        return true;
    }
    private static DashResult dash(ServerPlayerEntity p,LivingEntity t){
        ServerWorld w=p.getServerWorld();
        Vec3d from=p.getPos();
        Vec3d playerCenter=p.getBoundingBox().getCenter();
        Vec3d targetCenter=t.getBoundingBox().getCenter();
        Vec3d direction=targetCenter.subtract(playerCenter);
        if(direction.lengthSquared()<1.0e-5)direction=p.getRotationVec(1).normalize();
        else direction=direction.normalize();

        Vec3d horizontal=t.getPos().subtract(from).multiply(1,0,1);
        if(horizontal.lengthSquared()<1.0e-5)horizontal=p.getRotationVec(1).multiply(1,0,1);
        if(horizontal.lengthSquared()<1.0e-5)horizontal=new Vec3d(0,0,1);
        horizontal=horizontal.normalize();
        double clearance=Math.max(1.7,(t.getWidth()+p.getWidth())*.5+.4);
        // Land level with the target's feet. Using target-center minus half the
        // player's height made large mobs and elevated targets produce floating or clipped endpoints.
        Vec3d to=t.getPos().add(horizontal.multiply(clearance));

        List<Vec3d> path=null;
        for(List<Vec3d> candidate:dashPathCandidates(from,to)){
            if(clearDashPath(p,candidate)){path=candidate;break;}
        }
        if(path==null)return null;

        float yaw=directionYaw(horizontal);
        faceDimensional(p,yaw);
        p.requestTeleport(to.x,to.y,to.z);
        p.setVelocity(Vec3d.ZERO);
        p.velocityModified=true;

        // Restore the Di Hui dash wake using the existing blue-violet emissive
        // renderer, rather than a generic particle bar.
        for(int i=1;i<path.size();i++){
            Vec3d a=path.get(i-1),b=path.get(i),delta=b.subtract(a);
            if(delta.lengthSquared()>.0025)
                BladePackets.trail(w,7,a.add(0,.9,0),delta,1.65f,0,i-1);
        }
        return new DashResult(from,to,direction,yaw,List.copyOf(path));
    }

    /**
     * Collision-safe alternatives for the dash. The final three routes lift the
     * player over a low ledge before crossing it; the lift is capped at 1.25 blocks
     * and every segment still checks the full player AABB, so this is not phasing.
     */
    private static List<List<Vec3d>> dashPathCandidates(Vec3d from,Vec3d to){
        List<List<Vec3d>> candidates=new ArrayList<>();
        addDashPath(candidates,from,to);
        Vec3d horizontalCorner=new Vec3d(to.x,from.y,to.z);
        addDashPath(candidates,from,horizontalCorner,to);
        Vec3d verticalCorner=new Vec3d(from.x,to.y,from.z);
        addDashPath(candidates,from,verticalCorner,to);
        for(double lift:new double[]{.45,.85,1.25}){
            double topY=Math.max(from.y,to.y)+lift;
            Vec3d upStart=new Vec3d(from.x,topY,from.z);
            Vec3d upEnd=new Vec3d(to.x,topY,to.z);
            addDashPath(candidates,from,upStart,upEnd,to);
        }
        return candidates;
    }

    private static void addDashPath(List<List<Vec3d>> candidates,Vec3d... points){
        List<Vec3d> compact=new ArrayList<>(points.length);
        for(Vec3d point:points){
            if(compact.isEmpty()||compact.get(compact.size()-1).squaredDistanceTo(point)>.0001)
                compact.add(point);
        }
        if(compact.size()>1)candidates.add(List.copyOf(compact));
    }

    private static boolean clearDashPath(ServerPlayerEntity p,List<Vec3d> path){
        ServerWorld w=p.getServerWorld();
        Vec3d origin=p.getPos();
        Box base=p.getBoundingBox();
        for(int segment=1;segment<path.size();segment++){
            Vec3d a=path.get(segment-1),b=path.get(segment);
            Vec3d delta=b.subtract(a);
            int steps=Math.max(1,(int)Math.ceil(delta.length()*10.0));
            for(int i=1;i<=steps;i++){
                Vec3d point=a.lerp(b,(double)i/steps);
                Box swept=base.offset(point.subtract(origin));
                if(!dashBoxLoadedAndInsideBorder(w,swept))return false;
                if(w.getBlockCollisions(p,swept).iterator().hasNext())return false;
            }
        }
        return true;
    }

    private static boolean dashBoxLoadedAndInsideBorder(ServerWorld world,Box box){
        int minX=MathHelper.floor(box.minX+1.0e-4),maxX=MathHelper.floor(box.maxX-1.0e-4);
        int minY=MathHelper.floor(box.minY+1.0e-4),maxY=MathHelper.floor(box.maxY-1.0e-4);
        int minZ=MathHelper.floor(box.minZ+1.0e-4),maxZ=MathHelper.floor(box.maxZ-1.0e-4);
        for(int x=minX;x<=maxX;x++)for(int y=minY;y<=maxY;y++)for(int z=minZ;z<=maxZ;z++){
            BlockPos pos=new BlockPos(x,y,z);
            if(!world.getWorldBorder().contains(pos)||!world.isChunkLoaded(pos))return false;
        }
        return true;
    }

    private static Vec3d pointAlongPath(List<Vec3d> path,double progress){
        double total=0;
        for(int i=1;i<path.size();i++)total+=path.get(i).distanceTo(path.get(i-1));
        if(total<1.0e-5)return path.get(path.size()-1);
        double remaining=Math.max(0,Math.min(1,progress))*total;
        for(int i=1;i<path.size();i++){
            Vec3d a=path.get(i-1),b=path.get(i);
            double length=b.distanceTo(a);
            if(remaining<=length||i==path.size()-1)
                return a.lerp(b,length<1.0e-5?0:remaining/length);
            remaining-=length;
        }
        return path.get(path.size()-1);
    }

    public static void freeThrust(ServerPlayerEntity p) {
        if (p.hasVehicle() || !p.isAlive() || p.isSpectator() || !holdsDihui(p) || busy(p)) return;
        IaidoCombat.beginThrust(p);
        BladeSounds.play(p,p.getPos(),"branch_rush",.7f);
        BladePackets.pose(p,SwordDance.FREE_THRUST);
        Vec3d from=p.getPos();
        double yaw=Math.toRadians(p.getYaw());
        Vec3d direction=new Vec3d(-Math.sin(yaw),0,Math.cos(yaw));
        Vec3d start=p.getBoundingBox().getCenter();
        p.move(net.minecraft.entity.MovementType.SELF,direction.multiply(3.5));
        p.requestTeleport(p.getX(),p.getY(),p.getZ());
        Vec3d end=p.getBoundingBox().getCenter().add(direction.multiply(.85));
        var w=p.getServerWorld();
        end=w.raycast(new net.minecraft.world.RaycastContext(start,end,net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                net.minecraft.world.RaycastContext.FluidHandling.NONE,p)).getPos();
        LivingEntity hit=null;
        double nearest=Double.POSITIVE_INFINITY;
        for(var target:w.getEntitiesByClass(LivingEntity.class,new Box(start,end).expand(.45),
                e->e!=p && e.isAlive() && e.isAttackable() && !e.isSpectator() && !p.isTeammate(e))) {
            Box bounds=target.getBoundingBox().expand(.20);
            var contact=bounds.contains(start)?java.util.Optional.of(start):bounds.raycast(start,end);
            if(contact.isPresent() && contact.get().squaredDistanceTo(start)<nearest){
                nearest=contact.get().squaredDistanceTo(start);
                hit=target;
            }
        }
        boolean landed=hit!=null && iaidoHit(p,hit,DIHUI_PURSUIT_DAMAGE,true);
        String sound=BladeSounds.slashVariant(p);
        IaidoCombat.echo(p,SwordDance.FREE_THRUST,1,from,landed?hit.getBoundingBox().getCenter():end,
                direction,2.2f,0,DIHUI_PURSUIT_DAMAGE,1,landed?hit.getUuid():null,0,sound);
        BladeSounds.play(p,from,sound,.8f);
    }

    static Vec3d markOffset(float yaw,LivingEntity target){
        double radians=Math.toRadians(yaw);
        return new Vec3d(-Math.sin(radians),0,Math.cos(radians)).multiply(Math.max(3.2,target.getWidth()*.5+2.4));
    }

    private static final int CROSS_ARRIVAL=10, CROSS_START=CROSS_ARRIVAL+15, CROSS_END=CROSS_START+10, CROSS_STOW=CROSS_END+2;
    public static boolean dihuiDash(ServerPlayerEntity p,LivingEntity t){
        if(!t.isAlive()||t.isSpectator()||!t.isAttackable()||t.isTeammate(p)||t.getWorld()!=p.getWorld()||busy(p)||p.hasVehicle()||p.hasPassengers())return false;
        Hand hand=dihuiHand(p);
        if(hand==null)return false;
        Vec3d offset=markOffset(BladePlayerState.markYaw(p),t);
        Vec3d origin=t.getPos().add(offset),end=t.getPos().subtract(offset);
        var world=p.getServerWorld();
        boolean found=false;
        for(int height=0;height<=2 && !found;height++){
            for(int side=0;side<8;side++){
                Vec3d candidate=t.getPos().add(offset.rotateY(side*(float)Math.PI/4)).add(0,height,0);
                var box=p.getBoundingBox().offset(candidate.subtract(p.getPos()));
                if(world.isChunkLoaded(BlockPos.ofFloored(candidate)) && world.getWorldBorder().contains(box)
                        && !world.getBlockCollisions(p,box).iterator().hasNext()){
                    origin=candidate;
                    end=t.getPos().multiply(2).subtract(candidate).add(0,2*height,0);
                    found=true;
                    break;
                }
            }
        }
        if(!found){p.sendMessage(Text.literal("残影附近没有可站立的位置。"),true);return false;}
        IaidoCombat.cancel(p);
        boolean left=BladeHandLayout.isPhysicalLeft(p,ModItems.DI_HUI_STAR_BLADE);
        float yaw=directionYaw(end.subtract(origin));
        p.networkHandler.requestTeleport(origin.x,origin.y,origin.z,yaw,0);
        faceDimensional(p,yaw);
        BladePackets.ghost(p,origin,yaw,0);
        BladePackets.ghost(p,origin,yaw,CROSS_ARRIVAL,BladePackets.PURSUIT_CAMERA_ECHO,end.subtract(origin));
        BladeSounds.play(p,origin,"branch_rush",.9f);
        PURSUITS.put(p.getUuid(),new PendingPursuit(p,p.getWorld().getRegistryKey(),t.getUuid(),p.getInventory().selectedSlot,
                p.getStackInHand(hand),hand,p.getServerWorld().getTime(),origin,end,left,t.getPos()));
        markBusy(p,CROSS_STOW+AutoSheathTimeline.STOW_TICKS);
        BladePackets.poseSequence(p,new int[]{left?21:20,SwordDance.FREE_THRUST,SwordDance.DIHUI_STOW},
                new int[]{0,CROSS_START,CROSS_STOW});
        return true;
    }

    private static void tickPursuits(MinecraftServer server){
        for(var it=PURSUITS.entrySet().iterator();it.hasNext();){
            var a=it.next().getValue();var p=a.owner();
            if(server.getPlayerManager().getPlayer(p.getUuid())!=p||!p.isAlive()||p.isSpectator()
                    ||p.getWorld().getRegistryKey()!=a.dimension()||p.getInventory().selectedSlot!=a.slot()
                    ||p.getStackInHand(a.hand())!=a.stack()||p.hasVehicle()){
                it.remove();ACTIVE_SKILLS.remove(p.getUuid());if(p.isAlive())BladePackets.pose(p,SwordDance.CANCEL_POSE);continue;
            }
            var w=p.getServerWorld();
            long age=w.getTime()-a.start();
            if(age<=CROSS_STOW+AutoSheathTimeline.INSERT_TICK && w.getEntity(a.target()) instanceof LivingEntity locked && locked.isAlive()){
                locked.setVelocity(Vec3d.ZERO);
                if(locked.squaredDistanceTo(a.anchor())>.0001)
                    locked.requestTeleport(a.anchor().x,a.anchor().y,a.anchor().z);
            }
            Vec3d path=a.end().subtract(a.origin());
            if(age==CROSS_ARRIVAL) BladePackets.ghost(p,a.end(),directionYaw(path.negate()),CROSS_START-CROSS_ARRIVAL,-1,Vec3d.ZERO);
            if(age==CROSS_START){
                BladePackets.ghost(p,a.end(),directionYaw(path.negate()),CROSS_END-CROSS_START,-1,path.negate());
                BladeSounds.play(p,a.end(),"dihui_slash",.8f);
            }
            if(age<=CROSS_STOW+AutoSheathTimeline.STOW_TICKS){
                double progress=MathHelper.clamp((double)(age-CROSS_START)/(CROSS_END-CROSS_START),0,1);
                Vec3d wanted=a.origin().lerp(a.end(),progress);
                Vec3d pos=safeDimensionalEnd(p,wanted);
                var target=w.getEntity(a.target());
                float yaw=p.getYaw(),pitch=p.getPitch();
                if(target instanceof LivingEntity living){
                    Vec3d aim=living.getEyePos().subtract(pos.add(0,p.getStandingEyeHeight(),0));
                    if(aim.horizontalLengthSquared()>.01){
                        yaw=directionYaw(aim);
                        pitch=(float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalLength()));
                    }
                }
                if(pos.squaredDistanceTo(p.getPos())>.0001 || Math.abs(MathHelper.wrapDegrees(yaw-p.getYaw()))>.1 || Math.abs(pitch-p.getPitch())>.1)
                    p.networkHandler.requestTeleport(pos.x,pos.y,pos.z,yaw,pitch);
                faceDimensional(p,yaw);
                p.setSprinting(false);
                p.setVelocity(Vec3d.ZERO);p.velocityModified=true;
                if(age==(CROSS_START+CROSS_END)/2){
                    Vec3d center=a.origin().lerp(a.end(),.5).add(0,1,0);
                    BladePackets.trail(w,5,center,path.normalize(),2.4f,.8f,0);
                    BladePackets.trail(w,5,center,path.normalize().negate(),2.4f,-.8f,0);
                }
            }
            if(age==CROSS_STOW+AutoSheathTimeline.INSERT_TICK){
                BladeSounds.play(p,p.getPos(),"dihui_rift",.9f);
                if(w.getEntity(a.target()) instanceof LivingEntity t && validDimensionalTarget(p,t)
                        && distanceToSegment(t.getPos(),a.origin(),a.end())<=2+t.getWidth() && p.canSee(t))
                    iaidoHit(p,t,DIHUI_PURSUIT_DAMAGE,true);
            }
            if(age>=CROSS_STOW+AutoSheathTimeline.STOW_TICKS)it.remove();
        }
    }

    private record SeatedCast(ServerPlayerEntity owner,RegistryKey<World> world,Vec3d origin,long start,Hand hand,net.minecraft.item.ItemStack stack){}
    private static final Map<UUID,SeatedCast> SEATED=new HashMap<>();
    static void seatedSlash(ServerPlayerEntity p){
        Hand hand=dihuiHand(p);
        if(hand==null||!p.isOnGround()||p.hasVehicle()||p.hasPassengers()||IaidoCombat.busy(p))return;
        IaidoCombat.cancel(p);
        SEATED.put(p.getUuid(),new SeatedCast(p,p.getWorld().getRegistryKey(),p.getPos(),p.getServerWorld().getTime(),hand,p.getStackInHand(hand)));
        p.setSprinting(false);
        markBusy(p,SwordDance.SEATED_TICKS);
        BladePackets.pose(p,SwordDance.SEATED_SLASH);
    }
    private static void tickSeated(MinecraftServer server){
        for(var it=SEATED.values().iterator();it.hasNext();){
            SeatedCast cast=it.next();
            var p=cast.owner();var w=p.getServerWorld();
            long age=w.getTime()-cast.start();
            if(server.getPlayerManager().getPlayer(p.getUuid())!=p||!p.isAlive()||p.isSpectator()||p.hasVehicle()
                    ||w.getRegistryKey()!=cast.world()||p.getStackInHand(cast.hand())!=cast.stack()||p.squaredDistanceTo(cast.origin())>9){
                it.remove();ACTIVE_SKILLS.remove(p.getUuid());if(p.isAlive())BladePackets.pose(p,SwordDance.CANCEL_POSE);continue;
            }
            if(age>=SwordDance.SEATED_TICKS){it.remove();continue;}
            Vec3d anchor=cast.origin(),center=anchor.add(0,.85,0);
            if(p.squaredDistanceTo(anchor)>.0001)p.requestTeleport(anchor.x,anchor.y,anchor.z);
            p.setVelocity(Vec3d.ZERO);p.velocityModified=true;
            if(age%2==1)BladePackets.trail(w,12,center,Vec3d.ZERO,5.5f,0,(int)age);
            if(age%20!=6)continue;
            BladeSounds.play(p,center,"dihui_slash",.9f);
            for(var target:w.getEntitiesByClass(LivingEntity.class,new Box(center,center).expand(5.5),
                    t->validDimensionalTarget(p,t)&&p.canSee(t)&&t.getBoundingBox().getCenter().squaredDistanceTo(center)<=5.5*5.5))
                iaidoHit(p,target,7f,true);
        }
    }

    private static boolean validDimensionalTarget(ServerPlayerEntity p,LivingEntity target){
        return target!=null&&target!=p&&target.isAlive()&&target.isAttackable()&&!target.isSpectator()
                &&!target.isTeammate(p)&&target.getWorld()==p.getWorld()&&p.squaredDistanceTo(target)<=32*32;
    }
    private static LivingEntity spaceTarget(ServerPlayerEntity p){
        ServerWorld world=p.getServerWorld();
        UUID marked=BladePlayerState.getPending(p);
        if(marked!=null&&world.getTime()<=BladePlayerState.getPendingUntil(p)
                &&world.getEntity(marked) instanceof LivingEntity target
                &&validDimensionalTarget(p,target)&&visibleTo(p,target))return target;
        if(marked!=null)BladePlayerState.clearPending(p);
        return findDimensionalLookTarget(p,world,18.0);
    }

    /** Full 3D crosshair ray against expanded entity hitboxes; no center-distance cone approximation. */
    private static LivingEntity findDimensionalLookTarget(ServerPlayerEntity player,ServerWorld world,double range){
        Vec3d start=player.getEyePos();
        Vec3d direction=player.getRotationVec(1.0f).normalize();
        Vec3d end=start.add(direction.multiply(range));
        Box scan=player.getBoundingBox().stretch(direction.multiply(range)).expand(3.0,3.5,3.0);
        LivingEntity best=null;double bestDistance=Double.POSITIVE_INFINITY;
        for(Entity entity:world.getOtherEntities(player,scan,e->e instanceof LivingEntity)){
            if(!(entity instanceof LivingEntity target)||!validDimensionalTarget(player,target))continue;
            var intersection=target.getBoundingBox().expand(.55,.8,.55).raycast(start,end);
            if(intersection.isEmpty())continue;
            Vec3d hit=intersection.get();
            if(world.raycast(new RaycastContext(start,hit,RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE,player)).getType()!=HitResult.Type.MISS)continue;
            double distance=start.squaredDistanceTo(hit);
            if(distance<bestDistance){bestDistance=distance;best=target;}
        }
        return best;
    }

    private static boolean visibleTo(ServerPlayerEntity player,LivingEntity target){
        Vec3d start=player.getEyePos(),end=target.getBoundingBox().getCenter();
        return player.getServerWorld().raycast(new RaycastContext(start,end,RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,player)).getType()==HitResult.Type.MISS;
    }

    public static void spaceCut(ServerPlayerEntity p){
        if(!p.isAlive()||p.isSpectator()||p.hasVehicle()||p.hasPassengers()||!holdsDihui(p)||busy(p)||!ready(SPACE_NEXT,p,15*20))return;
        IaidoCombat.cancel(p);
        long seed=p.getRandom().nextLong();
        LivingEntity locked=spaceTarget(p);
        List<DimensionalEchoPlan.Plan> plans=new ArrayList<>(4);
        if(locked!=null){
            for(BladeMode mode:List.of(BladeMode.ACCELERATE,BladeMode.UNPREDICTABLE,BladeMode.CHEATING,BladeMode.REUNION)){
                if(BladePlayerState.isUnlocked(p,mode))
                    plans.add(DimensionalEchoPlan.create(mode,new Random(seed^((long)mode.ordinal()*0x9E3779B97F4A7C15L))));
            }
        }
        DimensionalSequence sequence=new DimensionalSequence(p,locked,seed,plans);
        DIMENSIONAL_CUTS.put(p.getUuid(),sequence);
        BladePackets.sync(p);
        BladePackets.dimensionalScene(p.getServerWorld(),p.getId(),sequence.startTick,sequence.preludeTicks,false);
        markBusy(p,DimensionalCutTimeline.totalDuration(sequence.preludeTicks));
        p.setVelocity(Vec3d.ZERO);p.velocityModified=true;p.setSprinting(false);
        faceDimensional(p,sequence.castYaw);
        // The real player's dimensional draw/thrust/sheath animation is deliberately
        // delayed until every unlocked branch clone has completed its own skill.
        if(sequence.preludeTicks==0){
            sequence.poseStarted=true;
            BladePackets.pose(p,22);
            BladeSounds.play(p,p.getPos(),"dimensional_kneel",1f);
        }
    }

    private static void faceDimensional(ServerPlayerEntity p,float yaw){p.setYaw(yaw);p.setBodyYaw(yaw);p.setHeadYaw(yaw);}

    /** Check the player's swept block volume, not fluid/outline or entity hitboxes. */
    private static Vec3d safeDimensionalEnd(ServerPlayerEntity p,Vec3d wanted){
        ServerWorld w=p.getServerWorld(); Vec3d from=p.getPos(),delta=wanted.subtract(from),last=from;
        int steps=Math.max(1,(int)Math.ceil(delta.length()*5));
        for(int i=1;i<=steps;i++){
            Vec3d step=delta.multiply((double)i/steps),point=from.add(step);
            Box box=p.getBoundingBox().offset(step);
            if(!w.getWorldBorder().contains(BlockPos.ofFloored(point))
                    ||!w.isChunkLoaded(BlockPos.ofFloored(point))
                    ||w.getBlockCollisions(p,box).iterator().hasNext())break;
            last=point;
        }
        return last;
    }

    private static void prepareDimensionalDash(ServerPlayerEntity p,DimensionalSequence sequence){
        ServerWorld w=p.getServerWorld(); Vec3d from=p.getPos();
        LivingEntity target=sequence.target!=null&&w.getEntity(sequence.target) instanceof LivingEntity t
                &&t.isAlive()&&p.squaredDistanceTo(t)<=32*32?t:null;
        Vec3d direction=sequence.direction;
        Vec3d wanted=from.add(direction.multiply(DimensionalCutTimeline.FREE_DASH_DISTANCE));
        sequence.field=sequence.origin;
        if(target!=null){
            Vec3d aim=target.getPos().subtract(from).multiply(1,0,1);
            if(aim.lengthSquared()>1e-5)direction=aim.normalize();
            double beyond=Math.max(DimensionalCutTimeline.TARGET_OVERTRAVEL,target.getWidth()*.5+p.getWidth()*.5+.6);
            wanted=target.getPos().add(direction.multiply(beyond));
        }
        sequence.dashStart=from;
        sequence.dashEnd=safeDimensionalEnd(p,wanted);
        sequence.dashDirection=direction;
        sequence.cutCandidate=target==null?null:target.getPos();
        sequence.passDistance=target==null?0:(target.getWidth()+p.getWidth())*.5;
    }

    private static void advanceDimensionalDash(ServerPlayerEntity p,DimensionalSequence sequence,long age){
        if(sequence.dashStopped||sequence.dashStart==null)return;
        ServerWorld w=p.getServerWorld(); Vec3d from=p.getPos();
        Vec3d wanted=sequence.dashStart.lerp(sequence.dashEnd,DimensionalCutTimeline.dashProgress(age));
        // Recheck the swept collision volume each tick (blocks may change after planning).
        Vec3d end=safeDimensionalEnd(p,wanted),delta=end.subtract(from);
        if(delta.lengthSquared()>.000001){
            p.requestTeleport(end.x,end.y,end.z);
            BladePackets.trail(w,7,from.add(0,.9,0),delta,.7f,0,0);
            boolean old=DIHUI.get();DIHUI.set(true);
            try{line(w,from.add(0,.9,0),end.add(0,.9,0),Math.max(2,Math.min(6,(int)Math.ceil(delta.length()*2))));}finally{DIHUI.set(old);}
        }
        sequence.anchor=end;
        if(sequence.cutCandidate!=null&&end.subtract(sequence.cutCandidate).dotProduct(sequence.dashDirection)>sequence.passDistance)
            sequence.field=sequence.cutCandidate;
        if(end.squaredDistanceTo(wanted)>.0001||age>=DimensionalCutTimeline.DASH_END)sequence.dashStopped=true;
    }

    /** Suspend every non-player entity in the encounter field for the complete dimensional sequence. */
    public static boolean dimensionalSuspends(ServerWorld world,Entity entity){
        if(entity instanceof LivingEntity && !(entity instanceof PlayerEntity)){
            for(var cast:PURSUITS.values()){
                if(cast.dimension().equals(world.getRegistryKey()) && cast.target().equals(entity.getUuid())
                        && world.getTime()-cast.start()<=CROSS_STOW+AutoSheathTimeline.INSERT_TICK)return true;
            }
        }
        if(DIMENSIONAL_CUTS.isEmpty()||entity==null||entity.isRemoved()||entity instanceof PlayerEntity)return false;
        for(var entry:DIMENSIONAL_CUTS.entrySet()){
            DimensionalSequence seq=entry.getValue();
            long age=world.getTime()-seq.startTick;
            if(!seq.dimension.equals(world.getRegistryKey())||!DimensionalCutTimeline.frozen(age,seq.preludeTicks))continue;
            ServerPlayerEntity owner=world.getServer().getPlayerManager().getPlayer(entry.getKey());
            if(owner==null||!owner.isAlive()||owner.isSpectator()||owner.hasVehicle()||owner.hasPassengers()
                    ||owner.getWorld()!=world||!holdsDihui(owner)||entity==owner)continue;
            if(entity.squaredDistanceTo(seq.freezeCenter)<DIMENSIONAL_CUT_RADIUS*DIMENSIONAL_CUT_RADIUS
                    ||distanceToSegment(entity.getPos(),seq.origin,seq.anchor)<=3.0)return true;
        }
        return false;
    }

    private static void applyDimensionalEchoHit(ServerPlayerEntity p,DimensionalSequence sequence,DimensionalEchoHit hit){
        if(hit.actorIndex()<0||hit.actorIndex()>=sequence.echoes.size())return;
        DimensionalEchoActor actor=sequence.echoes.get(hit.actorIndex());
        ServerWorld world=p.getServerWorld();
        if(!(world.getEntity(actor.targetUuid()) instanceof LivingEntity target)||!validDimensionalTarget(p,target))return;
        float damage=hit.damage();
        if(hit.reunion()){
            float missing=target.getMaxHealth()-target.getHealth();
            damage=REUNION_BASE_DAMAGE+Math.min(target.getMaxHealth()*.60f,missing*REUNION_MISSING_HEALTH_RATIO);
        }
        // Each fake-player actor owns its target UUID; re-resolve it at contact so moving targets are not air-swung.
        boolean landed=iaidoHit(p,target,damage,hit.dihui());
    }

    /** One burst, four separate server-side damage applications in the same tick. */
    static void dimensionalDamage(ServerPlayerEntity p,Vec3d center,double radius,float total){
        ServerWorld w=p.getServerWorld();
        for(var entity:w.getOtherEntities(p,new Box(center,center).expand(radius),e->e instanceof LivingEntity l&&l.isAlive())){
            if(!(entity instanceof LivingEntity living)||living.getBoundingBox().getCenter().squaredDistanceTo(center)>radius*radius)continue;
            for(int i=0;i<DimensionalCutTimeline.DAMAGE_SEGMENTS&&living.isAlive();i++)
                iaidoHit(p,living,DimensionalCutTimeline.segmentDamage(total),true);
        }
    }

    private static void releaseDimensionalCut(ServerPlayerEntity p,DimensionalSequence sequence){
        swingNative(p,true);
        ServerWorld w=p.getServerWorld(); Vec3d center=sequence.field.add(0,1.0,0);
        BladePackets.rift(w,center,(float)DIMENSIONAL_CUT_RADIUS,sequence.seed,90);
        BladeSounds.play(p,center,sequence.echoes.size()==4?"dihui_rift_full":"dihui_rift",1f);
        BladeSounds.play(p,p.getPos(),"dimensional_wait",.85f);
        w.spawnParticles(ParticleTypes.END_ROD,center.x,center.y,center.z,120,8.0,5.0,8.0,.035);
        w.spawnParticles(ParticleTypes.ELECTRIC_SPARK,center.x,center.y,center.z,100,9.0,6.0,9.0,.045);
        dimensionalDamage(p,center,DIMENSIONAL_CUT_RADIUS,DIMENSIONAL_CUT_DAMAGE);
        IaidoCombat.echo(p,22,DimensionalCutTimeline.RELEASE,sequence.anchor,center,horizontalLook(p),(float)DIMENSIONAL_CUT_RADIUS,0,DIMENSIONAL_CUT_DAMAGE,2,null,sequence.seed);
    }

    private static void tickDimensionalCuts(MinecraftServer server){
        for(var it=DIMENSIONAL_CUTS.entrySet().iterator();it.hasNext();){
            var entry=it.next();ServerPlayerEntity p=server.getPlayerManager().getPlayer(entry.getKey());
            DimensionalSequence sequence=entry.getValue();
            if(p==null||p.getId()!=sequence.ownerId||!p.isAlive()||p.isSpectator()||p.hasVehicle()||p.hasPassengers()||!p.getWorld().getRegistryKey().equals(sequence.dimension)||!holdsDihui(p)){
                ACTIVE_SKILLS.remove(entry.getKey());
                ServerWorld oldWorld=server.getWorld(sequence.dimension);
                if(oldWorld!=null)BladePackets.dimensionalScene(oldWorld,sequence.ownerId,sequence.startTick,sequence.preludeTicks,true);
                if(p!=null&&p.getWorld().getRegistryKey().equals(sequence.dimension))BladePackets.pose(p,SwordDance.CANCEL_POSE);
                it.remove();continue;
            }
            ServerWorld w=p.getServerWorld();long age=w.getTime()-sequence.startTick;
            for(var actor:sequence.echoes){
                var mode=actor.plan().mode();
                // Blink on each of the nine pose changes, including the first.
                long beat=age-actor.offset()-BranchChoreography.OPEN;
                if((mode==BladeMode.UNPREDICTABLE && beat>=0
                        && beat<=BranchChoreography.CUT_COUNT*BranchChoreography.CUT
                        && beat%BranchChoreography.CUT==0) ||
                        (mode==BladeMode.ACCELERATE && age==actor.offset()) ||
                        (mode==BladeMode.CHEATING && age==actor.offset()+BranchSwitchTimeline.LOCKED_DASH_START))
                    BladeSounds.play(p,p.getPos(),"branch_rush",.7f);
            }
            while(sequence.nextVisual<sequence.visuals.size()
                    &&age>=sequence.visuals.get(sequence.nextVisual).at()){
                emitDimensionalVisual(p,w,sequence,sequence.visuals.get(sequence.nextVisual++));
            }
            while(sequence.nextHit<sequence.hits.size()
                    &&age>=sequence.hits.get(sequence.nextHit).at()){
                applyDimensionalEchoHit(p,sequence,sequence.hits.get(sequence.nextHit++));
            }
            long finalAge=DimensionalCutTimeline.finalAge(age,sequence.preludeTicks);
            if(finalAge>=0&&!sequence.poseStarted){
                sequence.poseStarted=true;
                BladePackets.pose(p,22);
                BladeSounds.play(p,p.getPos(),"dimensional_kneel",1f);
            }
            if(finalAge>=DimensionalCutTimeline.DASH&&!sequence.lunged){sequence.lunged=true;BladeSounds.play(p,p.getPos(),"branch_rush",.9f);prepareDimensionalDash(p,sequence);}
            if(sequence.lunged&&!sequence.dashStopped&&finalAge<DimensionalCutTimeline.RELEASE)
                advanceDimensionalDash(p,sequence,finalAge);
            if(finalAge<DimensionalCutTimeline.END){
                if(p.getPos().squaredDistanceTo(sequence.anchor)>.025)p.requestTeleport(sequence.anchor.x,sequence.anchor.y,sequence.anchor.z);
                p.setVelocity(Vec3d.ZERO);p.velocityModified=true;p.setSprinting(false);
                // Passing through the target must never turn the actor back toward it.
                if(finalAge==0 || finalAge==DimensionalCutTimeline.SHEATH_START || finalAge==DimensionalCutTimeline.DASH || Math.abs(MathHelper.wrapDegrees(sequence.castYaw-p.getYaw()))>.1f)
                    p.networkHandler.requestTeleport(p.getX(),p.getY(),p.getZ(),sequence.castYaw,0);
                faceDimensional(p,sequence.castYaw);
            }
            if(finalAge>=DimensionalCutTimeline.RELEASE&&!sequence.released){sequence.released=true;releaseDimensionalCut(p,sequence);}
            if(finalAge>=DimensionalCutTimeline.END)it.remove();
        }
    }

    private static void slash(ServerWorld w,Vec3d c,Vec3d direction,double tilt,double radius){
        BladePackets.trail(w,DIHUI.get()?5:0,c,direction,(float)radius,(float)tilt,0);
        // Server-authored scars are independent of the local camera and render frequency.
        if(!DIHUI.get())BladePackets.trail(w,4,c,direction,(float)radius,(float)tilt,0);
    }
    private static void line(ServerWorld w,Vec3d a,Vec3d b,int n){
        var dust=DIHUI.get()?BLUE:WHITE;var core=DIHUI.get()?CORE:WHITE_CORE;
        for(int i=0;i<=n;i++){Vec3d c=a.lerp(b,(double)i/n);w.spawnParticles(dust,c.x,c.y,c.z,1,0,0,0,0);if(i%2==0)w.spawnParticles(core,c.x,c.y,c.z,1,0,0,0,0);}
    }
}
