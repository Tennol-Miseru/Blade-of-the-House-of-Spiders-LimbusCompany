package com.miseru.starblades.client;

import com.miseru.starblades.AutoSheathTimeline;
import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.BladePackets;
import com.miseru.starblades.BladeStance;
import com.miseru.starblades.ReunionJumpTimeline;
import com.miseru.starblades.BranchChoreography;
import com.miseru.starblades.BranchSwitchTimeline;
import com.miseru.starblades.DimensionalCutTimeline;
import com.miseru.starblades.SwordDance;
import com.miseru.starblades.combat.choreography.LegacyMotionTiming;
import com.miseru.starblades.item.ModItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.util.Hand;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Authoritative client phase clock for weapon presentation and native model actions.
 * Player poses are applied by dedicated model adapters (DihuiComboPose/FuriosoPose);
 * ordinary attacks still use Minecraft's native swingHand() pipeline.
 */
public final class BladeAnimations {
    private static final Map<Integer,PlaybackState> PLAYBACK=new HashMap<>();
    private static final Map<Integer,Long> DRAWN_UNTIL=new HashMap<>();
    private static final Map<Integer,BladeStance.Role> LAST_ROLE=new HashMap<>();
    private static final Map<UUID,Long> LAST_SEQUENCE=new HashMap<>();
    private static Object world;
    private static PlaybackState bufferedCut;
    public static void noteAttack(){
        var player=MinecraftClient.getInstance().player;
        if(player==null)return;
        var state=PLAYBACK.get(player.getId());
        if(state!=null && SwordDance.heavy(state.phase))bufferedCut=state;
    }
    public static void drawHeavyTiming(net.minecraft.client.gui.DrawContext ctx,float delta){
        var c=MinecraftClient.getInstance();
        var state=PLAYBACK.get(c.player.getId());
        if(state==null || !SwordDance.heavy(state.phase))return;
        float age=phaseAge(c.player.getId(),delta);
        boolean queued=bufferedCut==state || c.options.attackKey.isPressed();
        int x=c.getWindow().getScaledWidth()/2-15,y=c.getWindow().getScaledHeight()-55;
        ctx.fill(x-1,y-1,x+31,y+3,0x9903091A);
        int filled=Math.round(30*Math.clamp(age/SwordDance.duration(state.phase),0f,1f));
        ctx.fill(x,y,x+filled,y+2,queued?0xFF84EAFF:0xFF345CE6);
        for(int i=1;i<=3;i++){
            int contact=SwordDance.contact(state.phase)+com.miseru.starblades.DihuiEchoTimeline.contactOffset(state.phase,i);
            int mark=x+Math.round(30f*contact/SwordDance.duration(state.phase));
            ctx.fill(mark,y-1,mark+1,y+3,age>=contact?0xFFFFFFFF:0xFF7686AB);
        }
    }
    private static net.minecraft.client.option.Perspective savedPerspective;
    private static boolean isPursuit(int[] phases){
        return phases!=null && phases.length==3 && (phases[0]==20||phases[0]==21) && phases[1]==SwordDance.FREE_THRUST && phases[2]==SwordDance.DIHUI_STOW;
    }
    public static boolean pursuitLocked(){
        var player=MinecraftClient.getInstance().player;
        var state=player==null?null:PLAYBACK.get(player.getId());
        return state!=null && isPursuit(state.phases);
    }

    static float pursuitLight(float delta){
        var client=MinecraftClient.getInstance();
        if(!pursuitLocked())return 0;
        var state=PLAYBACK.get(client.player.getId());
        float age=client.world.getTime()-state.startTick+delta;
        return Math.clamp(Math.min(age,state.offsets[2]-age)/4f,0f,1f);
    }

    private static void cinematic(boolean enable){
        var options=MinecraftClient.getInstance().options;
        if(enable && savedPerspective==null && options.getPerspective().isFirstPerson()){
            savedPerspective=options.getPerspective();
            options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
        }else if(!enable && savedPerspective!=null){
            options.setPerspective(savedPerspective);
            savedPerspective=null;
        }
    }

    private BladeAnimations(){}

    private static boolean hasTiansha(AbstractClientPlayerEntity player){
        return BladeHandLayout.available(player,ModItems.TIAN_SHA_STAR_BLADE);
    }
    private static boolean hasDihui(AbstractClientPlayerEntity player){
        return BladeHandLayout.available(player,ModItems.DI_HUI_STAR_BLADE);
    }

    public static void receive(BladePackets.Pose packet){
        MinecraftClient client=MinecraftClient.getInstance();
        if(client.world==null)return;
        resetForWorld(client.world);
        if(!(client.world.getEntityById(packet.owner()) instanceof AbstractClientPlayerEntity player))return;
        int phase=packet.phase();
        if(phase==SwordDance.CANCEL_POSE){
            clearPlayer(packet.owner(),player==client.player);
            return;
        }
        if(phase==28||phase<0||phase>SwordDance.MAX_PHASE||!acceptSequence(player.getUuid(),packet.sequence()))return;
        PlaybackState state=new PlaybackState(packet.sequence(),packet.startTick(),phase,null,null,0);
        PLAYBACK.put(packet.owner(),state);
        rememberRole(player,phase);
        updateSheathClock(packet.owner(),phase,packet.startTick(),null,null);
        if(player==client.player) cinematic(phase==SwordDance.SEATED_SLASH);
        if(phase==0&&player==client.player)TianshaCinematicCamera.start(packet.owner(),packet.startTick());
        else if(player==client.player&&TianshaCinematicCamera.active())TianshaCinematicCamera.stopAction();
        if(phase==22&&player==client.player)TianshaCinematicCamera.startDimensionalCut(packet.owner(),packet.startTick());
    }

    public static void receive(BladePackets.PoseSequence packet){
        MinecraftClient client=MinecraftClient.getInstance();
        if(client.world==null)return;
        resetForWorld(client.world);
        if(!(client.world.getEntityById(packet.owner()) instanceof AbstractClientPlayerEntity player))return;
        int[] phases=packet.phases(),offsets=packet.offsets();
        if(phases.length==0||phases.length!=offsets.length||phases.length>16)return;
        for(int i=0;i<phases.length;i++){
            if(phases[i]==28||phases[i]==SwordDance.CANCEL_POSE||phases[i]<0||phases[i]>SwordDance.MAX_PHASE||offsets[i]<0)return;
            if(i>0&&offsets[i]<=offsets[i-1])return;
        }
        if(!acceptSequence(player.getUuid(),packet.sequence()))return;
        long elapsed=Math.max(0L,client.world.getTime()-packet.startTick());
        int stage=stageAt(offsets,elapsed);
        if(elapsed>=offsets[offsets.length-1]+phaseDuration(phases[phases.length-1]))return;
        PlaybackState state=new PlaybackState(packet.sequence(),packet.startTick(),phases[stage],phases,offsets,stage);
        PLAYBACK.put(packet.owner(),state);
        int rolePhase=state.phase==SwordDance.BRANCH_IDLE&&stage>0?phases[stage-1]:state.phase;
        rememberRole(player,rolePhase);
        updateSheathClock(packet.owner(),state.phase,packet.startTick(),phases,offsets);
        if(player==client.player) cinematic(isPursuit(phases));
        if(phases[0]==0&&player==client.player)TianshaCinematicCamera.start(packet.owner(),packet.startTick());
        else if(player==client.player&&TianshaCinematicCamera.active())TianshaCinematicCamera.stopAction();
        if(phases[0]==22&&player==client.player)TianshaCinematicCamera.startDimensionalCut(packet.owner(),packet.startTick());
        if(phases[0]==SwordDance.DIHUI_DRAW&&phases.length>1&&phases[1]==0&&player==client.player)
            TianshaCinematicCamera.stopAction();
    }

    private static boolean acceptSequence(UUID owner,long sequence){
        long previous=LAST_SEQUENCE.getOrDefault(owner,0L);
        if(sequence<=previous)return false;
        LAST_SEQUENCE.put(owner,sequence);
        return true;
    }

    private static int stageAt(int[] offsets,long elapsed){
        int stage=0;
        for(int i=1;i<offsets.length;i++){
            if(elapsed>=offsets[i])stage=i;
            else break;
        }
        return stage;
    }

    private static int phaseDuration(int phase){
        if(phase==SwordDance.SEATED_SLASH)return SwordDance.SEATED_TICKS;
        if(AutoSheathTimeline.isDraw(phase))return AutoSheathTimeline.DRAW_TICKS;
        if(AutoSheathTimeline.isStow(phase))return AutoSheathTimeline.STOW_TICKS;
        if(phase==SwordDance.TIANSHA_READY)return BranchSwitchTimeline.READY_LENGTH;
        if(phase==SwordDance.BRANCH_IDLE)return AutoSheathTimeline.COMBO_GRACE;
        if(SwordDance.isNormal(phase))return SwordDance.duration(phase);
        if(phase==0)return BranchChoreography.OPEN;
        if(phase>=1&&phase<=8)return BranchChoreography.CUT;
        if(phase==9)return BranchChoreography.FINISH;
        if(phase==12||phase==13)return BranchChoreography.WAVE;
        if(phase==14||phase==15)return BranchChoreography.DASH_LENGTH;
        if(phase==16)return 15;
        if(phase==17)return 10;
        if(phase==18||phase==19)return 18;
        if(phase==SwordDance.ERASE_DASH)return SwordDance.duration(phase);
        if(phase==SwordDance.FREE_THRUST)return SwordDance.FREE_THRUST_TICKS;
        if(phase==22)return DimensionalCutTimeline.END;
        if(phase==37)return ReunionJumpTimeline.ACTION_TICKS;
        if(phase==SwordDance.HUNT_DOWNSLASH)return 8;
        if(phase==10)return AutoSheathTimeline.DRAW_TICKS;
        if(phase==11)return AutoSheathTimeline.STOW_TICKS;
        if(LegacyMotionTiming.supports(phase))return LegacyMotionTiming.duration(phase);
        if(phase==SwordDance.CANCEL_POSE)return 1;
        return 6;
    }

    private static void updateSheathClock(int owner,int phase,long startTick,int[] phases,int[] offsets){
        if(BranchSwitchTimeline.isTransition(phase)&&!AutoSheathTimeline.isDraw(phase)){
            DRAWN_UNTIL.remove(owner);
            return;
        }
        if(phase==SwordDance.IAIDO_STOW){
            DRAWN_UNTIL.put(owner,startTick+8);
            return;
        }
        if(AutoSheathTimeline.isDraw(phase)||phases!=null&&phases.length>0&&AutoSheathTimeline.isDraw(phases[0])){
            long expiry=startTick+AutoSheathTimeline.DRAW_TICKS;
            if(phases!=null&&offsets!=null){
                for(int i=0;i<phases.length;i++)if(SwordDance.isNormal(phases[i]))
                    expiry=startTick+offsets[i]+SwordDance.duration(phases[i])+AutoSheathTimeline.COMBO_GRACE;
                if(phases[phases.length-1]==27)
                    expiry=startTick+offsets[offsets.length-1]+27+AutoSheathTimeline.COMBO_GRACE;
            }
            DRAWN_UNTIL.put(owner,expiry);
            return;
        }
        if(SwordDance.isNormal(phase))
            DRAWN_UNTIL.put(owner,startTick+phaseDuration(phase)+AutoSheathTimeline.COMBO_GRACE);
        else if(phase==SwordDance.FREE_THRUST)
            DRAWN_UNTIL.put(owner,startTick+SwordDance.FREE_THRUST_TICKS+SwordDance.THRUST_LINK_TICKS);
        else DRAWN_UNTIL.remove(owner);
    }

    private static void rememberRole(AbstractClientPlayerEntity player,int phase){
        BladeStance.Role selected=BladeHandLayout.selected(player);
        BladeStance.Role fallback=(phase==42||phase==17)?selected:LAST_ROLE.getOrDefault(player.getId(),selected);
        LAST_ROLE.put(player.getId(),BladeStance.choose(BladeStance.phaseRole(phase,fallback),hasDihui(player),hasTiansha(player)));
    }

    private static boolean validPhase(AbstractClientPlayerEntity player,int phase){
        boolean hasT=hasTiansha(player),hasD=hasDihui(player);
        boolean valid=switch(phase){
            case 0,1,2,3,4,5,6,7,8,9,17,SwordDance.BRANCH_IDLE->hasD;
            case 27,SwordDance.ERASE_DASH->hasT;
            case 10,11->true;
            case 42,43->hasT||hasD;
            case SwordDance.SEATED_SLASH,SwordDance.FREE_THRUST,SwordDance.DIHUI_STOW,SwordDance.DIHUI_DRAW->hasD;
            case SwordDance.TIANSHA_STOW,SwordDance.TIANSHA_DRAW,SwordDance.TIANSHA_READY->hasT;
            case 12,13,14,15,16,18,19,20,21,22,25,26,37,SwordDance.HUNT_DOWNSLASH->hasD;
            case 23,24->hasT||hasD;
            default->SwordDance.isDual(phase)?hasD&&hasT:
                    SwordDance.isNormal(phase)?(SwordDance.dihui(phase)?hasD:hasT):hasT;
        };
        if(SwordDance.isNormal(phase)&&!SwordDance.isDual(phase))
            valid=valid&&BladeStance.phaseRole(phase,BladeHandLayout.selected(player))==BladeHandLayout.selected(player);
        return valid;
    }

    public static void tick(MinecraftClient client){
        resetForWorld(client.world);
        if(client.world==null)return;
        long now=client.world.getTime();
        // Do not call clearPlayer() from inside removeIf(): clearPlayer() also
        // mutates PLAYBACK and causes HashMap's iterator to throw
        // ConcurrentModificationException. This iterator owns all removals.
        var iterator=PLAYBACK.entrySet().iterator();
        while(iterator.hasNext()){
            var entry=iterator.next();
            int id=entry.getKey();
            PlaybackState state=entry.getValue();
            if(!(client.world.getEntityById(id) instanceof AbstractClientPlayerEntity player)){
                iterator.remove();
                if(client.player!=null && id==client.player.getId()) cinematic(false);
                DRAWN_UNTIL.remove(id);
                LAST_ROLE.remove(id);
                if(client.player!=null&&client.player.getId()==id)TianshaCinematicCamera.stopAction();
                continue;
            }
            if(!player.isAlive()||!validPhase(player,state.phase)){
                iterator.remove();
                if(client.player!=null && id==client.player.getId()) cinematic(false);
                DRAWN_UNTIL.remove(id);
                LAST_ROLE.remove(id);
                if(player==client.player)TianshaCinematicCamera.stopAction();
                continue;
            }
            state.advance(now);
            if(player==client.player && (state.phase==22 || isPursuit(state.phases))){
                player.setBodyYaw(player.getYaw());
                player.setHeadYaw(player.getYaw());
            }
            rememberRole(player,state.phase);
            if(now>=state.endTick()){
                boolean branchReturn=state.isBranchReturn();
                iterator.remove();
                if(client.player!=null && id==client.player.getId()) cinematic(false);
                if(branchReturn){DRAWN_UNTIL.remove(id);LAST_ROLE.remove(id);}
                if(player==client.player&&state.phase==22)TianshaCinematicCamera.stopAction();
            }
        }
    }

    private static void clearPlayer(int id,boolean local){
        PLAYBACK.remove(id);DRAWN_UNTIL.remove(id);LAST_ROLE.remove(id);
        if(local)cinematic(false);
        if(local)TianshaCinematicCamera.stopAction();
    }

    public static void clear(){
        cinematic(false);
        bufferedCut=null;
        PLAYBACK.clear();DRAWN_UNTIL.clear();LAST_ROLE.clear();LAST_SEQUENCE.clear();world=null;
        TianshaCinematicCamera.stop();
    }

    private static void resetForWorld(Object currentWorld){
        if(world!=currentWorld){
            cinematic(false);
        bufferedCut=null;
        PLAYBACK.clear();DRAWN_UNTIL.clear();LAST_ROLE.clear();LAST_SEQUENCE.clear();
            TianshaCinematicCamera.stopAction();
            world=currentWorld;
        }
    }

    public static BladeStance.Role activeRole(AbstractClientPlayerEntity player){
        PlaybackState state=PLAYBACK.get(player.getId());
        BladeStance.Role selected=BladeHandLayout.selected(player);
        if(state==null){
            MinecraftClient client=MinecraftClient.getInstance();
            if(client.world!=null&&client.world.getTime()<=DRAWN_UNTIL.getOrDefault(player.getId(),Long.MIN_VALUE))
                return BladeStance.choose(LAST_ROLE.getOrDefault(player.getId(),selected),hasDihui(player),hasTiansha(player));
            return selected;
        }
        BladeStance.Role fallback=(state.phase==42||state.phase==17)?selected:LAST_ROLE.getOrDefault(player.getId(),selected);
        return BladeStance.choose(BladeStance.phaseRole(state.phase,fallback),hasDihui(player),hasTiansha(player));
    }

    public static Item activeBlade(AbstractClientPlayerEntity player){
        return switch(activeRole(player)){
            case DIHUI->ModItems.DI_HUI_STAR_BLADE;
            case TIANSHA->ModItems.TIAN_SHA_STAR_BLADE;
            default->null;
        };
    }

    /** First- and third-person weapon presentation share this server-authored draw clock. */
    public static boolean isBladeDrawn(AbstractClientPlayerEntity player,Item blade){
        if(DimensionalSkylight.kneel(player.getId(),0)>0 || currentPhase(player.getId())==SwordDance.SEATED_SLASH)return false;
        if(!BladeHandLayout.available(player,blade)||BladeHandLayout.managed(player)&&activeBlade(player)!=blade)return false;
        MinecraftClient client=MinecraftClient.getInstance();
        if(client.world==null)return false;
        PlaybackState state=PLAYBACK.get(player.getId());
        if(state!=null){
            long stageStart=state.startTick+(state.offsets==null?0:state.offsets[state.stageIndex]);
            long age=Math.max(0,client.world.getTime()-stageStart);
            if(AutoSheathTimeline.isDraw(state.phase)||AutoSheathTimeline.isStow(state.phase))
                return AutoSheathTimeline.drawnDuringTransition(state.phase,age);
            if(state.phase==SwordDance.TIANSHA_READY)return false;
            if(state.phase==22)return age<DimensionalCutTimeline.SHEATH_COMPLETE;
            if(state.phase==18||state.phase==19)return true;
            return true;
        }
        return client.world.getTime()<=DRAWN_UNTIL.getOrDefault(player.getId(),Long.MIN_VALUE);
    }

    public static boolean supportSaya(AbstractClientPlayerEntity player){
        Item active=activeBlade(player);
        return (BladeHandLayout.managed(player)||SwordDance.dihuiCombo(currentPhase(player.getId()))
                ||FuriosoPose.active(currentPhase(player.getId()))||HuntPose.active(currentPhase(player.getId()))
                ||currentPhase(player.getId())==22||DihuiHoldPose.active(player))
                &&active!=null&&isBladeDrawn(player,active);
    }

    public static float phaseAge(int id,float tickDelta){
        PlaybackState state=PLAYBACK.get(id);var c=MinecraftClient.getInstance();
        if(state==null||c.world==null)return 0;
        return Math.max(0,c.world.getTime()-state.startTick-(state.offsets==null?0:state.offsets[state.stageIndex])+tickDelta);
    }
    public static int currentPhase(int id){
        PlaybackState state=PLAYBACK.get(id);
        return state==null?-1:state.phase;
    }
    public static long strokeStart(int id){
        PlaybackState s=PLAYBACK.get(id);
        return s==null ? 0 : s.startTick+(s.offsets==null ? 0 : s.offsets[s.stageIndex]);
    }
    public static long currentSequence(int id){
        PlaybackState state=PLAYBACK.get(id);
        return state==null?0L:state.sequence;
    }
    public static int currentTrailStage(int id){
        PlaybackState state=PLAYBACK.get(id);
        return state==null?-1:state.stageIndex;
    }
    public static boolean isPlaying(int id){return PLAYBACK.containsKey(id);}

    public static boolean trails(int id,Hand hand){
        PlaybackState state=PLAYBACK.get(id);
        if(state==null)return false;
        MinecraftClient client=MinecraftClient.getInstance();
        if(client.world==null||!(client.world.getEntityById(id) instanceof AbstractClientPlayerEntity player))return false;
        int phase=state.phase;
        if(SwordDance.isSheathTransition(phase))return false;
        double age=client.world.getTime()-state.startTick-(state.offsets==null?0:state.offsets[state.stageIndex]);
        if(phase==SwordDance.ERASE_DASH)return SwordDance.trailActive(phase,(long)age)
                && BladePresentation.isBladeHand(player,hand,ModItems.TIAN_SHA_STAR_BLADE);
        if(HuntPose.active(phase))return HuntPose.trailActive((float)age);
        if(LegacyMotionTiming.supports(phase)){
            if(!LegacyMotionTiming.active(phase,age))return false;
            if(phase==20||phase==21)return BladePresentation.isBladeHand(player,hand,ModItems.DI_HUI_STAR_BLADE);
            if(phase==27)return BladePresentation.isBladeHand(player,hand,ModItems.TIAN_SHA_STAR_BLADE);
            return hand==Hand.MAIN_HAND&&(BladePresentation.isBladeHand(player,hand,ModItems.DI_HUI_STAR_BLADE)
                    ||BladePresentation.isBladeHand(player,hand,ModItems.TIAN_SHA_STAR_BLADE));
        }
        if(SwordDance.isNormal(phase))
            return SwordDance.trailActive(phase,client.world.getTime()-state.startTick-(state.offsets==null?0:state.offsets[state.stageIndex]))
                    &&BladePresentation.isBladeHand(player,hand,SwordDance.dihui(phase)?ModItems.DI_HUI_STAR_BLADE:ModItems.TIAN_SHA_STAR_BLADE);
        long stageElapsed=client.world.getTime()-state.startTick-(state.offsets==null?0:state.offsets[state.stageIndex]);
        if(!BranchChoreography.trailActive(phase,stageElapsed))return false;
        boolean tianshaPhase=phase==27;
        boolean dihuiPhase=phase==14||phase==15||phase==9||phase==16||phase==22||phase==37||phase==0||(phase>=1&&phase<=8)||phase==12||phase==13
                ||phase==18||phase==19||phase==20||phase==21;
        return tianshaPhase&&BladePresentation.isBladeHand(player,hand,ModItems.TIAN_SHA_STAR_BLADE)
                ||dihuiPhase&&BladePresentation.isBladeHand(player,hand,ModItems.DI_HUI_STAR_BLADE);
    }

    private static final class PlaybackState {
        final long sequence,startTick;
        final int[] phases,offsets;
        int phase,stageIndex;
        PlaybackState(long sequence,long startTick,int phase,int[] phases,int[] offsets,int stageIndex){
            this.sequence=sequence;this.startTick=startTick;this.phase=phase;
            this.phases=phases==null?null:phases.clone();this.offsets=offsets==null?null:offsets.clone();this.stageIndex=stageIndex;
        }
        boolean isBranchReturn(){return phases!=null&&phases[phases.length-1]==SwordDance.TIANSHA_READY;}
        long endTick(){
            return phases==null?startTick+phaseDuration(phase):
                    startTick+offsets[offsets.length-1]+phaseDuration(phases[phases.length-1]);
        }
        void advance(long worldTick){
            if(phases==null||offsets==null)return;
            int next=stageAt(offsets,Math.max(0L,worldTick-startTick));
            if(next!=stageIndex){stageIndex=next;phase=phases[next];}
        }
    }
}
