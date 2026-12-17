package com.miseru.starblades;

/** Shared deterministic movement envelope, independent of Minecraft and rendering. */
public final class BranchMotion {
    private BranchMotion() {}
    public static int duration(int slot) {
        if (slot < 1 || slot > 9) throw new IllegalArgumentException("Invalid branch slot");
        // Each stage resolves as a one-tick server-side snap; the cinematic camera
        // is independently cut to the selected V-key shot.
        return 1;
    }
    public static double progress(int slot, long age) {
        double u = Math.max(0, Math.min(1, (double)age / duration(slot)));
        return u*u*(3-2*u);
    }
    /** Four-tick lunge used by the separate Cheating finisher. */
    public static double thrustProgress(long age) {
        double u=Math.max(0,Math.min(1,(double)age/BranchChoreography.DASH_CONTACT));
        return u*u*(3-2*u);
    }
    /** Rien V-key golden-angle layout: every stage gets a distinct flank around the target. */
    public static final double GOLDEN_ANGLE = 2.399963229728653;
    public static double angle(double initialAngle, int slot) {
        if (slot < 1 || slot > 9) throw new IllegalArgumentException("Invalid branch slot");
        return initialAngle + slot * GOLDEN_ANGLE;
    }
    public static float turn(float from, float toward, double fraction) {
        double delta = (toward-from)%360.0;
        if(delta>=180)delta-=360;
        if(delta< -180)delta+=360;
        return (float)(from+delta*Math.max(0,Math.min(1,fraction)));
    }
}
