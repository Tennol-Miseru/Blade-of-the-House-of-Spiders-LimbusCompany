package com.miseru.starblades.combat.choreography;

import com.miseru.starblades.SwordDance;

/** Only bypass crossfade when the authored seam really occurs at the server boundary. */
public final class DancePlaybackPolicy {
    private DancePlaybackPolicy() {}
    public static boolean exactJoin(int previous, int next, long previousStart, long nextStart,
                                    boolean sameLayout, long arrivalAge) {
        if (!sameLayout || arrivalAge < 0 || arrivalAge > 1 || !SwordDance.isNormal(previous) || !SwordDance.isNormal(next)) return false;
        return SwordDance.accelerated(previous)==SwordDance.accelerated(next) && SwordDance.isDual(previous) == SwordDance.isDual(next)
            && (SwordDance.isDual(next) || SwordDance.dihui(previous) == SwordDance.dihui(next))
            && SwordDance.form(next) == (SwordDance.form(previous)+1)%4
            && nextStart-previousStart == SwordDance.duration(previous);
    }
}
