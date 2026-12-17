package com.miseru.starblades.client;

/** One palette entry per blink, independent of the shuffled sword form. */
final class GlitchBeat {
    private GlitchBeat(){}
    static final int FADE=com.miseru.starblades.BranchChoreography.CUT;
    static int previous(int stage){return stage>=2 && stage<=9 ? stage-1 : -1;}
    private static final int[] RGB={0x19F7FF,0xFF28AE,0x597CFF,0x29FFD1,0xB057FF,
                                    0xFF396A,0x38ADFF,0xEA52FF,0xB4FFFF};
    static int color(int stage){return RGB[stage-1];}
    static int alpha(float elapsed){
        float t=Math.clamp(elapsed/FADE,0f,1f);
        return Math.round(148*(1-t*t*(3-2*t)));
    }
    static int flashTint(int stage,float age){
        int rgb=color(stage);
        float k=Math.clamp(1-age/3f,0f,1f);
        int result=(204+Math.round(51*k))<<24;
        for(int shift=0;shift<=16;shift+=8){
            int channel=(rgb>>shift)&255;
            result|=(channel+Math.round((255-channel)*k*k))<<shift;
        }
        return result;
    }
}
