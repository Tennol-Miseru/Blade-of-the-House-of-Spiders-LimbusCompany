package com.miseru.starblades.client;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.OrderedText;

public final class MetaVisual {
    public static int erosion, mode, stacks, unlocks;
    public static int selectionMask = 1;
    public static boolean sheath, ultimate;
    public static void reset() { erosion=mode=stacks=unlocks=0; selectionMask=1; sheath=false; ultimate=false; }
    public static boolean active() { return erosion>0 && MinecraftClient.getInstance().world!=null; }
    public static boolean missing(int i, int salt, int start, int total) {
        int level=Math.max(0,Math.min(total,erosion-start));
        return level>0 && Math.floorMod(i*37+salt,total)<level;
    }
    public static boolean missingInventoryTile(int i, int total) {
        int level=Math.max(0,Math.min(9,erosion));
        return level==9 || Math.floorMod(i*37+19,total)<level*total/9;
    }
    private static boolean missingText(int index,int seed) {
        int level=Math.max(0,Math.min(32,erosion-9));
        if(level<=0)return false;
        int mixed=seed ^ (index*0x9E3779B9);
        mixed^=mixed>>>16;mixed*=0x7FEB352D;mixed^=mixed>>>15;mixed*=0x846CA68B;mixed^=mixed>>>16;
        return Integer.remainderUnsigned(mixed,32)<level;
    }
    public static String erase(String s) {
        if (!active() || erosion<=9) return s;
        int seed=s.hashCode();
        var out=new StringBuilder(s.length()); int i=0;
        for (int cp : s.codePoints().toArray()) {
            out.appendCodePoint(Character.isWhitespace(cp)||!missingText(i,seed)?cp:32);
            i++;
        }
        return out.toString();
    }
    public static OrderedText erase(OrderedText s) {
        if (!active() || erosion<=9) return s;
        int[] seed={1};
        s.accept((index,style,cp)->{seed[0]=31*seed[0]+cp;return true;});
        final int textSeed=seed[0];
        return visitor -> { int[] i={0}; return s.accept((index,style,cp)->{
            int n=i[0]++;
            return visitor.accept(index,style,Character.isWhitespace(cp)||!missingText(n,textSeed)?cp:32);
        }); };
    }
}
