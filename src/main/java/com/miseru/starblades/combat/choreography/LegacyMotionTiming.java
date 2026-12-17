package com.miseru.starblades.combat.choreography;

/** The legacy clips retain the authoritative server contact ticks. The dash hits at entry. */
public final class LegacyMotionTiming {
    private LegacyMotionTiming(){}
    public static boolean supports(int phase){return phase==20||phase==21||phase>=23&&phase<=27;}
    public static int duration(int phase){return switch(phase){case 20,21->9;case 23,24->14;case 25->22;case 26->32;case 27->27;default->0;};}
    public static boolean active(int phase,double age){
        if(!Double.isFinite(age)||age<0||age>=duration(phase))return false;
        return switch(phase){
            case 20,21->age<=3;
            case 23,24->window(age,5);
            case 25->window(age,4)||window(age,10)||window(age,15);
            case 26->window(age,7)||window(age,12)||window(age,21);
            case 27->window(age,7)||window(age,20);
            default->false;
        };
    }
    private static boolean window(double age,int hit){return age>=hit-2&&age<=hit+2;}
}
