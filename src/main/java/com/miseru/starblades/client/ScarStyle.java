package com.miseru.starblades.client;
/** Pure visual envelope. Keep the existing 15 s duration; fade only in the last 3 s. */
public final class ScarStyle {
    public static final double LIFETIME=15.0, FADE=3.0;
    private ScarStyle(){}
    public static double alpha(double age){
        if(!Double.isFinite(age)||age<0||age>=LIFETIME)return 0;
        return Math.min(1.0,(LIFETIME-age)/FADE);
    }
}
