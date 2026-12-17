package com.miseru.starblades.client;

import com.miseru.starblades.BladePackets;
import com.miseru.starblades.DimensionalCutTimeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.Map;

/** Grade the completed world frame, after world shaders and before HUD elements. */
public final class DimensionalSkylight {
    private static final Map<Integer, BladePackets.DimensionalScene> scenes = new HashMap<>();
    private static ClientWorld world;

    private DimensionalSkylight() {}

    public static void clear() {
        world = null;
        scenes.clear();
    }

    public static void receive(BladePackets.DimensionalScene event) {
        ClientWorld current = MinecraftClient.getInstance().world;
        if (current != world) clear();
        world = current;
        if (world == null) return;
        var previous = scenes.get(event.owner());
        if (event.cancelled()) {
            if (previous != null && previous.startTick() == event.startTick()) scenes.remove(event.owner());
        } else if (previous == null || event.startTick() >= previous.startTick()) {
            scenes.put(event.owner(), event);
        }
    }

    public static float kneel(int owner,float delta) {
        if(BladeAnimations.currentPhase(owner)==com.miseru.starblades.SwordDance.SEATED_SLASH){
            float age=BladeAnimations.phaseAge(owner,delta);
            return MathHelper.clamp(Math.min(age,com.miseru.starblades.SwordDance.SEATED_TICKS-age)/4f,0f,1f);
        }
        if(world==null || world!=MinecraftClient.getInstance().world) return 0;
        var cast=scenes.get(owner);
        if(cast==null) return 0;
        float age=(world.getTime()-cast.startTick())+delta;
        float k=MathHelper.clamp(age < cast.preludeTicks() ? age/4 : 0,0,1);
        return k*k*(3-2*k);
    }

    public static float strength(float partialTick) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (world != client.world) clear();
        float strength=BladeAnimations.pursuitLight(partialTick);
        if (scenes.isEmpty()) return strength;
        long now = world.getTime();

        var iterator = scenes.values().iterator();
        while (iterator.hasNext()) {
            var scene = iterator.next();
            float age = (now - scene.startTick()) + partialTick;
            float remaining = scene.preludeTicks() + DimensionalCutTimeline.SHEATH_START - age;
            if (remaining <= 0) iterator.remove();
            else strength = Math.max(strength, MathHelper.clamp(Math.min(age / 4f, remaining / 4f), 0f, 1f));
        }
        return strength;
    }

    public static void mist(MinecraftClient client) {
        if (client.isPaused() || strength(0) <= 0 || client.world == null) return;
        var camera = client.gameRenderer.getCamera().getPos();
        var random = client.world.random;
        for (int i = 0; i < 5; i++) {
            double angle = random.nextDouble() * Math.PI * 2, radius = 5 + random.nextDouble() * 17;
            client.world.addParticle(net.minecraft.particle.ParticleTypes.SOUL_FIRE_FLAME,
                    camera.x + radius*Math.cos(angle), camera.y - 2 + random.nextDouble()*10,
                    camera.z + radius*Math.sin(angle), 0, .015, 0);
        }
    }
}
