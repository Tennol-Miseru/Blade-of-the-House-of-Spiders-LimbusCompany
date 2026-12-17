package com.miseru.starblades.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

public final class CombatMusic extends MovingSoundInstance {
    private static final Path CONFIG=FabricLoader.getInstance().getConfigDir().resolve("starblades-music.enabled");
    private static boolean enabled=readSetting();
    private static CombatMusic current;
    public static boolean playing(){return current!=null&&!current.isDone();}
    private static void playExclusive(){
        var client=MinecraftClient.getInstance();
        client.getMusicTracker().stop();
        client.getSoundManager().play(current);
    }
    private final int tier;
    private boolean awakening;
    private float peak=.8f;
    static void beginAwakening(int ticks){
        if(!enabled)return;
        clear();
        current=new CombatMusic(2);
        current.awakening=true;
        current.remaining=ticks;
        current.volume=current.peak=.49f;
        playExclusive();
    }
    static void endAwakening(){
        if(current!=null&&current.awakening){
            current.awakening=false;
            current.remaining=100;
        }
    }
    private final Object world;
    private int remaining, checkDelay=30, retries;
    private CombatMusic(int tier){
        super(SoundEvent.of(Identifier.of("starblades","branch_music"+tier)),SoundCategory.MUSIC,SoundInstance.createRandom());
        this.tier=tier;
        world=MinecraftClient.getInstance().world;
        relative=true;
        repeat=true;
        attenuationType=SoundInstance.AttenuationType.NONE;
        volume=.8f;
    }
    private static boolean readSetting(){
        try{return !Files.exists(CONFIG)||!"false".equalsIgnoreCase(Files.readString(CONFIG).trim());}
        catch(IOException e){return true;}
    }
    static Text label(){return Text.literal("背景音乐  "+(enabled?"开":"关"));}
    static void toggle(){
        enabled=!enabled;
        if(!enabled)clear();
        try{Files.writeString(CONFIG,Boolean.toString(enabled));}
        catch(IOException e){System.err.println("[StarBlades] "+e.getMessage());}
    }
    public static void start(int unlocks,int duration){
        if(!enabled || unlocks<2)return;
        int tier=unlocks>=4?4:2;
        if(current==null || current.isDone() || !MinecraftClient.getInstance().getSoundManager().isPlaying(current) || current.tier!=tier || current.world!=MinecraftClient.getInstance().world){
            clear();
            current=new CombatMusic(tier);
            current.remaining=duration+200;
            playExclusive();
            System.out.println("[StarBlades] Space cut music started, tier "+tier);
        }
        current.remaining=duration+200;
    }
    public static void checkPlayback(MinecraftClient client){
        if(current==null || client.isPaused())return;
        if(current.world!=client.world || client.player==null || !client.player.isAlive()){clear();return;}
        if(--current.checkDelay>0)return;
        current.checkDelay=30;
        if(client.getSoundManager().isPlaying(current)){current.retries=0;return;}
        if(current.remaining<=0 || current.retries>=2){clear();return;}
        float peak=current.peak;
        int left=current.remaining, tier=current.tier, attempt=current.retries+1;
        clear();
        current=new CombatMusic(tier);
        current.awakening=EgoStage.active();
        current.volume=current.peak=peak;
        current.remaining=left;
        current.retries=attempt;
        System.err.println("[StarBlades] Retrying space cut music, tier "+tier);
        playExclusive();
    }
    public static void combat(){
        if(current!=null&&!current.awakening)current.remaining=Math.max(current.remaining,200);
    }
    public static void clear(){
        if(current!=null){
            current.setDone();
            MinecraftClient.getInstance().getSoundManager().stop(current);
            current=null;
        }
    }
    @Override public void tick(){
        var client=MinecraftClient.getInstance();
        if(client.world!=world || client.player==null || !client.player.isAlive() || this!=current){
            setDone();
        }else if(awakening){
            if(--remaining<=0&&!EgoStage.active())endAwakening();
        }else if(--remaining>=0){
            volume=Math.min(peak,volume+.04f);
        }else{
            volume=Math.max(0,volume-peak/60);
            if(volume<=0)setDone();
        }
        if(isDone() && current==this)current=null;
    }
}
