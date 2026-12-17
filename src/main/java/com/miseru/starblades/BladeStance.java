package com.miseru.starblades;

/** A single active katana. Both inventory slots may contain equipment, never two drawn blades. */
public final class BladeStance {
    public enum Role { NONE, DIHUI, TIANSHA }
    private BladeStance() {}
    public static Role choose(Role requested, boolean d, boolean t) {
        if (requested==Role.DIHUI && d) return requested;
        if (requested==Role.TIANSHA && t) return requested;
        return d?Role.DIHUI:t?Role.TIANSHA:Role.NONE;
    }
    public static Role phaseRole(int phase, Role fallback) {
        if(phase==SwordDance.SEATED_SLASH||phase==SwordDance.DIHUI_STOW||phase==SwordDance.DIHUI_DRAW||phase==SwordDance.FREE_THRUST)return Role.DIHUI;
        if(phase==SwordDance.TIANSHA_STOW||phase==SwordDance.TIANSHA_READY||phase==SwordDance.TIANSHA_DRAW)return Role.TIANSHA;
        if (SwordDance.isNormal(phase)) return SwordDance.dihui(phase)?Role.DIHUI:Role.TIANSHA;
        if (phase>=0 && phase<=9 || phase==14 || phase==15 || phase==16 || phase==12 || phase==13 || phase==37 || phase==SwordDance.HUNT_DOWNSLASH || phase>=18&&phase<=22 || phase==25 || phase==26) return Role.DIHUI;
        if (phase==27 || phase==SwordDance.ERASE_DASH) return Role.TIANSHA;
        return fallback;
    }
}
