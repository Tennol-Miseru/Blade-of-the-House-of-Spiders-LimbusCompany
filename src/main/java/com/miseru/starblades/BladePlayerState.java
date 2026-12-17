package com.miseru.starblades;

import net.minecraft.entity.player.PlayerEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Small persistent per-player state store backed by vanilla scoreboard tags.
 * Scoreboard tags are saved with the player and avoid hard dependencies on other mods.
 */
public final class BladePlayerState {
    private static final String MODE = "starblades:mode=";
    private static final String EROSION = "starblades:erosion=";
    private static final String ACCEL = "starblades:accelerate=";
    private static final String PENDING = "starblades:pending=";
    private static final String PENDING_UNTIL = "starblades:pending_until=";
    private static final String SHEATH_ACTIVE = "starblades:renketsuen_active";
    private static final String UNLOCK = "starblades:unlock=";
    private static final String TIANSHA_MODE = "starblades:tiansha_mode";

    private BladePlayerState() {}

    private static String value(PlayerEntity player, String prefix, String fallback) {
        for (String tag : player.getCommandTags()) {
            if (tag.startsWith(prefix)) return tag.substring(prefix.length());
        }
        return fallback;
    }

    private static void set(PlayerEntity player, String prefix, String value) {
        List<String> old = new ArrayList<>();
        for (String tag : player.getCommandTags()) {
            if (tag.startsWith(prefix)) old.add(tag);
        }
        old.forEach(player::removeCommandTag);
        player.addCommandTag(prefix + value);
    }

    public static BladeMode getMode(PlayerEntity player) {
        return BladeMode.fromId(value(player, MODE, "base"));
    }

    public static void setMode(PlayerEntity player, BladeMode mode) {
        set(player, MODE, mode.id());
    }

    public static boolean isUnlocked(PlayerEntity player, BladeMode mode) {
        return !com.miseru.starblades.data.SpiderNestDamageConfig.requiresIntegration() || hasInherited(player,mode);
    }

    static boolean hasInherited(PlayerEntity player,BladeMode mode){
        return mode == BladeMode.BASE || player.getCommandTags().contains(UNLOCK + mode.id());
    }

    public static void unlock(PlayerEntity player, BladeMode mode) {
        if (mode != BladeMode.BASE) player.addCommandTag(UNLOCK + mode.id());
    }

    public static int unlockedCount(PlayerEntity player) {
        int count = 0;
        for (BladeMode mode : BladeMode.values()) if (mode != BladeMode.BASE && isUnlocked(player, mode)) count++;
        return count;
    }

    public static boolean allUnlocked(PlayerEntity player) {
        return unlockedCount(player) == 4;
    }

    public static boolean isTianshaMode(PlayerEntity player) {
        return player.getCommandTags().contains(TIANSHA_MODE);
    }

    public static boolean toggleTianshaMode(PlayerEntity player) {
        if (isTianshaMode(player)) {
            player.removeCommandTag(TIANSHA_MODE);
            return false;
        }
        player.addCommandTag(TIANSHA_MODE);
        return true;
    }

    /** Peek without consuming the next unlocked branch. BASE is not a cast. */
    public static BladeMode nextMode(PlayerEntity player) {
        int mask=0;
        for(BladeMode mode:BladeMode.values())if(mode!=BladeMode.BASE&&isUnlocked(player,mode))mask|=1<<(mode.ordinal()-1);
        return BladeMode.values()[BranchCycle.next(getMode(player).ordinal(),mask)];
    }

    private static final String TIANSHA_SELECTION = "starblades:tiansha_selection=";

    public static BladeMode tianshaSelection(PlayerEntity player) {
        BladeMode mode = BladeMode.fromId(value(player, TIANSHA_SELECTION, "base"));
        if (mode != BladeMode.BASE && isUnlocked(player, mode)) return mode;
        for (BladeMode branch : BladeMode.values())
            if (branch != BladeMode.BASE && isUnlocked(player, branch)) return branch;
        return BladeMode.BASE;
    }

    public static int selectionMask(PlayerEntity player) {
        int mask = 0;
        for (BladeMode mode : BladeMode.values())
            if (isUnlocked(player, mode)) mask |= 1 << mode.ordinal();
        return mask;
    }

    public static void selectTiansha(net.minecraft.server.network.ServerPlayerEntity player, BladeMode mode) {
        if (!BladeHandLayout.usesBranchWheel(player) || mode == BladeMode.BASE || !isUnlocked(player, mode)) return;
        set(player, TIANSHA_SELECTION, mode.id());
        BladePackets.sync(player);
    }

    public static void commitMode(PlayerEntity player,BladeMode mode) {
        if(mode!=BladeMode.ACCELERATE)resetAccelerate(player);
        setMode(player,mode);
    }

    private static final String SHEATH_VOICE_TICK = "starblades:sheath_voice_tick=";
    private static final long SHEATH_VOICE_COOLDOWN = 30 * 20L;

    public static boolean claimSheathVoice(net.minecraft.server.network.ServerPlayerEntity player) {
        long now = player.getServerWorld().getServer().getOverworld().getTime();
        long last = Long.parseLong(value(player, SHEATH_VOICE_TICK, "-1"));
        if (last >= 0 && now >= last && now - last < SHEATH_VOICE_COOLDOWN) return false;
        set(player, SHEATH_VOICE_TICK, Long.toString(now));
        return true;
    }

    public static int getErosion(PlayerEntity player) {
        try { return Math.min(41, Math.max(0, Integer.parseInt(value(player, EROSION, "0")))); }
        catch (NumberFormatException ignored) { return 0; }
    }

    public static void addErosion(PlayerEntity player, int amount) {
        setErosion(player, getErosion(player) + Math.min(41, Math.max(0, amount)));
    }

    public static void setErosion(PlayerEntity player, int amount) {
        set(player, EROSION, Integer.toString(Math.min(41, Math.max(0, amount))));
    }

    public static int getAccelerate(PlayerEntity player) {
        try { return Math.max(0, Math.min(4, Integer.parseInt(value(player, ACCEL, "0")))); }
        catch (NumberFormatException ignored) { return 0; }
    }

    public static void resetAccelerate(PlayerEntity player) { set(player, ACCEL, "0"); }

    public static void maximizeAccelerate(PlayerEntity player) { set(player, ACCEL, "4"); }

    public static void clearPending(PlayerEntity player) {
        player.getCommandTags().stream().filter(t -> t.startsWith(PENDING) || t.startsWith(PENDING_UNTIL)).toList()
                .forEach(player::removeCommandTag);
    }

    public static void setPending(PlayerEntity player, UUID target, long until) {
        clearPending(player);
        set(player, PENDING, target.toString());
        set(player, PENDING_UNTIL, Long.toString(until));
    }

    public static void setMarkYaw(PlayerEntity player,float yaw){set(player,"starblades:pending_yaw=",Float.toString(yaw));}
    public static float markYaw(PlayerEntity player){return Float.parseFloat(value(player,"starblades:pending_yaw=",Float.toString(player.getYaw())));}

    public static UUID getPending(PlayerEntity player) {
        try { return UUID.fromString(value(player, PENDING, "")); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    public static long getPendingUntil(PlayerEntity player) {
        try { return Long.parseLong(value(player, PENDING_UNTIL, "0")); }
        catch (NumberFormatException ignored) { return 0L; }
    }

    public static boolean isSheathActive(PlayerEntity player) {
        return isSheathEquipped(player) && SheathStorage.hasEmpty(player);
    }
    public static boolean isSheathEquipped(PlayerEntity player) { return player.getCommandTags().contains(SHEATH_ACTIVE); }
    public static void equipSheath(PlayerEntity player) { player.addCommandTag(SHEATH_ACTIVE);
    }

    public static boolean toggleSheath(PlayerEntity player) {
        if (player.getCommandTags().contains(SHEATH_ACTIVE)) {
            player.removeCommandTag(SHEATH_ACTIVE);
            return false;
        }
        player.addCommandTag(SHEATH_ACTIVE);
        return true;
    }
}
