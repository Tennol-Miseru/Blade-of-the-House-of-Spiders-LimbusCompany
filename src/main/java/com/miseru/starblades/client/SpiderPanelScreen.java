package com.miseru.starblades.client;

import com.miseru.starblades.BladePackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class SpiderPanelScreen extends Screen {
    private BladePackets.SpiderPanel values;
    public SpiderPanelScreen(BladePackets.SpiderPanel values){super(Text.literal("蜘蛛巢的苦难"));this.values=values;}
    private ButtonWidget link;
    private Text linkLabel(){return Text.literal("是否需要联动其他模组获取断缘  "+(values.requireIntegration()?"是":"否"));}
    public void update(BladePackets.SpiderPanel values){
        this.values=values;
        if(link!=null)link.setMessage(linkLabel());
    }
    @Override public boolean shouldPause(){return false;}
    @Override protected void init(){
        link=addDrawableChild(ButtonWidget.builder(linkLabel(),button->
                ClientPlayNetworking.send(new BladePackets.Action(values.requireIntegration()?BladePackets.FREE_BRANCHES:BladePackets.REQUIRE_LINK)))
                .dimensions(width/2-110,height/2+44,220,20).build());
        for(int i=0;i<6;i++){
            int action=32+i;
            boolean plus=i%2==1;
            addDrawableChild(ButtonWidget.builder(Text.literal(plus?"+0.1":"−0.1"),button->
                    ClientPlayNetworking.send(new BladePackets.Action(action))).dimensions(
                    width/2+(plus?78:-110),height/2-34+(i/2)*25,32,20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal(plus?"+1":"−1"),button->
                    ClientPlayNetworking.send(new BladePackets.Action(action+8))).dimensions(
                    width/2+(plus?113:-141),height/2-34+(i/2)*25,28,20).build());
        }
        addDrawableChild(ButtonWidget.builder(CombatMusic.label(),button->{
            CombatMusic.toggle();
            button.setMessage(CombatMusic.label());
        }).dimensions(width/2-110,height/2+68,120,20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("完成"),button->close())
                .dimensions(width/2+20,height/2+68,90,20).build());
    }
    @Override public void renderBackground(DrawContext ctx,int x,int y,float dt) { }
    @Override public void render(DrawContext ctx,int x,int y,float dt){
        ctx.fill(0,0,width,height,0x66000000);
        int cx=width/2,cy=height/2;
        ctx.fill(cx-149,cy-64,cx+149,cy+96,0xf0241921);
        ctx.drawCenteredTextWithShadow(textRenderer,title,cx,cy-55,0xffefbab8);
        ctx.drawCenteredTextWithShadow(textRenderer,"BOSS攻击倍率  "+values.attack()/10.0+"×",cx,cy-28,0xffffffff);
        ctx.drawCenteredTextWithShadow(textRenderer,"生命倍率（比例减伤）  "+values.health()/10.0+"×",cx,cy-3,0xffffffff);
        ctx.drawCenteredTextWithShadow(textRenderer,"玩家武器倍率  "+values.weapon()/10.0+"×",cx,cy+22,0xffffffff);
        super.render(ctx,x,y,dt);
    }
}
