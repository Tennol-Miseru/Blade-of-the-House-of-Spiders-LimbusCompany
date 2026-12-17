package com.miseru.starblades;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundCategory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import java.util.Map;
import java.util.HashMap;
public final class BladeSounds {
    private static final Map<String,SoundEvent> SOUNDS=new HashMap<>();
    static String slashVariant(ServerPlayerEntity player){
        return "dihui_slash_"+(1+player.getRandom().nextInt(4));
    }
    public static void init(){for(String key:new String[]{"branch_rush","branch_hunt","branch_change","branch_wave","branch_reunion","dihui_rift","dihui_rift_full","dihui_light_1","dihui_light_2","dihui_heavy_1","dihui_heavy_2","dihui_heavy_3","dihui_ring","sheath_ring","dihui_heavy","dihui_draw","dihui_charge","dihui_slash","dihui_slash_1","dihui_slash_2","dihui_slash_3","dihui_slash_4","dimensional_kneel","dimensional_wait","dimensional_break","dihui_thrust","tiansha_draw","tiansha_slash","tiansha_heavy"}){
        Identifier id=Identifier.of("starblades",key);SOUNDS.put(key,Registry.register(Registries.SOUND_EVENT,id,SoundEvent.of(id)));}}
    public static void play(ServerPlayerEntity owner,Vec3d pos,String key,float volume){
        SoundEvent event=SOUNDS.get(key);
        if(event==null)return;
        ServerPlayNetworking.send(owner,new BladePackets.LocalBladeSound(key+"_local",Math.min(volume,1f),1f));
        owner.getServerWorld().playSound(owner,pos.x,pos.y,pos.z,event,SoundCategory.PLAYERS,volume,1f);
    }
}
