package com.miseru.starblades;

import com.miseru.starblades.item.ModItems;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import java.util.*;

/** Authoritative click/strike/echo timeline; no client-supplied hit coordinates or damage. */
public final class IaidoCombat {
    private record Combo(ServerPlayerEntity owner,RegistryKey<World> dimension,boolean dihui,int phase,int step,boolean dual,long start,long until,long reset){}
    private record Strike(int tick,float tilt,float radius,float factor){}
    private record Pending(ServerPlayerEntity owner,RegistryKey<World> dimension,long at,int phase,Strike strike,boolean dihui){}
    private record Echo(ServerPlayerEntity owner,RegistryKey<World> dimension,long at,boolean contactOnly,int phase,int poseTick,boolean left,Vec3d origin,float yaw,Vec3d center,Vec3d direction,float radius,float tilt,float damage,int mode,UUID target,long seed,String sound,int echoIndex,long eventId,boolean lunge){}
    private static final Map<UUID,Combo> COMBOS=new HashMap<>();
    private static final List<Pending> PENDING=new ArrayList<>();
    private static final List<Echo> ECHOES=new ArrayList<>();
    private static final Map<UUID,Long> BUFFER=new HashMap<>();
    /** Server-authoritative left-button hold state for continuous Di Hui chaining. */
    private static final Set<UUID> AUTO_CHAIN_HELD=new HashSet<>();
    private IaidoCombat(){}
    static void clearServer(){
        COMBOS.clear(); PENDING.clear(); ECHOES.clear(); BUFFER.clear();
        AUTO_CHAIN_HELD.clear(); RUSHES.clear(); REPEAT_THRUST.clear();
    }
    static void forgetPlayer(UUID id){
        COMBOS.remove(id); BUFFER.remove(id); AUTO_CHAIN_HELD.remove(id);
        RUSHES.remove(id); REPEAT_THRUST.remove(id);
        PENDING.removeIf(a->a.owner.getUuid().equals(id));
        ECHOES.removeIf(a->a.owner.getUuid().equals(id));
    }
    private static long nextEvent;
    static long nextEventId(){return ++nextEvent;}
    private static boolean holds(ServerPlayerEntity p,boolean d){return BladeHandLayout.holds(p,d?ModItems.DI_HUI_STAR_BLADE:ModItems.TIAN_SHA_STAR_BLADE);}
    private static boolean holding(ServerPlayerEntity p,boolean d,int phase){return holds(p,d)&&(!(SwordDance.isNormal(phase)||AutoSheathTimeline.isStow(phase))||BladeHandLayout.selected(p)==(d?BladeStance.Role.DIHUI:BladeStance.Role.TIANSHA));}
    private static boolean valid(ServerPlayerEntity p,MinecraftServer s,RegistryKey<World> dimension){return s.getPlayerManager().getPlayer(p.getUuid())==p&&p.isAlive()&&!p.isSpectator()&&p.getWorld().getRegistryKey().equals(dimension);}
    public static boolean busy(ServerPlayerEntity p){Combo c=COMBOS.get(p.getUuid());return c!=null&&c.owner==p&&c.dimension.equals(p.getWorld().getRegistryKey())&&p.getServerWorld().getTime()<c.until;}
    /** Called only by the client's attack-key edge packets; combat decisions remain server-side. */
    public static void setAutoChainHeld(ServerPlayerEntity p,boolean held){
        UUID id=p.getUuid();
        if(held&&p.isAlive()&&!p.isSpectator()&&BladeHandLayout.selected(p)!=BladeStance.Role.NONE)
            AUTO_CHAIN_HELD.add(id);
        else AUTO_CHAIN_HELD.remove(id);
    }
    private record Rush(Combo stroke,Vec3d direction,long start){}
    private static final Map<UUID,Rush> RUSHES=new HashMap<>();
    private static final Set<UUID> REPEAT_THRUST=new HashSet<>();
    static boolean queueThrust(ServerPlayerEntity p){
        Combo combo=COMBOS.get(p.getUuid());
        if(combo==null || combo.phase!=SwordDance.FREE_THRUST || !busy(p))return false;
        REPEAT_THRUST.add(p.getUuid());
        return true;
    }
    static void beginThrust(ServerPlayerEntity p){
        long now=p.getServerWorld().getTime();
        long end=now+SwordDance.FREE_THRUST_TICKS;
        COMBOS.put(p.getUuid(),new Combo(p,p.getWorld().getRegistryKey(),true,SwordDance.FREE_THRUST,0,false,now,end,end+SwordDance.THRUST_LINK_TICKS));
    }

    static boolean dashDuringSlash(ServerPlayerEntity p){
        Combo combo=COMBOS.get(p.getUuid());
        if(combo==null || !combo.dihui || !SwordDance.isNormal(combo.phase) || !busy(p))return false;
        if(!p.hasVehicle() && !BladeSkills.busy(p)){
            double yaw=Math.toRadians(p.getYaw());
            var previous=RUSHES.get(p.getUuid());
            if(previous!=null && previous.stroke==combo)return true;
            BladeSounds.play(p,p.getPos(),"branch_rush",.65f);
            RUSHES.put(p.getUuid(),new Rush(combo,new Vec3d(-Math.sin(yaw),0,Math.cos(yaw)),p.getServerWorld().getTime()));
        }
        return true;
    }
    public static void cancel(ServerPlayerEntity p){
        REPEAT_THRUST.remove(p.getUuid());
        Combo previous=COMBOS.remove(p.getUuid());
        PENDING.removeIf(a->a.owner==p);BUFFER.remove(p.getUuid());AUTO_CHAIN_HELD.remove(p.getUuid());
        if(previous!=null&&p.isAlive()){
            boolean same=holds(p,previous.dihui)&&BladeHandLayout.selected(p)==(previous.dihui?BladeStance.Role.DIHUI:BladeStance.Role.TIANSHA);
            BladePackets.pose(p,same?(previous.dihui?SwordDance.DIHUI_STOW:SwordDance.TIANSHA_STOW):SwordDance.CANCEL_POSE);
        }
    }
    public static boolean click(ServerPlayerEntity p){
        boolean d=BladeHandLayout.selected(p)==BladeStance.Role.DIHUI;if(!d&&!holds(p,false))return false;
        if(!p.isAlive()||p.isSpectator()||BladeSkills.busy(p))return true;
        if(d && p.isSneaking()){BladeSkills.seatedSlash(p);return true;}
        if(!d && BladePlayerState.isTianshaMode(p)){BladeSkills.eraseFlurry(p);return true;}
        long now=p.getServerWorld().getTime();Combo last=COMBOS.get(p.getUuid());
        if(last!=null&&last.dihui!=d){cancel(p);last=null;}
        if(busy(p)){if(last.step==2||SwordDance.heavy(last.phase)||last.phase==SwordDance.FREE_THRUST||AutoSheathTimeline.isStow(last.phase)||last.until-now<=5)BUFFER.put(p.getUuid(),last.until+2);return true;}
        boolean dual=false; // reserve blade never becomes a second simultaneously drawn weapon
        int step=0;
        boolean continuing=last!=null&&SwordDance.isNormal(last.phase)&&last.owner==p
                &&last.dimension.equals(p.getWorld().getRegistryKey())&&last.dual==dual&&now<last.reset&&(dual||last.dihui==d);
        if(continuing)step=(last.step+1)%(d?6:4);
        boolean hunting=BladePlayerState.getAccelerate(p)==4 && BladePlayerState.getMode(p)==BladeMode.ACCELERATE;
        int phase=SwordDance.attackPhase(step,d,dual,hunting);
        start(p,SwordDance.dihui(phase),phase,step,dual);return true;
    }
    private static Strike[] normalStrikes(int phase){
        Strike[] strikes=new Strike[SwordDance.strikeCount(phase)];
        for(int i=0;i<strikes.length;i++)strikes[i]=new Strike(SwordDance.strikeTick(phase,i),SwordDance.strikeTilt(phase,i),SwordDance.radius(phase),SwordDance.strikeFactor(phase,i));
        return strikes;
    }
    private static void start(ServerPlayerEntity p,boolean d,int phase,int step,boolean dual){
        BladeSkills.cancelPendingSheath(p);
        int length=SwordDance.isNormal(phase)?SwordDance.duration(phase):switch(phase){case 23,24->14;case 25->22;case 26->32;default->27;};
        Strike[] strikes=SwordDance.isNormal(phase)?normalStrikes(phase):switch(phase){
            case 23->new Strike[]{new Strike(5,1.0f,3.5f,1f)};
            case 24->new Strike[]{new Strike(5,-.85f,3.5f,1f)};
            case 25->new Strike[]{new Strike(4,.85f,3.6f,.85f),new Strike(10,-.65f,3.8f,.85f),new Strike(15,1.35f,4.2f,1.1f)};
            case 26->new Strike[]{new Strike(7,1.2f,4.0f,1f),new Strike(12,-1.0f,4.2f,1f),new Strike(21,.22f,4.8f,1.25f)};
            default->new Strike[]{new Strike(7,1.3f,4.5f,1f),new Strike(20,.05f,6f,1.4f)};
        };
        long now=p.getServerWorld().getTime();var dim=p.getWorld().getRegistryKey();
        // The fourth stroke starts only after the last light echo has connected.
        if(d && step==2)length=Math.max(length,SwordDance.contact(phase)
                +DihuiEchoTimeline.contactOffset(phase,DihuiEchoTimeline.COUNT)+1);
        long until=now+length;
        if(!COMBOS.containsKey(p.getUuid()) || AutoSheathTimeline.isStow(COMBOS.get(p.getUuid()).phase))
            BladeSounds.play(p,p.getPos(),d?"dihui_draw":"tiansha_draw",.75f);
        COMBOS.put(p.getUuid(),new Combo(p,dim,d,phase,step,dual,now,until,until+AutoSheathTimeline.COMBO_GRACE));
        // The weapon is presented as drawn immediately. Attack contacts retain
        // their authored wind-up ticks, but no separate draw phase is inserted.
        BladePackets.pose(p,phase);
        for(Strike strike:strikes)PENDING.add(new Pending(p,dim,now+strike.tick,phase,strike,d));
    }
    /** Start a single max-speed Tian Sha burst using the normal server strike pipeline. */
    public static int accelerateFrenzy(ServerPlayerEntity p){
        int phase=SwordDance.fastPhase(0);
        start(p,false,phase,0,false);
        Combo c=COMBOS.get(p.getUuid());
        // Trigger stow at the end of the burst, rather than waiting the usual combo window.
        COMBOS.put(p.getUuid(),new Combo(c.owner,c.dimension,c.dihui,c.phase,c.step,c.dual,c.start,c.until,c.until));
        return SwordDance.duration(phase)+AutoSheathTimeline.STOW_TICKS;
    }
    public static void ultimate(ServerPlayerEntity p){if(holding(p,false,27)&&!BladeSkills.busy(p)){cancel(p);start(p,false,27,0,false);}}
    public static void tick(MinecraftServer s){
        RUSHES.entrySet().removeIf(entry->{
            Rush rush=entry.getValue();
            var player=rush.stroke.owner;
            if(COMBOS.get(entry.getKey())!=rush.stroke || !valid(player,s,rush.stroke.dimension)
                    || !holds(player,true) || player.hasVehicle())return true;
            long age=player.getServerWorld().getTime()-rush.start;
            if(age>=0 && age<5){
                double speed=age<3?.94:age==3?.64:.32;
                player.setVelocity(rush.direction.multiply(speed).add(0,player.getVelocity().y,0));
                player.velocityModified=true;
            }
            return false;
        });
        AUTO_CHAIN_HELD.removeIf(id->{ServerPlayerEntity player=s.getPlayerManager().getPlayer(id);return player==null||!player.isAlive()||player.isSpectator();});
        var it=PENDING.iterator();List<Pending> due=new ArrayList<>();
        while(it.hasNext()){var a=it.next();if(!valid(a.owner,s,a.dimension)||!holding(a.owner,a.dihui,a.phase)){it.remove();continue;}if(a.owner.getServerWorld().getTime()>=a.at){it.remove();due.add(a);}}
        for(var a:due)strike(a);
        var ei=ECHOES.iterator();List<Echo> ready=new ArrayList<>();while(ei.hasNext()){var e=ei.next();if(!valid(e.owner,s,e.dimension)){ei.remove();continue;}if(e.owner.getServerWorld().getTime()>=e.at){ei.remove();ready.add(e);}}
        for(var e:ready)replay(e);
        for(var entry:new ArrayList<>(COMBOS.entrySet())){Combo c=entry.getValue();var p=c.owner;if(!valid(p,s,c.dimension)||!holding(p,c.dihui,c.phase)||(c.dual&&!(holds(p,true)&&holds(p,false)))){cancel(p);continue;}long now=p.getServerWorld().getTime();if(AutoSheathTimeline.isStow(c.phase)){
            if(now>=c.until){COMBOS.remove(entry.getKey());Long expiry=BUFFER.remove(entry.getKey());if(expiry!=null&&now<=expiry)click(p);}continue;
        }
        if(now>=c.until){
            Long expiry=BUFFER.remove(entry.getKey());
            boolean buffered=expiry!=null&&now<=expiry;
            boolean holdingAttack = (SwordDance.isNormal(c.phase)||c.phase==SwordDance.FREE_THRUST) && AUTO_CHAIN_HELD.contains(entry.getKey()) && !BladeSkills.busy(p);
            boolean repeat=REPEAT_THRUST.remove(entry.getKey());
            if(buffered || holdingAttack){click(p);continue;}
            if(repeat && c.phase==SwordDance.FREE_THRUST){BladeSkills.freeThrust(p);continue;}
        }
        if(now>=c.reset){
            int stow=AutoSheathTimeline.stow(c.dihui);long end=now+AutoSheathTimeline.STOW_TICKS;
            BladePackets.pose(p,stow);BladeSounds.play(p,p.getPos(),"sheath_ring",.7f);
            COMBOS.put(entry.getKey(),new Combo(p,c.dimension,c.dihui,stow,0,false,now,end,end));
        }}
    }
    private static Vec3d forward(ServerPlayerEntity p){double a=Math.toRadians(p.getYaw());return new Vec3d(-Math.sin(a),0,Math.cos(a));}
    private static void strike(Pending a){
        var p=a.owner;var w=p.getServerWorld();Vec3d dir=forward(p);
        Hand attackHand=BladeHandLayout.handOf(p,a.dihui?ModItems.DI_HUI_STAR_BLADE:ModItems.TIAN_SHA_STAR_BLADE);
        if(attackHand!=null&&!SwordDance.dihuiCombo(a.phase))p.swingHand(attackHand);
        Vec3d origin=p.getPos();Vec3d center=origin.add(0,1.05,0);
        float base=a.dihui?7f:10f;
        boolean main=BladeHandLayout.matches(p.getMainHandStack(),a.dihui?ModItems.DI_HUI_STAR_BLADE:ModItems.TIAN_SHA_STAR_BLADE);
        if(main){
            var attr=p.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
            var bonus=attr.getModifier(net.minecraft.util.Identifier.of("starblades","inheritance_damage"));
            base=(float)(attr.getValue()-(bonus==null?0:bonus.value()));
        }
        float damage=base*a.strike.factor;
        float tilt=a.strike.tilt, radius=a.strike.radius;
        boolean terrain=main&&!a.dihui&&SwordDance.isNormal(a.phase)&&!BladePlayerState.isTianshaMode(p);
        Vec3d sweep=terrain?Vec3d.fromPolar(Math.clamp(p.getPitch(),-89f,89f),p.getYaw()):dir;
        visual(w,center,sweep,radius,tilt,a.dihui,a.phase);
        String sound=a.dihui?(SwordDance.heavy(a.phase)?"dihui_heavy_"+SwordDance.form(a.phase):"dihui_light_"+(1+SwordDance.form(a.phase)%2)):(a.phase==SwordDance.phase(3,false,false)?"tiansha_heavy":"tiansha_slash");
        BladeSounds.play(p,center,sound,.9f);
        area(p,center,dir,radius,damage,a.dihui,false);
        if(terrain)TianshaSweep.cut(p,center,sweep,tilt,a.strike.tick==SwordDance.strikeTick(a.phase,0));
        if(a.dihui)echo(p,a.phase,a.strike.tick,origin,center,dir,radius,tilt,damage,0,null,0,sound);
    }
    private static void visual(ServerWorld w,Vec3d c,Vec3d d,float r,float tilt,boolean dihui,int phase){
        Vec3d center=c.add(d.multiply(.8));
        BladePackets.trail(w,dihui?5:0,center,d,Math.min(r,SwordDance.heavy(phase)?3.25f:2.1f),tilt,phase);
        if(!dihui)BladePackets.trail(w,4,center,d,Math.min(r,SwordDance.heavy(phase)?3.25f:2.1f),tilt,phase);
    }
    static void area(ServerPlayerEntity p,Vec3d c,Vec3d dir,float radius,float damage,boolean d,boolean full){
        var w=p.getServerWorld();
        for(var entity:w.getOtherEntities(p,new Box(c,c).expand(radius),e->e instanceof LivingEntity l&&l.isAlive()||(!d&&BladePlayerState.isTianshaMode(p)))){
            Vec3d target=entity.getBoundingBox().getCenter(),delta=target.subtract(c);if(delta.lengthSquared()>radius*radius)continue;
            if(!full){Vec3d h=delta.multiply(1,0,1);if(h.lengthSquared()>.04&&h.normalize().dotProduct(dir)<-.18)continue;
                if(w.raycast(new RaycastContext(c,target,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,p)).getType()!=HitResult.Type.MISS)continue;}
            if(entity instanceof LivingEntity living){BladeSkills.iaidoHit(p,living,damage,d);}
            else if(!d&&BladePlayerState.isTianshaMode(p))BladeSkills.eraseEntity(p,entity);
        }
    }
    /** mode: 0 recorded sector, 1 pursuit target, 2 full dimensional field. */
    public static void echo(ServerPlayerEntity p,int phase,int poseTick,Vec3d origin,Vec3d center,Vec3d direction,float radius,float tilt,float damage,int mode,UUID target,long seed){
        echo(p,phase,poseTick,origin,center,direction,radius,tilt,damage,mode,target,seed,"dihui_slash");
    }
    static void echo(ServerPlayerEntity p,int phase,int poseTick,Vec3d origin,Vec3d center,Vec3d direction,float radius,float tilt,float damage,int mode,UUID target,long seed,String sound){
        long now=p.getServerWorld().getTime();boolean left=phase>=0&&phase<=9?false:!SwordDance.dihuiCombo(phase)&&BladeHandLayout.isPhysicalLeft(p,ModItems.DI_HUI_STAR_BLADE);
        boolean lunge=SwordDance.isNormal(phase) && SwordDance.lunge(p,now-poseTick,phase);
        for(int i=1;i<=3;i++){
            boolean combo=mode==0&&SwordDance.dihuiCombo(phase);
            if(ECHOES.size()+(combo?2:1)>2048)break;
            long eventId=nextEventId();var dimension=p.getWorld().getRegistryKey();float yaw=p.getYaw();
            if(combo){
                if(poseTick==SwordDance.contact(phase)) ECHOES.add(new Echo(p,dimension,now+DihuiEchoTimeline.startOffset(phase,i),false,phase,poseTick,left,origin,yaw,center,direction,radius,tilt,Math.scalb(damage,-i),mode,target,seed+i,sound,i,eventId,lunge));
                ECHOES.add(new Echo(p,dimension,now+DihuiEchoTimeline.contactOffset(phase,i),true,phase,poseTick,left,origin,yaw,center,direction,radius,tilt,Math.scalb(damage,-i),mode,target,seed+i,sound,i,eventId,lunge));
            }else {
                Vec3d echoOrigin=phase==SwordDance.FREE_THRUST?origin.lerp(p.getPos(),i*.24):origin;
                ECHOES.add(new Echo(p,dimension,now+i*(mode==2?6:3),false,phase,poseTick,left,echoOrigin,yaw,center,direction,radius,tilt,Math.scalb(damage,-i),mode,target,seed+i,sound,i,eventId,lunge));
            }
        }
    }
    private static void replay(Echo e){
        var p=e.owner;var w=p.getServerWorld();
        boolean combo=e.mode==0&&SwordDance.dihuiCombo(e.phase);
        if(combo&&!e.contactOnly){
            BladePackets.replay(p,e.origin,e.yaw,e.phase,0,e.left,e.eventId,e.lunge);
            return; // approach and wind-up; no damage or arc before contact
        }
        // Unpredictable sends one body per teleport. Follow-up damage and trails still resolve below.
        if(!e.contactOnly && e.mode!=2 && !(e.mode==3 && e.phase>=1 && e.phase<=9))BladePackets.replay(p,e.origin,e.yaw,e.phase,e.poseTick,e.left,e.eventId,e.lunge);
        if(combo || (e.mode!=1 && e.mode!=3 && !SwordDance.isNormal(e.phase))){
            float volume=.42f;
            if(combo && !SwordDance.heavy(e.phase)){
                volume=switch(e.echoIndex){case 1 -> .45f; case 2 -> .225f; default -> 0f;};
            }
            if(volume>0)BladeSounds.play(p,e.center,e.sound,volume);
        }
        if(e.mode==2){BladePackets.rift(w,e.center,e.radius,e.seed,90);BladeSkills.dimensionalDamage(p,e.center,e.radius,e.damage);}
        else if(e.mode==1){if(e.target!=null&&w.getEntity(e.target) instanceof LivingEntity l&&l.isAlive()&&l.getBoundingBox().getCenter().squaredDistanceTo(e.center)<=e.radius*e.radius){BladeSkills.iaidoHit(p,l,e.damage,true);}}
        else if(e.mode==3){
            visual(w,e.center,e.direction,e.radius,e.tilt,true,e.phase);
            if(w.getEntity(e.target) instanceof LivingEntity l&&l.isAlive()&&l.getBoundingBox().getCenter().squaredDistanceTo(e.center)<=e.radius*e.radius
                    &&w.raycast(new RaycastContext(e.origin.add(0,1,0),l.getBoundingBox().getCenter(),RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,p)).getType()==HitResult.Type.MISS)
                BladeSkills.iaidoHit(p,l,e.damage,true);
        }else{visual(w,e.center,e.direction,e.radius,e.tilt,true,e.phase);area(p,e.center,e.direction,e.radius,e.damage,true,false);}
    }
}
