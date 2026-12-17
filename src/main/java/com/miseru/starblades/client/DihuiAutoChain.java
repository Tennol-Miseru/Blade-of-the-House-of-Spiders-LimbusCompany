package com.miseru.starblades.client;

import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.BladePackets;
import com.miseru.starblades.BladeStance;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import java.util.UUID;

/**
 * Converts a held left mouse button into a server-side Di Hui combo hold state.
 * The client sends only press/release edges; the server advances each completed
 * four-hit phase, so packet latency cannot skip or duplicate combo segments.
 */
public final class DihuiAutoChain {
    private static UUID owner;
    private static Object world;
    private static boolean active;

    private DihuiAutoChain() {}

    public static void tick(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            if (active && ClientPlayNetworking.canSend(BladePackets.Action.ID))
                ClientPlayNetworking.send(new BladePackets.Action(9));
            active = false;
            owner = null;
            world = null;
            return;
        }

        UUID currentOwner = client.player.getUuid();
        boolean worldChanged = world != null && world != client.world;
        boolean ownerChanged = owner != null && !owner.equals(currentOwner);
        if ((worldChanged || ownerChanged) && active && ClientPlayNetworking.canSend(BladePackets.Action.ID)) {
            ClientPlayNetworking.send(new BladePackets.Action(9));
            active = false;
        }
        if (worldChanged || ownerChanged) owner = null;
        world = client.world;

        boolean shouldHold = client.currentScreen == null
                && !client.player.isSpectator()
                && client.options.attackKey.isPressed()
                && BladeHandLayout.selected(client.player) != BladeStance.Role.NONE;

        if (!ClientPlayNetworking.canSend(BladePackets.Action.ID)) return;
        if (shouldHold && !active) {
            ClientPlayNetworking.send(new BladePackets.Action(8));
            active = true;
            owner = currentOwner;
        } else if (!shouldHold && active) {
            ClientPlayNetworking.send(new BladePackets.Action(9));
            active = false;
            owner = currentOwner;
        } else if (!shouldHold) {
            owner = currentOwner;
        }
    }

    public static void clear() {
        owner = null;
        world = null;
        active = false;
    }
}
