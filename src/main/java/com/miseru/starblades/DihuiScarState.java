package com.miseru.starblades;

import net.minecraft.entity.LivingEntity;

/** Persistent, per-target Di Hui scar stacks stored on the entity itself. */
public final class DihuiScarState {
    private static final String PREFIX = "starblades:dihui_scar=";

    private DihuiScarState() {}

    public static int get(LivingEntity target) {
        if (target == null) return 0;
        for (String tag : target.getCommandTags()) {
            if (!tag.startsWith(PREFIX)) continue;
            try { return Math.max(0, Integer.parseInt(tag.substring(PREFIX.length()))); }
            catch (NumberFormatException ignored) { return 0; }
        }
        return 0;
    }

    public static int add(LivingEntity target) {
        int current = get(target);
        int next = current == Integer.MAX_VALUE ? current : current + 1;
        set(target, next);
        return next;
    }

    public static void clear(LivingEntity target) {
        if (target == null) return;
        target.getCommandTags().stream().filter(tag -> tag.startsWith(PREFIX)).toList()
                .forEach(target::removeCommandTag);
    }

    private static void set(LivingEntity target, int count) {
        clear(target);
        if (count > 0) target.addCommandTag(PREFIX + count);
    }
}
