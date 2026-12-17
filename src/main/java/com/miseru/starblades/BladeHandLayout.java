package com.miseru.starblades;

import com.miseru.starblades.item.ModItems;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;

/**
 * Canonical physical-hand mapping for Tian Sha / Di Hui.
 * MAIN_HAND follows the player's dominant arm; OFF_HAND is always the opposite side.
 * All combat, animation, rendering and afterimage code should use this class instead
 * of repeating boolean expressions whose meaning is easy to invert.
 */
public final class BladeHandLayout {
    public record Layout(Hand dihuiHand, Hand tianshaHand, boolean hasDihui, boolean hasTiansha) {
        public boolean dual() { return hasDihui && hasTiansha; }
        public boolean dihuiLeft(PlayerEntity player) { return hasDihui && isPhysicalLeft(player,ModItems.DI_HUI_STAR_BLADE); }
        public boolean tianshaLeft(PlayerEntity player) { return hasTiansha && isPhysicalLeft(player,ModItems.TIAN_SHA_STAR_BLADE); }
    }

    private BladeHandLayout() {}

    public static boolean isLeft(PlayerEntity player, Hand hand) {
        boolean mainHandIsLeft = player.getMainArm() == Arm.LEFT;
        return hand == Hand.MAIN_HAND ? mainHandIsLeft : !mainHandIsLeft;
    }

    public static Hand handForSide(PlayerEntity player, boolean left) {
        return isLeft(player, Hand.MAIN_HAND) == left ? Hand.MAIN_HAND : Hand.OFF_HAND;
    }

    public static Hand handOf(PlayerEntity player, Item item) {
        if (matches(player.getMainHandStack(),item)) return Hand.MAIN_HAND;
        if (player.getOffHandStack().isOf(item)) return Hand.OFF_HAND;
        return null;
    }

    public static boolean holds(PlayerEntity player, Item item) {
        return handOf(player, item) != null;
    }

    public static boolean isPhysicalLeft(PlayerEntity player, Item item) {
        // For two physical items, resolve each item's actual hand. Do not use
        // the dominant-hand side for both: OFF_HAND is always the other side.
        Hand hand = handOf(player, item);
        return hand != null && isLeft(player, hand);
    }

    /** Selected normal attack comes from the selected hotbar slot; offhand is a reserve slot. */
    public static BladeStance.Role selected(PlayerEntity player) {
        if(matches(player.getMainHandStack(),ModItems.DI_HUI_STAR_BLADE)) return BladeStance.Role.DIHUI;
        if(matches(player.getMainHandStack(),ModItems.TIAN_SHA_STAR_BLADE)) return BladeStance.Role.TIANSHA;
        if(player.getOffHandStack().isOf(ModItems.DI_HUI_STAR_BLADE)) return BladeStance.Role.DIHUI;
        if(player.getOffHandStack().isOf(ModItems.TIAN_SHA_STAR_BLADE)) return BladeStance.Role.TIANSHA;
        return BladeStance.Role.NONE;
    }
    public static boolean usesBranchWheel(PlayerEntity player) {
        return holds(player,ModItems.TIAN_SHA_STAR_BLADE);
    }

    public static boolean managed(PlayerEntity p) {
        return (p.getMainHandStack().isEmpty() || selectedBlade(p.getMainHandStack())) &&
               (p.getOffHandStack().isEmpty() || selectedBlade(p.getOffHandStack())) && selected(p)!=BladeStance.Role.NONE;
    }
    public static boolean matches(ItemStack stack,Item blade){return stack.isOf(blade);}
    public static boolean available(PlayerEntity p,Item blade){
        return holds(p,blade);
    }
    private static boolean selectedBlade(net.minecraft.item.ItemStack stack) {
        return stack.isOf(ModItems.DI_HUI_STAR_BLADE)||stack.isOf(ModItems.TIAN_SHA_STAR_BLADE);
    }
    public static final int CARRY_TIAN = 4, CARRY_DI = 8;
    /** Unselected inventory blades visible on the back. Hand stacks are synchronized separately. */
    public static int storedBladeMask(PlayerEntity player) {
        int mask = 0;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.main.size(); i++) {
            if (i == inventory.selectedSlot) continue;
            ItemStack stack = inventory.main.get(i);
            if (matches(stack, ModItems.TIAN_SHA_STAR_BLADE)) mask |= CARRY_TIAN;
            if (matches(stack, ModItems.DI_HUI_STAR_BLADE)) mask |= CARRY_DI;
        }
        return mask;
    }

    public static Layout of(PlayerEntity player) {
        return new Layout(handOf(player, ModItems.DI_HUI_STAR_BLADE),
                handOf(player, ModItems.TIAN_SHA_STAR_BLADE),
                holds(player, ModItems.DI_HUI_STAR_BLADE),
                holds(player, ModItems.TIAN_SHA_STAR_BLADE));
    }
}
