package com.miseru.starblades;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import com.miseru.starblades.item.ModItems;
import com.miseru.starblades.data.SpiderNestDamageConfig;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;

public final class BladePackets {
    public record LocalBladeSound(String key,float volume,float pitch) implements CustomPayload {
        public static final Id<LocalBladeSound> ID=new Id<>(Identifier.of("starblades","local_blade_sound"));
        public static final PacketCodec<RegistryByteBuf,LocalBladeSound> CODEC=new PacketCodec<>() {
            public LocalBladeSound decode(RegistryByteBuf b){return new LocalBladeSound(b.readString(64),b.readFloat(),b.readFloat());}
            public void encode(RegistryByteBuf b,LocalBladeSound p){b.writeString(p.key(),64);b.writeFloat(p.volume());b.writeFloat(p.pitch());}
        };
        public Id<LocalBladeSound> getId(){return ID;}
    }
    public record SpiderPanel(int attack,int health,int weapon,boolean requireIntegration,boolean open) implements CustomPayload {
        public static final Id<SpiderPanel> ID=new Id<>(Identifier.of("starblades","spider_panel"));
        public static final PacketCodec<RegistryByteBuf,SpiderPanel> CODEC=new PacketCodec<>(){
            public SpiderPanel decode(RegistryByteBuf b){return new SpiderPanel(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readBoolean());}
            public void encode(RegistryByteBuf b,SpiderPanel p){b.writeVarInt(p.attack);b.writeVarInt(p.health);b.writeVarInt(p.weapon);b.writeBoolean(p.requireIntegration);b.writeBoolean(p.open);}
        };
        public Id<SpiderPanel> getId(){return ID;}
    }
    public static void spiderPanel(ServerPlayerEntity p,boolean open){
        ServerPlayNetworking.send(p,new SpiderPanel(Math.round(SpiderNestDamageConfig.getAttackMultiplier()*10),
                Math.round(SpiderNestDamageConfig.getHealthMultiplier()*10),Math.round(SpiderNestDamageConfig.getWeaponMultiplier()*10),SpiderNestDamageConfig.requiresIntegration(),open));
    }
    public static final int REQUIRE_LINK=46, FREE_BRANCHES=47;
    public static final int WHEEL_SELECTION = 16;
    public record State(int erosion, int mode, int stacks, int unlocks, int selectionMask, boolean sheath, boolean ultimate) implements CustomPayload {
        public static final Id<State> ID = new Id<>(Identifier.of("starblades", "state"));
        public static final PacketCodec<RegistryByteBuf, State> CODEC = new PacketCodec<>() {
            public State decode(RegistryByteBuf b) { return new State(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readBoolean()); }
            public void encode(RegistryByteBuf b, State s) { b.writeVarInt(s.erosion); b.writeVarInt(s.mode); b.writeVarInt(s.stacks); b.writeVarInt(s.unlocks); b.writeVarInt(s.selectionMask); b.writeBoolean(s.sheath); b.writeBoolean(s.ultimate); }
        };
        public Id<State> getId() { return ID; }
    }
    public record Action(int kind) implements CustomPayload {
        public static final Id<Action> ID = new Id<>(Identifier.of("starblades", "action"));
        public static final PacketCodec<RegistryByteBuf, Action> CODEC = new PacketCodec<>() {
            public Action decode(RegistryByteBuf b) { return new Action(b.readVarInt()); }
            public void encode(RegistryByteBuf b, Action a) { b.writeVarInt(a.kind); }
        };
        public Id<Action> getId() { return ID; }
    }
    public static final int PURSUIT_CAMERA_ECHO=-2, DIHUI_MARK_USE=38, DIHUI_COMBO_DASH=39;
    public record Ghost(int owner, double x, double y, double z, float yaw, int lifetime,int target,double dx,double dy,double dz) implements CustomPayload {
        public static final Id<Ghost> ID = new Id<>(Identifier.of("starblades", "ghost"));
        public static final PacketCodec<RegistryByteBuf, Ghost> CODEC = new PacketCodec<>() {
            public Ghost decode(RegistryByteBuf b) { return new Ghost(b.readVarInt(),b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat(),b.readVarInt(),b.readVarInt(),b.readDouble(),b.readDouble(),b.readDouble()); }
            public void encode(RegistryByteBuf b, Ghost g) { b.writeVarInt(g.owner); b.writeDouble(g.x); b.writeDouble(g.y); b.writeDouble(g.z); b.writeFloat(g.yaw); b.writeVarInt(g.lifetime);b.writeVarInt(g.target);b.writeDouble(g.dx);b.writeDouble(g.dy);b.writeDouble(g.dz); }
        };
        public Id<Ghost> getId() { return ID; }
    }
    public record Replay(int owner,double x,double y,double z,float yaw,int phase,int poseTick,boolean left,long eventId,boolean lunge) implements CustomPayload {
        public static final Id<Replay> ID=new Id<>(Identifier.of("starblades","replay"));
        public static final PacketCodec<RegistryByteBuf,Replay> CODEC=new PacketCodec<>(){
            public Replay decode(RegistryByteBuf b){return new Replay(b.readVarInt(),b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat(),b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readLong(),b.readBoolean());}
            public void encode(RegistryByteBuf b,Replay a){b.writeVarInt(a.owner);b.writeDouble(a.x);b.writeDouble(a.y);b.writeDouble(a.z);b.writeFloat(a.yaw);b.writeVarInt(a.phase);b.writeVarInt(a.poseTick);b.writeBoolean(a.left);b.writeLong(a.eventId);b.writeBoolean(a.lunge);}
        }; public Id<Replay> getId(){return ID;}
    }
    public static void replay(ServerPlayerEntity p,Vec3d pos,float yaw,int phase,int poseTick,boolean left,long eventId){
        replay(p,pos,yaw,phase,poseTick,left,eventId,false);
    }
    public static void replay(ServerPlayerEntity p,Vec3d pos,float yaw,int phase,int poseTick,boolean left,long eventId,boolean lunge){
        var packet=new Replay(p.getId(),pos.x,pos.y,pos.z,yaw,phase,poseTick,left,eventId,lunge);
        for(var viewer:p.getServerWorld().getPlayers())if(viewer.squaredDistanceTo(pos)<96*96&&ServerPlayNetworking.canSend(viewer,Replay.ID))ServerPlayNetworking.send(viewer,packet);
    }
    /** One translucent actor clone replaying an unlocked branch skill before the real dimensional thrust. */
    public record DimensionalEcho(
            int owner, long eventId, int branchId, int targetEntityId, long sceneStart, long startTick,
            double x, double y, double z, float yaw, boolean left,
            double targetX,double targetY,double targetZ,float targetWidth,
            int[] phases, int[] offsets, int duration
    ) implements CustomPayload {
        public static final Id<DimensionalEcho> ID = new Id<>(Identifier.of("starblades", "dimensional_echo"));
        public static final PacketCodec<RegistryByteBuf, DimensionalEcho> CODEC = new PacketCodec<>() {
            public DimensionalEcho decode(RegistryByteBuf b) {
                int owner=b.readVarInt(); long eventId=b.readLong(); int branchId=b.readVarInt();
                int targetEntityId=b.readVarInt(); long sceneStart=b.readLong(); long startTick=b.readLong();
                double x=b.readDouble(),y=b.readDouble(),z=b.readDouble(); float yaw=b.readFloat(); boolean left=b.readBoolean();
                double targetX=b.readDouble(),targetY=b.readDouble(),targetZ=b.readDouble();float targetWidth=b.readFloat();
                int duration=b.readVarInt(), count=b.readVarInt();
                if(count<1||count>10)throw new IllegalArgumentException("Invalid dimensional echo phase count: "+count);
                int[] phases=new int[count], offsets=new int[count];
                for(int i=0;i<count;i++){phases[i]=b.readVarInt();offsets[i]=b.readVarInt();}
                return new DimensionalEcho(owner,eventId,branchId,targetEntityId,sceneStart,startTick,x,y,z,yaw,left,targetX,targetY,targetZ,targetWidth,phases,offsets,duration);
            }
            public void encode(RegistryByteBuf b, DimensionalEcho p) {
                b.writeVarInt(p.owner);b.writeLong(p.eventId);b.writeVarInt(p.branchId);b.writeVarInt(p.targetEntityId);b.writeLong(p.sceneStart);b.writeLong(p.startTick);
                b.writeDouble(p.x);b.writeDouble(p.y);b.writeDouble(p.z);b.writeFloat(p.yaw);b.writeBoolean(p.left);
                b.writeDouble(p.targetX);b.writeDouble(p.targetY);b.writeDouble(p.targetZ);b.writeFloat(p.targetWidth);
                b.writeVarInt(p.duration);b.writeVarInt(p.phases.length);
                for(int i=0;i<p.phases.length;i++){b.writeVarInt(p.phases[i]);b.writeVarInt(p.offsets[i]);}
            }
        };
        public DimensionalEcho {
            phases=phases.clone();offsets=offsets.clone();
            if(eventId<=0||branchId<1||branchId>4||targetEntityId< -1||startTick<0||!Double.isFinite(x)||!Double.isFinite(y)
                    ||!Double.isFinite(z)||!Float.isFinite(yaw)||duration<1||duration>200
                    ||!Double.isFinite(targetX)||!Double.isFinite(targetY)||!Double.isFinite(targetZ)||!Float.isFinite(targetWidth)||targetWidth<=0
                    ||phases.length<1||phases.length>10||phases.length!=offsets.length)
                throw new IllegalArgumentException("Invalid dimensional echo");
            int previous=-1;
            for(int i=0;i<phases.length;i++){
                if(phases[i]<0||phases[i]>SwordDance.MAX_PHASE||offsets[i]<0||offsets[i]<=previous||offsets[i]>=duration)
                    throw new IllegalArgumentException("Invalid dimensional echo phase timeline");
                previous=offsets[i];
            }
        }
        @Override public int[] phases(){return phases.clone();}
        @Override public int[] offsets(){return offsets.clone();}
        public Id<DimensionalEcho> getId(){return ID;}
    }

    public static void dimensionalEcho(ServerPlayerEntity p,long eventId,int branchId,int targetEntityId,long sceneStart,long startTick,Vec3d origin,
                                       float yaw,boolean left,Vec3d targetPos,float targetWidth,int[] phases,int[] offsets,int duration){
        var packet=new DimensionalEcho(p.getId(),eventId,branchId,targetEntityId,sceneStart,startTick,origin.x,origin.y,origin.z,yaw,left,targetPos.x,targetPos.y,targetPos.z,targetWidth,phases,offsets,duration);
        for(var viewer:p.getServerWorld().getPlayers())
            if((viewer==p||viewer.squaredDistanceTo(origin)<96*96)&&ServerPlayNetworking.canSend(viewer,DimensionalEcho.ID))
                ServerPlayNetworking.send(viewer,packet);
    }

    /** Authoritative cinematic clock. A cancellation refers to exactly the original cast. */
    public record DimensionalScene(int owner,long startTick,int preludeTicks,boolean cancelled,int unlocks) implements CustomPayload {
        public static final Id<DimensionalScene> ID=new Id<>(Identifier.of("starblades","dimensional_scene"));
        public static final PacketCodec<RegistryByteBuf,DimensionalScene> CODEC=new PacketCodec<>() {
            public DimensionalScene decode(RegistryByteBuf b){return new DimensionalScene(b.readVarInt(),b.readLong(),b.readVarInt(),b.readBoolean(),b.readVarInt());}
            public void encode(RegistryByteBuf b,DimensionalScene p){b.writeVarInt(p.owner());b.writeLong(p.startTick());b.writeVarInt(p.preludeTicks());b.writeBoolean(p.cancelled());b.writeVarInt(p.unlocks());}
        };
        public DimensionalScene {
            if(startTick<0||preludeTicks<0||preludeTicks>204)throw new IllegalArgumentException("Invalid scene clock");
        }
        public Id<DimensionalScene> getId(){return ID;}
    }
    public static void dimensionalScene(net.minecraft.server.world.ServerWorld world,int owner,long startTick,int preludeTicks,boolean cancelled){
        int unlocks=!cancelled && world.getEntityById(owner) instanceof ServerPlayerEntity caster
                ? BladePlayerState.unlockedCount(caster) : 0;
        var packet=new DimensionalScene(owner,startTick,preludeTicks,cancelled,unlocks);
        for(var viewer:world.getPlayers())
            if(ServerPlayNetworking.canSend(viewer,DimensionalScene.ID))
                ServerPlayNetworking.send(viewer,packet);
    }

    public record Wear(int owner,int state) implements CustomPayload {
        public static final Id<Wear> ID=new Id<>(Identifier.of("starblades","wear"));
        public static final PacketCodec<RegistryByteBuf,Wear> CODEC=new PacketCodec<>(){
            public Wear decode(RegistryByteBuf b){return new Wear(b.readVarInt(),b.readVarInt());}
            public void encode(RegistryByteBuf b,Wear w){b.writeVarInt(w.owner);b.writeVarInt(w.state);}
        };
        public Id<Wear> getId(){return ID;}
    }
    public record Pose(int owner, int phase, long sequence, long startTick) implements CustomPayload {
        public static final Id<Pose> ID = new Id<>(Identifier.of("starblades", "pose"));
        public static final PacketCodec<RegistryByteBuf, Pose> CODEC = new PacketCodec<>() {
            public Pose decode(RegistryByteBuf b) {
                return new Pose(b.readVarInt(), b.readVarInt(), b.readLong(), b.readLong());
            }
            public void encode(RegistryByteBuf b, Pose p) {
                b.writeVarInt(p.owner); b.writeVarInt(p.phase); b.writeLong(p.sequence); b.writeLong(p.startTick);
            }
        };
        public Id<Pose> getId() { return ID; }
    }
    /** Server-authored action phase timeline used for weapon presentation and trail timing; player motion stays vanilla. */
    public record PoseSequence(int owner, long sequence, long startTick, int[] phases, int[] offsets) implements CustomPayload {
        public static final Id<PoseSequence> ID = new Id<>(Identifier.of("starblades", "pose_sequence"));
        public static final PacketCodec<RegistryByteBuf, PoseSequence> CODEC = new PacketCodec<>() {
            public PoseSequence decode(RegistryByteBuf b) {
                int owner = b.readVarInt();
                long sequence = b.readLong();
                long startTick = b.readLong();
                int count = b.readVarInt();
                if (count < 1 || count > 16) throw new IllegalArgumentException("Invalid StarBlades pose sequence length: " + count);
                int[] phases = new int[count];
                int[] offsets = new int[count];
                for (int i = 0; i < count; i++) { phases[i] = b.readVarInt(); offsets[i] = b.readVarInt(); }
                return new PoseSequence(owner, sequence, startTick, phases, offsets);
            }
            public void encode(RegistryByteBuf b, PoseSequence p) {
                b.writeVarInt(p.owner); b.writeLong(p.sequence); b.writeLong(p.startTick);
                b.writeVarInt(p.phases.length);
                for (int i = 0; i < p.phases.length; i++) { b.writeVarInt(p.phases[i]); b.writeVarInt(p.offsets[i]); }
            }
        };
        public PoseSequence {
            phases = phases.clone();
            offsets = offsets.clone();
            if (phases.length != offsets.length || phases.length < 1 || phases.length > 16)
                throw new IllegalArgumentException("Invalid StarBlades pose sequence");
        }
        @Override public int[] phases() { return phases.clone(); }
        @Override public int[] offsets() { return offsets.clone(); }
        public Id<PoseSequence> getId() { return ID; }
    }
    /** Server-authored large-area dimensional fracture. */
    public record Rift(double x,double y,double z,float radius,long seed,int duration) implements CustomPayload {
        public static final Id<Rift> ID=new Id<>(Identifier.of("starblades","rift"));
        public static final PacketCodec<RegistryByteBuf,Rift> CODEC=new PacketCodec<>(){
            public Rift decode(RegistryByteBuf b){return new Rift(b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat(),b.readLong(),b.readVarInt());}
            public void encode(RegistryByteBuf b,Rift r){b.writeDouble(r.x);b.writeDouble(r.y);b.writeDouble(r.z);b.writeFloat(r.radius);b.writeLong(r.seed);b.writeVarInt(r.duration);}
        };
        public Id<Rift> getId(){return ID;}
    }
    /** Server-authored visual geometry; clients never send these packets. */
    public record Trail(int kind, double x,double y,double z,double dx,double dy,double dz,float radius,float tilt,int phase) implements CustomPayload {
        public static final Id<Trail> ID=new Id<>(Identifier.of("starblades","trail"));
        public static final PacketCodec<RegistryByteBuf,Trail> CODEC=new PacketCodec<>() {
            public Trail decode(RegistryByteBuf b){return new Trail(b.readVarInt(),b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat(),b.readFloat(),b.readVarInt());}
            public void encode(RegistryByteBuf b,Trail t){b.writeVarInt(t.kind);b.writeDouble(t.x);b.writeDouble(t.y);b.writeDouble(t.z);b.writeDouble(t.dx);b.writeDouble(t.dy);b.writeDouble(t.dz);b.writeFloat(t.radius);b.writeFloat(t.tilt);b.writeVarInt(t.phase);}
        };
        public Id<Trail> getId(){return ID;}
    }
    public static void trail(net.minecraft.server.world.ServerWorld world,int kind,Vec3d center,Vec3d direction,float radius,float tilt,int phase){
        var packet=new Trail(kind,center.x,center.y,center.z,direction.x,direction.y,direction.z,radius,tilt,phase);
        for(var viewer:world.getPlayers())if(viewer.squaredDistanceTo(center)<96*96&&ServerPlayNetworking.canSend(viewer,Trail.ID))ServerPlayNetworking.send(viewer,packet);
    }
    /** Entity UUIDs currently carrying client-side accumulating Di Hui scars. Server-thread confined. */
    private static final Set<UUID> ACTIVE_TARGET_SCARS=new HashSet<>();
    /** Full stack count is synchronized; the client caps only the number of rendered marks. */
    public record TargetScar(int targetId,UUID targetUuid,int count,int seed,double x,double y,double z,float yaw,boolean clear) implements CustomPayload {
        public static final Id<TargetScar> ID=new Id<>(Identifier.of("starblades","target_scar"));
        public static final PacketCodec<RegistryByteBuf,TargetScar> CODEC=new PacketCodec<>(){
            public TargetScar decode(RegistryByteBuf b){return new TargetScar(b.readVarInt(),b.readUuid(),b.readVarInt(),b.readVarInt(),b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat(),b.readBoolean());}
            public void encode(RegistryByteBuf b,TargetScar s){b.writeVarInt(s.targetId);b.writeUuid(s.targetUuid);b.writeVarInt(s.count);b.writeVarInt(s.seed);b.writeDouble(s.x);b.writeDouble(s.y);b.writeDouble(s.z);b.writeFloat(s.yaw);b.writeBoolean(s.clear);}
        };
        public Id<TargetScar> getId(){return ID;}
    }
    /** Synchronize the full authoritative Di Hui scar count; the renderer displays at most five. */
    public static void targetScar(net.minecraft.server.world.ServerWorld world,LivingEntity target,int count){
        if(target==null||!target.isAlive()||target.isRemoved()||count<=0)return;
        Vec3d c=target.getBoundingBox().getCenter();ACTIVE_TARGET_SCARS.add(target.getUuid());
        int stableSeed=target.getUuid().hashCode();
        var packet=new TargetScar(target.getId(),target.getUuid(),count,stableSeed,c.x,c.y,c.z,target.getYaw(),false);
        for(var viewer:world.getPlayers())if(viewer.squaredDistanceTo(c)<96*96&&ServerPlayNetworking.canSend(viewer,TargetScar.ID))ServerPlayNetworking.send(viewer,packet);
    }
    public static void clearTargetScar(net.minecraft.server.world.ServerWorld world,LivingEntity target){
        if(!ACTIVE_TARGET_SCARS.remove(target.getUuid()))return;
        Vec3d c=target.getBoundingBox().getCenter();
        var packet=new TargetScar(target.getId(),target.getUuid(),0,target.getUuid().hashCode(),c.x,c.y,c.z,target.getYaw(),true);
        for(var viewer:world.getPlayers())if(ServerPlayNetworking.canSend(viewer,TargetScar.ID))ServerPlayNetworking.send(viewer,packet);
    }
    public static void clearTargetScars(){ACTIVE_TARGET_SCARS.clear();POSE_SEQUENCES.clear();}
    public static void rift(net.minecraft.server.world.ServerWorld world,Vec3d center,float radius,long seed,int duration){
        var packet=new Rift(center.x,center.y,center.z,radius,seed,duration);
        for(var viewer:world.getPlayers())if(viewer.squaredDistanceTo(center)<128*128&&ServerPlayNetworking.canSend(viewer,Rift.ID))ServerPlayNetworking.send(viewer,packet);
    }
    public static void init() {
        PayloadTypeRegistry.playS2C().register(Replay.ID,Replay.CODEC);
        PayloadTypeRegistry.playS2C().register(DimensionalEcho.ID,DimensionalEcho.CODEC);
        PayloadTypeRegistry.playS2C().register(DimensionalScene.ID,DimensionalScene.CODEC);
        PayloadTypeRegistry.playS2C().register(Rift.ID,Rift.CODEC);
        PayloadTypeRegistry.playS2C().register(Trail.ID,Trail.CODEC);
        PayloadTypeRegistry.playS2C().register(TargetScar.ID,TargetScar.CODEC);
        PayloadTypeRegistry.playS2C().register(Pose.ID, Pose.CODEC);
        PayloadTypeRegistry.playS2C().register(PoseSequence.ID, PoseSequence.CODEC);
        PayloadTypeRegistry.playS2C().register(Wear.ID,Wear.CODEC);
        PayloadTypeRegistry.playS2C().register(LocalBladeSound.ID,LocalBladeSound.CODEC);
        PayloadTypeRegistry.playS2C().register(SpiderPanel.ID,SpiderPanel.CODEC);
        PayloadTypeRegistry.playS2C().register(State.ID, State.CODEC);
        PayloadTypeRegistry.playS2C().register(Ghost.ID, Ghost.CODEC);
        PayloadTypeRegistry.playC2S().register(Action.ID, Action.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Action.ID, (a,c) -> c.server().execute(() -> {
            var p = c.player();
            if (!p.isAlive() || p.isSpectator()) return;
            if(a.kind==REQUIRE_LINK||a.kind==FREE_BRANCHES){
                if(!p.isHolding(ModItems.SPIDER_NEST_SUFFERING))return;
                SpiderNestDamageConfig.setRequireIntegration(a.kind==REQUIRE_LINK);
                for(var online:c.server().getPlayerManager().getPlayerList()){
                    sync(online);
                    if(ServerPlayNetworking.canSend(online,SpiderPanel.ID))spiderPanel(online,false);
                }
                return;
            }
            if((a.kind>=32 && a.kind<=37)||(a.kind>=40 && a.kind<=45)){
                if(p.isHolding(ModItems.SPIDER_NEST_SUFFERING)){
                    int action=a.kind>=40?a.kind-8:a.kind;
                    float delta=(action%2==0?-1:1)*(a.kind>=40?1f:.1f);
                    if(action<34)SpiderNestDamageConfig.adjustAttack(delta);else if(action<36)SpiderNestDamageConfig.adjustHealth(delta);else SpiderNestDamageConfig.adjustWeapon(delta);
                    spiderPanel(p,false);
                }
                return;
            }
            if(a.kind==DIHUI_COMBO_DASH){
                if(p.getMainHandStack().isOf(ModItems.DI_HUI_STAR_BLADE))IaidoCombat.dashDuringSlash(p);
                return;
            }
            if(a.kind==DIHUI_MARK_USE){
                if(BladeHandLayout.managed(p) && !BladeHandLayout.usesBranchWheel(p)
                        && BladeHandLayout.holds(p,ModItems.DI_HUI_STAR_BLADE)) BladeCombat.useDihui(p);
                return;
            }
            if(a.kind==8){IaidoCombat.setAutoChainHeld(p,true);return;}
            if(a.kind==9){IaidoCombat.setAutoChainHeld(p,false);return;}
            boolean t = BladeHandLayout.holds(p,ModItems.TIAN_SHA_STAR_BLADE);
            boolean d = BladeHandLayout.holds(p,ModItems.DI_HUI_STAR_BLADE);
            if (a.kind == 1 && t) {
                boolean enabled = BladePlayerState.toggleTianshaMode(p);
                p.sendMessage(net.minecraft.text.Text.literal(enabled ? "§c【将你抹去，也将我抹去】" : "§7天杀模式：已关闭。"), true);
                sync(p);
            }
            if (a.kind == 2 && d) BladeSkills.spaceCut(p);
            if (a.kind == 3 && (t||d)) IaidoCombat.click(p);
            // Action 4 retired: old clients cannot move weapons into a sheath.
            if (a.kind == 4) return;
            int selection = a.kind - WHEEL_SELECTION;
            if (selection >= 0 && selection < BladeMode.values().length)
                BladePlayerState.selectTiansha(p, BladeMode.values()[selection]);
        }));
    }
    public static void refreshCombat(ServerPlayerEntity p){
        if(ServerPlayNetworking.canSend(p,LocalBladeSound.ID))
            ServerPlayNetworking.send(p,new LocalBladeSound("combat_refresh",0,1));
    }
    public static void sync(ServerPlayerEntity p) {
        if (ServerPlayNetworking.canSend(p,State.ID)) ServerPlayNetworking.send(p, new State(
                BladePlayerState.getErosion(p), BladePlayerState.tianshaSelection(p).ordinal(),
                BladePlayerState.getAccelerate(p), BladePlayerState.unlockedCount(p), BladePlayerState.selectionMask(p),
                BladePlayerState.isSheathActive(p), BladePlayerState.isTianshaMode(p)));
    }
    private static final Map<UUID, Long> POSE_SEQUENCES = new HashMap<>();

    private static long nextPoseSequence(ServerPlayerEntity player) {
        return POSE_SEQUENCES.merge(player.getUuid(), 1L, Long::sum);
    }

    public static void cleanupPoseSequences(net.minecraft.server.MinecraftServer server) {
        POSE_SEQUENCES.keySet().removeIf(uuid -> server.getPlayerManager().getPlayer(uuid) == null);
    }

    public static void pose(ServerPlayerEntity p, int phase) {
        var packet = new Pose(p.getId(), phase, nextPoseSequence(p), p.getServerWorld().getTime());
        for (var viewer : p.getServerWorld().getPlayers()) {
            if (viewer.squaredDistanceTo(p) < 4096 && ServerPlayNetworking.canSend(viewer, Pose.ID))
                ServerPlayNetworking.send(viewer, packet);
        }
    }

    public static void poseSequence(ServerPlayerEntity p, int[] phases, int[] offsets) {
        if (phases == null || offsets == null || phases.length != offsets.length || phases.length < 1 || phases.length > 16)
            throw new IllegalArgumentException("Invalid StarBlades pose sequence");
        var packet = new PoseSequence(p.getId(), nextPoseSequence(p), p.getServerWorld().getTime(), phases, offsets);
        for (var viewer : p.getServerWorld().getPlayers()) {
            if (viewer.squaredDistanceTo(p) < 4096 && ServerPlayNetworking.canSend(viewer, PoseSequence.ID))
                ServerPlayNetworking.send(viewer, packet);
        }
    }
    public static void wear(ServerPlayerEntity p){
        var packet=new Wear(p.getId(),SheathStorage.wear(p) | BladeHandLayout.storedBladeMask(p) | (SheathStorage.carriesRenketsuen(p)?16:0));
        for(var viewer:p.getServerWorld().getPlayers())if(viewer.squaredDistanceTo(p)<4096&&ServerPlayNetworking.canSend(viewer,Wear.ID))ServerPlayNetworking.send(viewer,packet);
    }
    public static void ghost(ServerPlayerEntity p, Vec3d pos, float yaw, int life) {
        ghost(p,pos,yaw,life,-1,Vec3d.ZERO);
    }
    public static void ghost(ServerPlayerEntity p,Vec3d pos,float yaw,int life,int target,Vec3d offset){
        var g = new Ghost(p.getId(),pos.x,pos.y,pos.z,yaw,life,target,offset.x,offset.y,offset.z);
        for (var viewer : p.getServerWorld().getPlayers()) if (viewer.squaredDistanceTo(pos)<4096 && ServerPlayNetworking.canSend(viewer,Ghost.ID)) ServerPlayNetworking.send(viewer,g);
    }
}
