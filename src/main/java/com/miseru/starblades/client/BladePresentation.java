package com.miseru.starblades.client;

import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.BladeStance;
import com.miseru.starblades.SwordDance;
import com.miseru.starblades.item.ModItems;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;

import java.util.Map;
import java.util.HashMap;
import java.util.UUID;

/**
 * The single source of truth for what each physical hand displays.
 *
 * The actual weapon item remains in the inventory. The renderer may present it
 * in the dominant hand, or present only its integrated saya in the support hand.
 */
public final class BladePresentation {
    private static final Map<UUID, ItemStack[]> MAIN_PROXIES = new HashMap<>();
    private static final Map<UUID, ItemStack[]> SUPPORT_PROXIES = new HashMap<>();

    private BladePresentation() {}

    public static ItemStack stack(AbstractClientPlayerEntity player, Hand hand) {
        int phase=BladeAnimations.currentPhase(player.getId());
        if(phase==com.miseru.starblades.SwordDance.SEATED_SLASH || DimensionalSkylight.kneel(player.getId(),0)>0)
            return BladeHandLayout.isLeft(player,hand)?ItemStack.EMPTY:visualStack(player,ModItems.DI_HUI_STAR_BLADE);
        if (idleCarry(player)) {
            ItemStack held = player.getStackInHand(hand);
            Item blade = roleOf(held);
            if (blade == null) return held;
            if (hand != Hand.MAIN_HAND) return ItemStack.EMPTY;
            return held;
        }
        if(com.miseru.starblades.AutoSheathTimeline.isStow(phase)) {
            Item blade=BladeAnimations.activeBlade(player);
            if(blade!=null){
                if(!BladeHandLayout.isLeft(player,hand))return visualStack(player,blade);
                return BladeAnimations.isBladeDrawn(player,blade)?proxy(player,blade,true):ItemStack.EMPTY;
            }
        }
        if(phase==22&&BladeHandLayout.available(player,ModItems.DI_HUI_STAR_BLADE)){
            boolean sheathed=!BladeAnimations.isBladeDrawn(player,ModItems.DI_HUI_STAR_BLADE);
            // The sword stays in the right hand throughout the sheathing motion.
            // Before the sheath click, the left hand carries only the saya; after
            // the click, both Geo bones are rendered together in the right hand.
            Hand bladeHand=BladeHandLayout.handForSide(player,false);
            if(hand==bladeHand)return visualStack(player,ModItems.DI_HUI_STAR_BLADE);
            if(!sheathed&&hand==BladeHandLayout.handForSide(player,true))
                return proxy(player,ModItems.DI_HUI_STAR_BLADE,true);
            return ItemStack.EMPTY;
        }
        if(dihuiAction(player,phase)
                && BladeHandLayout.available(player,ModItems.DI_HUI_STAR_BLADE)){
            return BladeHandLayout.isLeft(player,hand)?proxy(player,ModItems.DI_HUI_STAR_BLADE,true)
                    :visualStack(player,ModItems.DI_HUI_STAR_BLADE);
        }
        if (!BladeHandLayout.managed(player)) {
            ItemStack actual = player.getStackInHand(hand);
            return actual;
        }

        Item active = BladeAnimations.activeBlade(player);
        if (active == null) return player.getStackInHand(hand);

        if (hand == bladeHand(player)) return visualStack(player, active);

        if (hand != bladeHand(player)
                && BladeAnimations.isBladeDrawn(player, active)
                && BladeAnimations.supportSaya(player)) {
            return proxy(player, active, true);
        }

        return ItemStack.EMPTY;
    }


    static boolean idleCarry(AbstractClientPlayerEntity player) {
        if (BladeAnimations.currentPhase(player.getId()) >= 0) return false;
        Item active = BladeAnimations.activeBlade(player);
        return active == null || !BladeAnimations.isBladeDrawn(player, active);
    }

    public static boolean loadedInHand(AbstractClientPlayerEntity player, Hand hand) {
        Item blade = roleOf(stack(player, hand));
        return blade != null && !BladeAnimations.isBladeDrawn(player, blade);
    }

    private static boolean dihuiAction(AbstractClientPlayerEntity player,int phase){
        if(phase==SwordDance.BRANCH_IDLE)return BladeAnimations.activeRole(player)==BladeStance.Role.DIHUI;
        if(phase==17||phase==23||phase==24)return BladeAnimations.activeRole(player)==com.miseru.starblades.BladeStance.Role.DIHUI;
        return phase==22||phase==SwordDance.DIHUI_STOW||SwordDance.dihuiCombo(phase)||FuriosoPose.active(phase)||ReunionPose.active(phase)
                ||HuntPose.active(phase)||ImportedSkillPose.dihuiPhase(phase);
    }

    private static Hand bladeHand(AbstractClientPlayerEntity player){
        int phase=BladeAnimations.currentPhase(player.getId());
        if(com.miseru.starblades.AutoSheathTimeline.isStow(phase)||phase==22||dihuiAction(player,phase)){
            // Di Hui is designed as a right-hand sword with a left-hand saya,
            // independent of which arm the player selected as their main arm.
            return BladeHandLayout.handForSide(player,false);
        }
        return Hand.MAIN_HAND;
    }
    public static boolean isSupportHand(AbstractClientPlayerEntity player,Hand hand){
        return hand!=bladeHand(player)&&BladeAnimations.supportSaya(player);
    }
    /** True only when this hand is displaying the blade itself, not its saya. */
    public static boolean isBladeHand(AbstractClientPlayerEntity player, Hand hand, Item blade) {
        if (isSupportHand(player,hand)) {
            return false;
        }
        return stack(player, hand).isOf(blade);
    }

    /** Returns the real held stack, or a render-only stack for unified mode. */
    public static ItemStack visualStack(AbstractClientPlayerEntity player, Item blade) {
        Hand physicalHand = BladeHandLayout.handOf(player, blade);
        return physicalHand == null ? new ItemStack(blade) : player.getStackInHand(physicalHand);
    }

    public static void clear() {
        MAIN_PROXIES.clear();
        SUPPORT_PROXIES.clear();
    }

    private static Item roleOf(ItemStack stack) {
        if (BladeHandLayout.matches(stack, ModItems.DI_HUI_STAR_BLADE)) return ModItems.DI_HUI_STAR_BLADE;
        if (BladeHandLayout.matches(stack, ModItems.TIAN_SHA_STAR_BLADE)) return ModItems.TIAN_SHA_STAR_BLADE;
        return null;
    }

    private static ItemStack proxy(AbstractClientPlayerEntity player, Item blade, boolean supportSaya) {
        Map<UUID, ItemStack[]> source = supportSaya ? SUPPORT_PROXIES : MAIN_PROXIES;
        ItemStack[] pair = source.computeIfAbsent(player.getUuid(), uuid -> new ItemStack[] {
                namedProxy(uuid, ModItems.TIAN_SHA_STAR_BLADE, supportSaya ? "support-tiansha" : "main-tiansha"),
                namedProxy(uuid, ModItems.DI_HUI_STAR_BLADE, supportSaya ? "support-dihui" : "main-dihui")
        });
        return pair[blade == ModItems.DI_HUI_STAR_BLADE ? 1 : 0];
    }

    private static ItemStack namedProxy(UUID playerId, Item item, String purpose) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(proxyMarker(playerId, purpose)));
        return stack;
    }

    private static String proxyMarker(UUID playerId, String purpose) {
        return "starblades-visual-" + purpose + "-" + playerId;
    }

    /** True for a visual proxy copied by the item renderer; avoids relying on stack identity. */
    public static boolean isVisualProxyFor(AbstractClientPlayerEntity player, Hand hand, ItemStack candidate) {
        if (candidate.isEmpty()) return false;
        ItemStack expected = stack(player, hand);
        if (expected == candidate) return true;
        if (!expected.isOf(candidate.getItem())) return false;
        var name = expected.get(DataComponentTypes.CUSTOM_NAME);
        var other = candidate.get(DataComponentTypes.CUSTOM_NAME);
        return name != null && other != null && name.getString().equals(other.getString());
    }
}
