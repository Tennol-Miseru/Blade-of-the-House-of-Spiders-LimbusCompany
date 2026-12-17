package com.miseru.starblades.client;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.MinecraftClient;
public final class AccelerationHud {
    public static void render(DrawContext ctx,int x,int y,int value){
        int n=Math.max(0,Math.min(4,value));
        ctx.fill(x,y,x+96,y+22,0xCC0B1421);ctx.fill(x,y,x+96,y+1,0xFF7395AE);ctx.fill(x,y+21,x+96,y+22,0xFF38536E);
        for(int i=0;i<4;i++){
            int px=x+5+i*15;boolean on=i<n;
            for(int r=0;r<12;r++){int offset=(11-r)/4;int a=px+offset,b=px+11+offset;ctx.fill(a,y+5+r,b,y+6+r,on?0xFF256BA8:0xFF28394B);if(on)ctx.fill(a,y+5+r,a+2,y+6+r,0xFFB4E9FF);}
            if(on)ctx.fill(px+4,y+17,px+12,y+18,0xFF75D6FF);
        }
        var font=MinecraftClient.getInstance().textRenderer;String text=String.format(java.util.Locale.ROOT,"%.2f×",1+n*.45);ctx.drawText(font,text,x+93-font.getWidth(text),y+7,n==4?0xFFFFFFFF:0xFF9CD8FF,true);
    }
}
