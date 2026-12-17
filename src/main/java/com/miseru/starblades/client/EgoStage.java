package com.miseru.starblades.client;

import com.miseru.starblades.Awakening;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.sound.*;
import net.minecraft.client.util.math.MatrixStack;

import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import java.util.Random;
import static java.lang.Math.*;

/** The set lives above the build ceiling. No blocks, inventory slots or entity skins are replaced. */
public final class EgoStage {
    private static Awakening.Scene scene;
    private static Object world;
    private static Vec3d origin;
    private record Cue(int tick,String key,float gain,float pitch){}
    private static final Cue[] SCORE={
        new Cue(0,"dihui_ring",.6f,.85f),new Cue(20,"dimensional_break",.61f,.84f),
        new Cue(36,"dihui_charge",.54f,.93f),new Cue(65,"sheath_ring",.35f,1.15f),
        new Cue(90,"sheath_ring",.45f,1),new Cue(134,"dihui_charge",.55f,.94f),
        new Cue(162,"sheath_ring",.34f,.9f),new Cue(209,"dihui_charge",.63f,1.12f),
        new Cue(233,"tiansha_slash",.65f,1.04f),
        new Cue(234,"tiansha_heavy",.91f,1),new Cue(244,"dihui_ring",.4f,1.23f),
        new Cue(274,"tiansha_draw",.55f,1.17f),new Cue(302,"dihui_charge",.42f,1.04f),
        new Cue(310,"dihui_thrust",.65f,1),new Cue(316,"dihui_heavy_3",.89f,.92f),
        new Cue(323,"tiansha_slash",.53f,1.22f),new Cue(363,"sheath_ring",.66f,.91f),
        new Cue(391,"dimensional_wait",.54f,.82f),new Cue(448,"dihui_charge",.69f,.68f),
        new Cue(474,"tiansha_draw",.71f,.86f),new Cue(488,"tiansha_slash",.72f,.71f),
        new Cue(494,"tiansha_heavy",1,.74f),new Cue(495,"dihui_rift_full",.96f,.88f),
        new Cue(503,"dimensional_break",.76f,.9f),new Cue(516,"dihui_ring",.5f,.74f)
    };
    private static final Cue[] CORROSION_SCORE={
        new Cue(0,"dimensional_break",.52f,.78f),new Cue(24,"dihui_charge",.56f,.72f),
        new Cue(69,"tiansha_draw",.8f,.76f),new Cue(114,"sheath_ring",.54f,.84f),
        new Cue(151,"dihui_rift",.54f,.75f),new Cue(186,"dimensional_wait",.56f,.8f),
        new Cue(247,"dihui_charge",.7f,1.12f),new Cue(267,"branch_rush",.76f,.91f),
        new Cue(272,"tiansha_heavy",.95f,.83f),new Cue(277,"dimensional_break",.5f,1.24f),
        new Cue(310,"tiansha_draw",.58f,1.14f),new Cue(332,"branch_rush",.77f,1.08f),
        new Cue(336,"tiansha_heavy",.97f,.98f),new Cue(341,"dihui_rift",.74f,.9f),
        new Cue(387,"sheath_ring",.67f,.71f),new Cue(414,"dimensional_wait",.54f,.82f),
        new Cue(458,"dihui_charge",.69f,.68f),new Cue(515,"tiansha_draw",.71f,.86f),
        new Cue(546,"tiansha_slash",.72f,.71f),new Cue(552,"tiansha_heavy",1,.74f),
        new Cue(553,"dihui_rift_full",.96f,.88f),new Cue(558,"dimensional_break",.76f,.9f),
        new Cue(567,"dihui_ring",.5f,.74f)
    };
    private static int nextCue;
    private static final java.util.List<SoundInstance> voices=new java.util.ArrayList<>();
    // Real ticks -> choreography ticks. Keep a single clock for poses, cuts and audio.
    private static final int[] LIVE={0,14,62,100,Awakening.FIRST,Awakening.SECOND,273,313,Awakening.FINAL,Awakening.END};
    private static final int[] POSE={0,24,83,136,234,316,369,447,494,540};
    private static double stageTick(double tick){
        for(int i=1;i<LIVE.length;i++)if(tick<=LIVE[i])
            return POSE[i-1]+(tick-LIVE[i-1])*(POSE[i]-POSE[i-1])/(LIVE[i]-LIVE[i-1]);
        return POSE[POSE.length-1];
    }
    private static void score(long age){
        if(!corroding())age=(long)stageTick(age);
        var cues=corroding()?CORROSION_SCORE:SCORE;
        while(nextCue<cues.length && cues[nextCue].tick<=age){
            var cue=cues[nextCue++];
            if(age-cue.tick>5)continue;
            var sound=new PositionedSoundInstance(Identifier.of("starblades",cue.key+"_local"),SoundCategory.PLAYERS,
                cue.gain,cue.pitch,SoundInstance.createRandom(),false,0,SoundInstance.AttenuationType.NONE,0,0,0,true);
            voices.add(sound);
            mc.getSoundManager().play(sound);
        }
    }
    private record Memory(float height,float width,java.util.List<org.joml.Vector3f> shape){}
    private static final java.util.Map<Integer,Memory> memories=new java.util.HashMap<>();
    private static final MinecraftClient mc=MinecraftClient.getInstance();
    private static final Identifier WHITE=Identifier.of("starblades","textures/misc/blade_trail_white.png");
    private static final RenderLayer LAYER=RenderLayer.getEntityCutoutNoCull(WHITE);
    private static final RenderLayer VEIL=RenderLayer.getEntityTranslucent(WHITE,false);
    private static final int AMBIENT=LightmapTextureManager.pack(6,15);
    private static final int ACCENT=LightmapTextureManager.pack(10,15);
    // Copy translucent vertices after transformation, then submit them once all solid geometry has depth.
    private float[] soft=new float[16384];
    private int used;
    private final org.joml.Vector3f temp=new org.joml.Vector3f();
    private void finishLayers(){
        flush();
        if(used==0)return;
        var v=ctx.consumers().getBuffer(VEIL);
        for(int i=0;i<used;i+=4){
            int color=Float.floatToRawIntBits(soft[i+3]);
            v.vertex(soft[i],soft[i+1],soft[i+2]).color(color>>>16&255,color>>>8&255,color&255,color>>>24)
                .texture(.5f,.5f).overlay(OverlayTexture.DEFAULT_UV).light(ACCENT).normal(0,1,0);
        }
        if(ctx.consumers() instanceof VertexConsumerProvider.Immediate immediate)immediate.draw(VEIL);
    }
    private final WorldRenderContext ctx;
    private final MatrixStack m;
    private VertexConsumer out;
    private final double t;
    private final Random rng=new Random(10415);
    private static final int INK=0xff140b16, RED=0xffb51329, GOLD=0xffffad24, LIGHT=0xfffff5dc;
    private static Vec3d v(double x,double y,double z){return new Vec3d(x,y,z);}
    private static double ease(double x){x=Math.clamp(x,0,1);return x*x*(3-2*x);}
    private static double r(double t,double a,double b){return ease((t-a)/(b-a));}
    public static boolean active(){return scene!=null && world==mc.world && mc.player!=null && mc.player.isAlive();}
    private static final int AFTERGLOW_TICKS=120;
    private static Object afterglowWorld;
    private static long afterglowStart;
    public static float afterglow(float delta){
        if(afterglowWorld==null||afterglowWorld!=mc.world||mc.player==null||!mc.player.isAlive())return 0;
        return (float)(1-ease((mc.world.getTime()-afterglowStart+delta)/AFTERGLOW_TICKS));
    }
    private static void finishScene(){
        if(active()){
            afterglowWorld=mc.world;
            afterglowStart=mc.world.getTime();
        }
        clear();
    }
    private static void clear(){
        for(var voice:voices)mc.getSoundManager().stop(voice);
        voices.clear();nextCue=0;
        CombatMusic.endAwakening();
        scene=null;world=null;skinRig=null;memories.clear();
    }
    public static void init(){
        ClientPlayNetworking.registerGlobalReceiver(Awakening.Scene.ID,(s,c)->c.client().execute(()->{
            if(s.start()<0){if(scene!=null)finishScene();return;}
            afterglowWorld=null;
            clear();
            if(mc.world==null||mc.player==null)return;
            scene=s;world=mc.world;
            origin=v(mc.player.getX(),mc.world.getTopY()+64,mc.player.getZ());
            CombatMusic.beginAwakening(duration());
            score(mc.world.getTime()-s.start());
        }));
        ClientTickEvents.END_CLIENT_TICK.register(c->{
            if(afterglowWorld!=null&&afterglow(0)<=0)afterglowWorld=null;
            if(scene==null)return;
            if(!active())clear();
            else if(c.world.getTime()-scene.start()>=duration())finishScene();
            else score(c.world.getTime()-scene.start());
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h,c)->{afterglowWorld=null;clear();});
        WorldRenderEvents.AFTER_ENTITIES.register(c->{
            if(active()&&!BladeTrailRenderer.shadowPass()&&c.matrixStack()!=null&&c.consumers()!=null&&c.camera().getPos().squaredDistanceTo(origin)<900)
                new EgoStage(c).render();
        });
    }
    public static boolean corroding(){return scene!=null&&scene.corrosion();}
    private static int duration(){return corroding()?Awakening.CORROSION_END:Awakening.END;}
    // Map the longer corrosion shots onto the stage's pose and impact keys.
    private static double clock(float delta){
        double time=(mc.world.getTime()-scene.start()+delta)/20.;
        if(!corroding())return stageTick(mc.world.getTime()-scene.start()+delta)/20.;
        if(time<13.6)return time*11.7/13.6;
        if(time<16.8)return 11.7+(time-13.6)*4.1/3.2;
        if(time<27.6)return 15.8+(time-16.8)*8.9/10.8;
        return 24.7+(time-27.6)*2.3/1.65;
    }
    private static double x(double t){
        return -4.6+10*r(t,11.57,11.83)-10*r(t,15.68,15.92);
    }
    public static TianshaCinematicCamera.Shot camera(float delta){
        if(!active())return null;
        double t=clock(delta),x=x(t);
        Vec3d eye,focus;
        if(t<1.2){eye=v(0,2,8-2*t);focus=v(0,2,0);}
        else if(!corroding()){
            if(t<4.15){
                int cols=min(5,scene.ids().length);
                double u=r(t,1.2,4.15);
                double cx=(cols%2==0?-.775:0);
                var target=mc.world.getEntityById(scene.ids()[max(0,(cols-1)/2)]);
                double height=target==null?1.6:min(2.3,target.getHeight());
                double lift=(.94+.21*sin(2*((cols-1)/2)+t*2))*r(t,2,3.8);
                double distance=max(1.04,height*.71)+(3.8-max(1.04,height*.71))*u;
                focus=v(cx,lift+height*(.64-.11*u),-1.5);
                eye=focus.add(.12+.48*u,.07+.44*u,distance);
            }else if(t<6.68){
                double u=r(t,4.15,6.68);
                eye=v(x-1.06+2.02*u,1.16+.48*u,2.48-.27*sin(PI*u));
                focus=v(x-.32+.28*u,1.03+.54*r(t,4.15,5.98),1.09);
            }else if(t<10.68){
                double pan=r(t,6.68,10.68);
                eye=v(x+2.45-2.33*pan,1.12,3.27+1.21*pan);
                focus=v(x+2.14-1.08*pan,1.42,1);
            }else if(t<13.55){
                double follow=r(t,11.82,13.5);
                eye=v(.1+2.47*follow,1.52,9.42-3.84*follow);
                focus=v(.2+3.32*follow,1.51-.24*follow,0);
            }else if(t<15.32){
                eye=v(x+1.6,1.34,-2.55);focus=v(x,1.23,0);
            }else if(t<18.45){
                double follow=r(t,15.95,17.64);
                eye=v(-.4-2.27*follow,1.08,9.64-3.09*follow);
                focus=v(-2.1*follow,1.64-.37*follow,0);
            }else if(t<24.1){
                double zoom=r(t,18.45,22.55);
                eye=v(x-1.38+.67*zoom,1.34+.19*zoom,4.23-1.61*zoom);
                focus=v(x-.13,1.21+.36*zoom,1.06);
            }else{
                // One continuous pullback after the ink cut, no insert between wide shots.
                double pull=r(t,24.50,25.06);
                eye=v(-1.89+1.21*pull,1.12+.32*pull,6.92+2.52*pull);
                focus=v(-.85+.54*pull,1.58+.68*pull,0);
            }
        }else{
            if(t<4.6){
                double u=r(t,1.2,4.6);
                eye=v(x+.64+u,1.02+.67*u,2.15+.92*u);focus=v(x-.44,1.12+.3*u,1.32);
            }else if(t<7.7){
                eye=v(x-1.92+1.67*r(t,4.6,7.7),1.28,2.83);focus=v(x,1.7,1);
            }else if(t<10.9){
                eye=v(x+.28,1.19,4.65+.98*r(t,7.7,10.9));focus=v(x-.74,1.42,1);
            }else if(t<13.55){eye=v(.1,1.6,9.7);focus=v(.2,1.5,0);}
            else if(t<15.32){eye=v(x-.84,1.55,5.2);focus=v(x+.34,1.25,1);}
            else if(t<17.55){eye=v(-.4,1.08,9.7);focus=v(0,1.64,0);}
            else if(t<19.72){
                eye=v(2.3,3.3,4.3);focus=v(-1.37,3.93-2*r(t,17.55,19.72),1.35);
            }else if(t<24.18){
                eye=v(x+.34,1.43,5.6-1.3*r(t,19.72,24.18));focus=v(x+.74,1.6,1);
            }else{
                double pull=r(t,24.56,24.95);
                eye=v(-1.36-.44*pull,1.51+.49*pull,7.42+1.82*pull);
                focus=v(-1.12+.72*pull,2.21+.49*pull,0);
            }
        }
        for(double hit:new double[]{11.7,15.8,24.7}){
            double k=.13*max(0,1-abs(t-hit)*3);
            if(hit==24.7){
                // One directional recoil instead of continuous vibration during the finish.
                double impact=t-hit;
                double recoil=r(impact,-.04,.025)*(1-r(impact,.025,.24));
                eye=eye.add(corroding()?.09*recoil:-.32*recoil,.16*recoil,.47*recoil);
                continue;
            }
            eye=eye.add(k*sin(141*t),k*cos(99*t),0);
        }
        Vec3d d=focus.subtract(eye);
        return new TianshaCinematicCamera.Shot(origin.add(eye),(float)toDegrees(atan2(-d.x,d.z)),(float)-toDegrees(atan2(d.y,d.horizontalLength())));
    }
    private EgoStage(WorldRenderContext c){
        ctx=c;
        // Copy the camera transform without borrowing the world renderer's stack.
        m=new MatrixStack();
        var cameraTransform=c.matrixStack().peek();
        m.peek().getPositionMatrix().set(cameraTransform.getPositionMatrix());
        m.peek().getNormalMatrix().set(cameraTransform.getNormalMatrix());
        t=clock(mc.getRenderTickCounter().getTickDelta(false));
    }
    private void flush(){if(ctx.consumers() instanceof VertexConsumerProvider.Immediate i)i.draw(LAYER);}
    private void render(){
        Vec3d rel=origin.subtract(ctx.camera().getPos());
        m.push();
        try{
            m.translate(rel.x,rel.y,rel.z);
            out=ctx.consumers().getBuffer(LAYER);
            temple();
            if(t<1.2){seal();finishLayers();return;}
            flush();
            for(int i=0;i<scene.ids().length;i++)enemy(i);
            out=ctx.consumers().getBuffer(LAYER);
            for(int i=0;i<scene.ids().length;i++)bind(i);
            if(corroding())burningDomain();
            else if(t<13.45){
                m.push();m.translate(5.4,.75*cos(.12)+.125*sin(.12),1);y(76);
                weapon(BONE_GRIP,0,-90,1,1);m.pop();
            }
            if(corroding()||t>=4.15)actor();
            effects();
            // Short ink silhouettes at the three impact cuts, geometrically projected in the shot.
            for(double hit:new double[]{11.70,15.80,24.70}){
                double dt=t-hit;
                if(hit!=24.70&&dt>=-.04 && dt<.095){
                    var shot=camera(mc.getRenderTickCounter().getTickDelta(false));
                    Vec3d f=Vec3d.fromPolar(shot.pitch(),shot.yaw());
                    Vec3d right=f.crossProduct(v(0,1,0)).normalize(),up=right.crossProduct(f);
                    var middle=ctx.camera().getPos().subtract(origin).add(f.multiply(.32));
                    var a=right.multiply(1.6);var b=up.multiply(.9);
                    q(middle.subtract(a).subtract(b),middle.add(a).subtract(b),middle.add(a).add(b),middle.subtract(a).add(b),
                        dt<0?0x99080011:0x33ffdfc4);
                    for(int j=0;j<13;j++){
                        var u=right.multiply(1.2).add(up.multiply((rng.nextDouble()-.5)*.84));
                        var center=middle.add(up.multiply(.12*(rng.nextDouble()-.5))).subtract(f.multiply(.02));
                        line(center.subtract(u),center.add(u),.0004+.002*rng.nextDouble(),dt<0?LIGHT:INK);
                    }
                }
            }
            finishLayers();
        }finally{m.pop();}
    }
    private double opacity=1;
    private void pt(Vec3d p,int c){
        if(opacity<1)c=((int)((c>>>24)*opacity)<<24)|(c&0xffffff);
        if((c>>>24)!=255){
            if(used+4>soft.length)soft=java.util.Arrays.copyOf(soft,soft.length*2);
            m.peek().getPositionMatrix().transformPosition((float)p.x,(float)p.y,(float)p.z,temp);
            soft[used++]=temp.x;soft[used++]=temp.y;soft[used++]=temp.z;soft[used++]=Float.intBitsToFloat(c);
            return;
        }
        out.vertex(m.peek().getPositionMatrix(),(float)p.x,(float)p.y,(float)p.z)
            .color(c>>>16&255,c>>>8&255,c&255,c>>>24).texture(.5f,.5f)
            .overlay(OverlayTexture.DEFAULT_UV).light(c==GOLD||c==LIGHT?ACCENT:AMBIENT).normal(0,1,0);
    }
    private void q(Vec3d a,Vec3d b,Vec3d c,Vec3d d,int col){pt(a,col);pt(b,col);pt(c,col);pt(d,col);}
    private void line(Vec3d a,Vec3d b,double w,int col){
        Vec3d n=b.subtract(a).normalize(),u=n.crossProduct(abs(n.y)>.92?v(1,0,0):v(0,1,0)).normalize().multiply(w);
        Vec3d h=n.crossProduct(u);
        q(a.add(u),a.subtract(u),b.subtract(u),b.add(u),col);
        q(a.add(h),a.subtract(h),b.subtract(h),b.add(h),col);
    }
    private void glow(Vec3d a,Vec3d b,double w,int col){
        line(a,b,w*2.2,0x37ed4815);line(a,b,w*.74,col);
    }
    private static int shade(int c,double f){return (c&0xff000000)|((int)((c>>16&255)*f)<<16)|((int)((c>>8&255)*f)<<8)|(int)((c&255)*f);}
    private void box(double x,double y,double z,double w,double h,double d,int col){
        double l=x-w/2,r=x+w/2,a=y-h/2,b=y+h/2,n=z-d/2,f=z+d/2;
        var A=v(l,a,n);var B=v(r,a,n);var C=v(r,b,n);var D=v(l,b,n);
        var E=v(l,a,f);var F=v(r,a,f);var G=v(r,b,f);var H=v(l,b,f);
        q(E,F,G,H,col);q(B,A,D,C,shade(col,.76));q(A,E,H,D,shade(col,.68));q(F,B,C,G,shade(col,.88));
        q(D,H,G,C,col);q(A,B,F,E,shade(col,.52));
    }
    private void z(double degrees){m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float)degrees));}
    private void y(double degrees){m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float)degrees));}
    private void seal(){
        box(0,2,-.5,30,20,.2,0xff0c060b);
        m.push();m.translate(0,2,0);z(-24+6*t);
        for(int i=0;i<30;i++){
            double a=i*PI/15,b=a+.21;
            Vec3d p=v(1.65*cos(a),4*sin(a),0),s=v(1.65*cos(b),4*sin(b),0);
            q(Vec3d.ZERO,p,s,Vec3d.ZERO,i%2==0?0xff95142f:0xffe33b48);
            glow(p,s,.022,LIGHT);
            var crack=v(cos(a)*(1+rng.nextDouble()),sin(a)*1.6,.1);
            line(v(0,0,.15),crack,.07,INK);
            if(i%3==0)glow(crack,crack.multiply(6),.012,GOLD);
        }
        m.pop();
    }
    private void temple(){
        box(0,-.14,0,50,.24,50,0xff240911);
        box(0,13,0,50,.3,50,INK);
        for(int side=0;side<4;side++){
            m.push();y(side*90);
            for(int i=0;i<32;i++){
                double f=i/31.;
                box(0,i*.59-.8,-18,38,.61,.1,shade(0xffff5812,.08+.92*exp(-f*6)));
            }
            for(int i=-3;i<=3;i++){
                double x=4.8*i;
                box(x,5,-12,.84,12,.95,0xff65101b);
                box(x+.39,5,-11.51,.08,12,.05,0xffeb4620);
                for(int j=0;j<5;j++)box(x,1+j*2,-12,.93,.12,1.04,INK);
                line(v(x,10,-12),v(x+5,5,-12),.32,0xff3c0b12);
                for(int j=0;j<9;j++){
                    double px=x+rng.nextDouble()*4;
                    double h=.5+2*abs(sin(t*3+px));
                    q(v(px,0,-10),v(px+1.1,0,-10),v(px+.2+.4*sin(t*6+px),h,-10),v(px+.25,h*.55,-10),0x87e94b18);
                }
            }
            for(int i=0;i<5;i++)box(0,7+i*.34,-11,33-i,.18,.55,i==0?GOLD:0xff380a14);
            for(int j=-9;j<=9;j++){
                double x=j*1.38,h=6.3+.64*cos(j*1.3);
                line(v(x,h,-10),v(x+1.38,6.3+.64*cos((j+1)*1.3),-10),.065,0xffa05532);
                for(int k=0;k<4;k++)box(x+.14*(k%2),h-.24*k,-10,.33,.28,.04,0xffffcc99);
            }
            m.pop();
        }
        for(int j=0;j<48;j++){
            double a=j*2.4,b=a+1.8+sin(j)*.8,h=5.8+2*sin(j*5.1+.3*t);
            var a0=v(13*cos(a),h,13*sin(a));var b0=v(13*cos(b),h+1,13*sin(b));
            var mid=a0.lerp(b0,.5).add(0,-1.4,0);
            line(a0,mid,.026,0xffac0921);line(mid,b0,.026,RED);
            line(v(0,.004,0),v(16*cos(a),.004,16*sin(a)),.016,0xff76041b);
        }
        for(int i=0;i<260;i++){
            double x=rng.nextDouble()*28-14,z=rng.nextDouble()*22-11,h=(rng.nextDouble()*9+t*(.4+rng.nextDouble()))%9;
            line(v(x,h,z),v(x+.026,h+.065,z),.012,i%4==0?LIGHT:GOLD);
        }
    }
    private Vec3d slot(int i){
        int n=scene.ids().length;
        int cols=min(n,5),row=i/5;
        return v((i%5-(min(cols,n-5*row)-1)*.5)*1.55,
            (.94+.21*sin(i*2+t*2))*r(t,2,3.8)+.52*r(t,11.68,12)-.42*r(t,12,13),-1.5-row*1.85);
    }
    private void enemy(int i){
        var e=mc.world.getEntityById(scene.ids()[i]);
        if(e==null||!e.isAlive())return;
        memories.computeIfAbsent(i,id->new Memory(e.getHeight(),e.getWidth(),WhiteErase.mesh(mc,e)));
        var p=slot(i);
        m.push();
        try{
            m.translate(p.x,p.y,p.z);
            float scale=min(1f,2.3f/max(e.getHeight(),e.getWidth()));
            m.scale(scale,scale,scale);
            double recoil=0;
            for(double hit:new double[]{11.7,15.8,24.7})recoil+=max(0,1-abs(t-hit)*3);
            z(16*recoil*sin(i+1)+6*sin(2*t+i));
            mc.getEntityRenderDispatcher().getRenderer(e).render(e,e.getYaw(),0,m,ctx.consumers(),AMBIENT);
        }finally{m.pop();}
    }
    private void bind(int i){
        var e=mc.world.getEntityById(scene.ids()[i]);
        var memory=memories.get(i);
        if(memory==null)return;
        Vec3d p=slot(i);
        double scale=min(1,2.3/max(memory.height,memory.width)),h=memory.height*scale,w=memory.width*scale*.75+.14;
        if(e==null||!e.isAlive()){
            double fade=r(t,24.7,26.5);
            if(fade>=1)return;
            int color=((int)(210*(1-fade))<<24)|0x90112a;
            for(int j=0;j<memory.shape.size()/4*4;j++){
                var a=memory.shape.get(j);
                pt(p.add(a.x*scale+fade*sin(j/4),a.y*scale+fade*(j/4%7)*.41,a.z*scale),color);
            }
        }
        double progress=corroding()?r(t,1.4,3.6):r(t,.34,1.49);
        for(int j=0;j<3;j++){
            double a=j*2.1+i;
            var hook=p.add(w*cos(a),h*.64,w*sin(a));
            var anchor=p.add(5*cos(a),8,5*sin(a));
            line(anchor,anchor.lerp(hook,progress),.018,0xffee163a);
            Vec3d prev=hook;
            for(int k=1;k<=48;k++){
                double u=k/48.*progress,b=a+u*PI*5;
                var pt=p.add(w*cos(b),h*(.64+.24*sin(b*.54+j)),w*sin(b));
                line(prev,pt,.023,j==1?0xffff293c:0xff810323);
                prev=pt;
            }
        }
    }
    private static net.minecraft.client.model.ModelPart skinRig;
    private void playerHead(){
        flush();
        if(skinRig==null)skinRig=mc.getEntityModelLoader().getModelPart(slim()?net.minecraft.client.render.entity.model.EntityModelLayers.PLAYER_SLIM:net.minecraft.client.render.entity.model.EntityModelLayers.PLAYER);
        var skin=RenderLayer.getEntityCutoutNoCull(mc.player.getSkinTextures().texture());
        var buffer=ctx.consumers().getBuffer(skin);
        m.push();
        try{
            // The vanilla head is anchored at the neck, with its face on -Z.
            m.translate(0,-.223,.025);
            m.scale(.89f,-.89f,-.89f);
            skinRig.getChild("head").render(m,buffer,ACCENT,OverlayTexture.DEFAULT_UV);
            if(mc.player.isPartVisible(net.minecraft.entity.player.PlayerModelPart.HAT))
                skinRig.getChild("hat").render(m,buffer,ACCENT,OverlayTexture.DEFAULT_UV);
        }finally{m.pop();}
        if(ctx.consumers() instanceof VertexConsumerProvider.Immediate i)i.draw(skin);
        out=ctx.consumers().getBuffer(LAYER);
    }
    private static final RenderLayer ASH=RenderLayer.getEntityCutoutNoCull(Identifier.of("starblades","textures/ego/corrosion.png"));
    private static final RenderLayer CLOTH=RenderLayer.getEntityCutoutNoCull(Identifier.of("starblades","textures/ego/vestment.png"));
    private static final class Garment {
        static final java.util.Map<String,float[]> parts=load("vestment"),ash=load("corrosion");
        static java.util.Map<String,float[]> load(String name){
            try(var in=EgoStage.class.getResourceAsStream("/assets/starblades/"+name+".json");
                var reader=new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)){
                return new com.google.gson.Gson().fromJson(reader,new com.google.gson.reflect.TypeToken<java.util.Map<String,float[]>>(){}.getType());
            }catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
        }
    }
    private void cloth(String part,double px,double py){
        var layer=corroding()?ASH:CLOTH;
        flush();
        var buf=ctx.consumers().getBuffer(layer);
        var data=(corroding()?Garment.ash:Garment.parts).get(part);
        var mat=m.peek().getPositionMatrix();
        for(int i=0;i<data.length;i+=5)
            buf.vertex(mat,data[i]-(float)px,data[i+1]-(float)py,-data[i+2])
                .color(255,255,255,255).texture(data[i+3],data[i+4])
                .overlay(OverlayTexture.DEFAULT_UV).light(AMBIENT).normal(0,1,0);
        if(ctx.consumers() instanceof VertexConsumerProvider.Immediate buffers)buffers.draw(layer);
        out=ctx.consumers().getBuffer(LAYER);
    }
    private void actor(){
        double k=corroding()?r(t,4.1,4.94):r(t,4.48,5.68);
        double lean=r(t,6.44,7.1)-r(t,12,12.96)+r(t,13.8,15)-r(t,18,19.6)+r(t,23.7,24.4)-r(t,25,26.5);
        double finish=r(t,24.59,24.78);
        double cut=r(t,11.54,11.86)-r(t,12.51,13.45)+r(t,15.65,15.95)-r(t,18,19)+finish;
        // Change facing only between shots, never spin during the crossing.
        double facing=t<13.55?8+68*r(t,5.92,6.37):t<18?-82:78;
        m.push();m.translate(x(t),0,1);y(facing);
        double stride=.12+.67*lean;
        double hip=.75*cos(stride)+.125*sin(stride);
        flush();
        if(skinRig==null)skinRig=mc.getEntityModelLoader().getModelPart(slim()?net.minecraft.client.render.entity.model.EntityModelLayers.PLAYER_SLIM:net.minecraft.client.render.entity.model.EntityModelLayers.PLAYER);
        var skin=RenderLayer.getEntityCutoutNoCull(mc.player.getSkinTextures().texture());
        var buffer=ctx.consumers().getBuffer(skin);
        for(int s:new int[]{-1,1}){
            String side=s<0?"right":"left";
            var leg=skinRig.getChild(side+"_leg");
            m.push();
            try{
                m.translate(s*.13,hip,0);
                m.multiply(RotationAxis.POSITIVE_X.rotation((float)(-s*stride)));
                m.scale(1,-1,-1);
                m.translate(-leg.pivotX/16,-leg.pivotY/16,-leg.pivotZ/16);
                leg.render(m,buffer,ACCENT,OverlayTexture.DEFAULT_UV);
                if(mc.player.isPartVisible(s<0?net.minecraft.entity.player.PlayerModelPart.RIGHT_PANTS_LEG:net.minecraft.entity.player.PlayerModelPart.LEFT_PANTS_LEG))
                    skinRig.getChild(side+"_pants").render(m,buffer,ACCENT,OverlayTexture.DEFAULT_UV);
            }finally{m.pop();}
        }
        if(ctx.consumers() instanceof VertexConsumerProvider.Immediate i)i.draw(skin);
        out=ctx.consumers().getBuffer(LAYER);
        for(int s:new int[]{-1,1}){
            m.push();m.translate(s*.13,hip,0);
            m.multiply(RotationAxis.POSITIVE_X.rotation((float)(-s*stride)));
            cloth(s<0?"rightLeg":"leftLeg",s*1.9/16,.75);m.pop();
        }
        m.translate(0,hip,0);m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float)(41*lean)));
        cloth("body",0,.75);
        double rush=0;
        for(double h:new double[]{11.7,15.8,24.7}){
            double dt=t-h;
            rush+=exp(-dt*dt*19)-.36*exp(-pow(dt-.39,2)*24);
        }
        for(int s:new int[]{-1,1}){
            m.push();
            try{
                m.translate(s*.075,.375,-.194);
                y(s*(6+5*sin(3.6*t+s*.16)+12*lean+31*rush));
                z(s*(3*sin(4.6*t)+7*rush));
                m.translate(-s*.075,-.375,.194);
                cloth(s<0?"rightWing":"leftWing",0,.75);
            }finally{m.pop();}
        }
        if(!corroding())backSheath();
        m.push();m.translate(0,.75,0);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float)(-32*lean+15*(1-k))));
        if(!corroding())y(-18*(1-r(t,4.54,5.74))+14*(r(t,5,5.78)-r(t,5.88,6.45)));
        cloth("head",0,1.5);
        m.translate(0,.223,0);playerHead();m.pop();
        if(corroding())corrosionPose(hip,lean);
        else {
        double ready=r(t,18.86,19.62),draw=r(t,23.68,24.01),turn=r(t,24.01,24.39);
        
        Vec3d palm=v(-.53+.72*cut,.29+.65*lean-.7*cut,.42+.56*cut);
        // The planted blade and the hand share this exact transform at pickup.
        Vec3d grip=BONE_GRIP;
        double grab=r(t,12.51,13.45)-r(t,13.45,13.98);
        palm=palm.lerp(grip,grab);
        Vec3d back=BACK;
        Vec3d drawn=back.add(DRAW_AXIS.multiply(-.59*draw))
                .lerp(v(-.49,.49,.71),turn).add(-.28*sin(PI*turn),.15*sin(PI*turn),.38*sin(PI*turn));
        palm=palm.lerp(drawn,ready*(1-finish));
        double reach=r(t,18.4,18.86)-ready;
        double raise=r(t,4.2,5.84)-r(t,5.84,6.84);
        palm=palm.add(-.29*reach+.17*raise,.37*reach+.24*raise,.13*raise);
        palm=limb(-1,palm,hip,lean);
        limb(1,v(.54-.38*turn,.06+.32*turn,.26-.65*lean+.32*turn),hip,lean);
        if(t<12.51){
            double lift=r(t,4.6,6.85);
            weapon(palm,-90*lift,-90+142*lift-105*cut,0,1-r(t,12,12.51));
        }else if(t>=13.45 && t<18.4){
            double lift=r(t,13.45,13.98);
            weapon(palm,-90*lift,-90+126*lift-100*cut,1,1-r(t,17.9,18.4));
        }else if(t>=23.68){
            // Keep the edge behind the shoulder until it clears the hood.
            weapon(palm,-90*turn,-40+56*turn-68*finish,2,(.59*draw+1.09*turn)/1.68);
        }
        }
        m.pop();
    }
    private void corrosionPose(double hip,double lean){
        double first=r(t,11.52,11.86)-r(t,12.94,13.55);
        double second=r(t,15.63,15.96)-r(t,18.05,19.5);
        double raise=r(t,19.6,23.65),slam=r(t,24.64,24.82);
        double swing=first+second;
        Vec3d grip=v(-.54+.58*swing,.56+.31*lean-.57*swing,.54+.33*swing)
            .lerp(v(-.47,1.07,.56),raise).lerp(v(-.11,.23,.81),slam);
        grip=limb(-1,grip,hip,lean);
        limb(1,v(.54,.05,-.44*lean).lerp(grip.add(.07,-.1,-.13),raise),hip,lean);
        double pitch=-19+34*r(t,1.5,6)-136*swing+46*raise-104*slam;
        m.push();
        try{
            m.translate(grip.x,grip.y,grip.z);y(-90);z(pitch);
            weapon(Vec3d.ZERO,0,0,0,1);
        }finally{m.pop();}
    }
    private static final Vec3d BACK=atGrip(v(-.48,.99,-.31)), BONE_GRIP=atGrip(v(-.52,.52,.44));
    private static final Vec3d DRAW_AXIS=v(cos(toRadians(40)),-sin(toRadians(40)),0);
    private void backSheath(){
        m.push();
        try{
            m.translate(BACK.x,BACK.y,BACK.z);z(-40);
            box(.96,0,0,1.55,.142,.126,0xff211622);
            for(int j=0;j<12;j++){
                double x=.24+j*.128;
                box(x,0,0,.048,.15,.134,j%4==0?0xff781224:RED);
                line(v(x,-.073,.069),v(x+.083,.073,.069),.012,0xffe52a27);
            }
            box(.207,0,0,.052,.17,.158,GOLD);
            box(1.74,0,0,.082,.155,.144,0xffbf8440);
            if(t<23.68)handle(2);
        }finally{m.pop();}
    }
    private static boolean slim(){
        return mc.player.getSkinTextures().model()==net.minecraft.client.util.SkinTextures.Model.SLIM;
    }
    private static Vec3d atGrip(Vec3d target){
        Vec3d shoulder=v(-.34,.625,0);
        return shoulder.add(target.subtract(shoulder).normalize().multiply(.5));
    }
    private Vec3d limb(int s,Vec3d target,double hip,double lean){
        Vec3d shoulder=v(s*.34,.625,0);
        Vec3d axis=target.subtract(shoulder).normalize();
        Vec3d hand=shoulder.add(axis.multiply(.50));
        Vec3d elbow=shoulder.add(axis.multiply(.28));
        // The cuff, skin and grip all inherit one rigid shoulder transform.
        m.push();
        try{
            m.translate(shoulder.x,shoulder.y,shoulder.z);
            m.multiply(new org.joml.Quaternionf().rotationTo(0,-1,0,(float)axis.x,(float)axis.y,(float)axis.z));
            playerArm(s);
            m.scale(slim()?.88f:1.12f,.84f,1.05f);
            cloth(s<0?"rightArm":"leftArm",s*.4125,1.375);
        }finally{m.pop();}
        // Unpitch the fabric so its hem slides on the stage, independently of the arm.
        m.push();
        try{
            double a=toRadians(41*lean);
            m.multiply(RotationAxis.POSITIVE_X.rotation((float)-a));
            m.translate(0,-hip,0);
            Vec3d root=elbow.rotateX((float)-a).add(0,hip,0);
            double trail=.86+.86*lean;
            Vec3d hem=v(s*.69,.026,-trail);
            Vec3d fold=v(s*.66,.062,-trail*.49);
            fabric(root,fold,64,96);
            fabric(fold,hem,96,112);
        }finally{m.pop();}
        return hand;
    }
    private void playerArm(int s){
        flush();
        var skin=RenderLayer.getEntityCutoutNoCull(mc.player.getSkinTextures().texture());
        var buf=ctx.consumers().getBuffer(skin);
        String side=s<0?"right":"left";
        var arm=skinRig.getChild(side+"_arm");
        m.push();
        try{
            m.scale(1,-1,-1);
            m.translate(-arm.pivotX/16-s*(slim()?.5:1)/16.,-arm.pivotY/16,-arm.pivotZ/16);
            arm.render(m,buf,ACCENT,OverlayTexture.DEFAULT_UV);
            if(mc.player.isPartVisible(s<0?net.minecraft.entity.player.PlayerModelPart.RIGHT_SLEEVE:net.minecraft.entity.player.PlayerModelPart.LEFT_SLEEVE))
                skinRig.getChild(side+"_sleeve").render(m,buf,ACCENT,OverlayTexture.DEFAULT_UV);
        }finally{m.pop();}
        if(ctx.consumers() instanceof VertexConsumerProvider.Immediate i)i.draw(skin);
        out=ctx.consumers().getBuffer(LAYER);
    }
    private void fabric(Vec3d a,Vec3d b,int top,int bottom){
        var layer=corroding()?ASH:CLOTH;
        flush();
        var buf=ctx.consumers().getBuffer(layer);
        for(int j=0;j<4;j++){
            double u=j/4.,w=u+.25;
            for(int n=0;n<4;n++){
                double k=n==0||n==3?u:w;
                Vec3d p=(n<2?a:b).add((k-.5)*.57,.02*sin(PI*k),.044*cos(4*PI*k));
                buf.vertex(m.peek().getPositionMatrix(),(float)p.x,(float)p.y,(float)p.z)
                    .color(255,255,255,255).texture((float)((16+24*k)/256),(n<2?top:bottom)/256f)
                    .overlay(OverlayTexture.DEFAULT_UV).light(AMBIENT).normal(0,1,0);
            }
        }
        if(ctx.consumers() instanceof VertexConsumerProvider.Immediate i)i.draw(layer);
        out=ctx.consumers().getBuffer(LAYER);
    }
    // One mesh per blade, whether held, planted or suspended. Amount exposes the draw.
    private void weapon(Vec3d grip,double yaw,double roll,int kind,double amount){
        m.push();
        try{
            m.translate(grip.x,grip.y,grip.z);y(yaw);z(roll);
            handle(kind);
            if(amount<=0)return;
            for(int j=0;j<40;j++){
                double u=j/40.,w=(j+1)/40.;
                for(int s:new int[]{-1,1}){
                    Vec3d a=edge(kind,u,-1,s,amount),b=edge(kind,w,-1,s,amount);
                    Vec3d c=edge(kind,w,1,s,amount),d=edge(kind,u,1,s,amount);
                    Vec3d ridge=v(0,0,s*.009);
                    Vec3d l=a.lerp(d,.35).add(ridge),r=b.lerp(c,.35).add(ridge);
                    q(l,r,c,d,kind==0?0xff8f230e:kind==1?0xff754125:0xb8e8f4ff);
                    q(a,b,r,l,kind==0?0xffff7a0d:kind==1?0xffab7042:0xe2fffafa);
                    q(edge(kind,u,s,1,amount),edge(kind,w,s,1,amount),edge(kind,w,s,-1,amount),edge(kind,u,s,-1,amount),
                        kind==2?0xcce6edff:kind==1?0xff492514:s<0?GOLD:INK);
                    line(a,b,.008*(1-u*u),kind==0?0xffffed9a:kind==1?0xffd79960:LIGHT);
                }
                if(kind==0){
                    Vec3d p=edge(0,u,1,0,amount),end=edge(0,w,1,0,amount);
                    double h=(.043+.14*pow(sin(u*34-t*10),2))*sin(PI*u);
                    q(p,end,end.add(-.06,h,0),p.add(-.12,h*.54,0),0x9eff6410);
                }
            }
            if(kind==1)flesh(amount);
        }finally{m.pop();}
    }
    private static double taper(double u){return (1-.26*u)*(1-pow(u,18));}
    private static Vec3d edge(int kind,double u,double side,double face,double amount){
        double len=kind==0?2.94:kind==1?1.93:1.68;
        double width=kind==0?.063:kind==1?.068:.05;
        double a=u*amount,curve=len*(.055*a*a+.034*pow(a,5));
        return v(.18+len*a,curve+width*side*taper(u),.017*face*taper(u));
    }
    private void handle(int kind){
        box(-.09,0,0,.52,.092,.094,kind==2?RED:INK);
        box(-.35,0,0,.06,.116,.11,kind==1?GOLD:INK);
        for(int j=0;j<8;j++)line(v(-.34+j*.059,.05,.049),v(-.30+j*.059,-.05,.049),.012,kind==2?LIGHT:0xff694336);
        box(.16,0,0,.048,.30,.17,kind==2?LIGHT:GOLD);
        if(kind==1)for(int j=0;j<3;j++)
            line(v(-.28+j*.08,-.03,.03),v(-.03+j*.08,-.14-j*.045,.04),.019,INK);
    }
    // Flattened helical strands hug the two faces and curl around the spine.
    private static Vec3d strand(double u,double angle,double height,double amount){
        double y=cos(angle),z=sin(angle);
        double dy=copySign(pow(abs(y),.53),y),dz=copySign(pow(abs(z),.53),z);
        return edge(1,u,0,0,amount).add(0,(.073+height)*dy*taper(u),(.032+height)*dz*taper(u));
    }
    private void flesh(double amount){
        Vec3d[] points=new Vec3d[4];
        for(int layer=0;layer<2;layer++){
            int n=layer==0?144:84;
            for(int i=0;i<n;i++){
                double a=i/(double)n,b=(i+1.)/n;
                for(int band=0;band<3;band++){
                    for(int k=0;k<4;k++){
                        double x=k==0||k==3?a:b;
                        double u=.018+x*(layer==0?.887:.64);
                        double theta=(layer==0?16:-9)*PI*x+.52*sin(13*x)+layer*1.7;
                        double width=(layer==0?.022:.013)*(.78+.23*sin(37*x)+.13*sin(53*x))*pow(sin(PI*x),.32);
                        int j=k<2?band:band+1;
                        points[k]=strand(u+width*(j*2./3-1),theta,.009*layer+(j==1||j==2?.012:.002),amount);
                    }
                    q(points[0],points[1],points[2],points[3],band==0?0xff320811:band==1?shade(0xff8d1724,.83+.15*sin(19*a+layer)):0xff520a13);
                }
            }
        }
        if(t<13.45)for(int s:new int[]{-1,1})
            line(strand(.18,1.45,.02,amount),v(2.12,s*.71,.15*s),.012,0xffb91425);
    }
    private static int tint(int rgb,double opacity){
        return ((int)(254*Math.clamp(opacity,0,1))<<24)|(rgb&0xffffff);
    }
    // Camera-aligned dry brush cuts; fixed seeds keep fragments stable across frames.
    private void impactFrame(double phase,boolean vertical,boolean negative){
        var shot=camera(mc.getRenderTickCounter().getTickDelta(false));
        Vec3d f=Vec3d.fromPolar(shot.pitch(),shot.yaw());
        Vec3d right=f.crossProduct(v(0,1,0)).normalize(),up=right.crossProduct(f);
        Vec3d center=ctx.camera().getPos().subtract(origin).add(f.multiply(.48));
        Vec3d h=right.multiply(1.45),v=up.multiply(.82);
        double strength=sin(PI*Math.clamp(phase,.001,.999));
        int bg=negative?0xe4e2da:0xb70713;
        q(center.subtract(h).subtract(v),center.add(h).subtract(v),center.add(h).add(v),center.subtract(h).add(v),
            !corroding()&&negative?0xffffffff:tint(bg,(negative?.82:.57)*pow(strength,.32)));
        Vec3d axis=!corroding()&&vertical?right.subtract(up.multiply(.56)):vertical?up.add(right.multiply(-.16)):right.add(up.multiply(-.04));
        Vec3d side=vertical?right:up;
        center=center.subtract(f.multiply(.025));
        Random brush=new Random(vertical?294:831);
        int ink=tint(negative?0x100d14:0xfff5db,.93*pow(strength,.38));
        for(int i=0;i<43;i++){
            double offset=(brush.nextDouble()-.5)*.123;
            double length=.24+brush.nextDouble()*.78;
            Vec3d root=center.add(side.multiply(offset)).add(axis.multiply(brush.nextDouble()*.36-.18));
            Vec3d thick=side.multiply((.001+.012*brush.nextDouble())*strength);
            q(root.subtract(axis.multiply(length)),root.add(thick),root.add(axis.multiply(length)),root.subtract(thick),ink);
        }
        for(int i=0;i<58;i++){
            double a=brush.nextDouble()*2*PI;
            Vec3d ray=right.multiply(cos(a)).add(up.multiply(.56*sin(a)));
            Vec3d p=center.add(ray.multiply(.045+.24*brush.nextDouble()+.12*phase));
            Vec3d cross=right.multiply(-sin(a)).add(up.multiply(cos(a))).multiply(.0007+.006*brush.nextDouble());
            q(p,p.add(cross),p.add(ray.multiply(.54)),p.subtract(cross),ink);
        }
    }
    private void shards(Vec3d center,double age,boolean fire){
        if(age<0||age>1.55)return;
        double opacity=1-r(age,.3,1.55);
        for(int i=0;i<76;i++){
            double a=i*2.39996,velocity=2.6+4*pow(sin(i*17.),2);
            Vec3d d=v(cos(a),.82*sin(a),.43*cos(31*i));
            Vec3d p=center.add(d.multiply(velocity*(1-exp(-age*2.9)))).add(0,-age*age*1.44,0);
            Vec3d w=v(-sin(a),cos(a),0).multiply(.013+.036*pow(sin(i*3.),2));
            Vec3d blade=d.multiply(.15+.42*exp(-age*4));
            q(p.subtract(blade),p.add(w),p.add(blade.multiply(.4)),p.subtract(w),
                tint(i%4==0?RED:fire?GOLD:LIGHT,opacity));
        }
    }
    private void awakeningFinish(){
        if(t>=23.62&&t<24.1){
            double p=sin(PI*(t-23.62)/.48);
            Vec3d c=v(-4.38,1.56,1.51),d=v(5,-.23,.12);
            line(c.subtract(d),c.add(d),.047*p,0x94fd1928);
            line(c.subtract(d),c.add(d),.009*p,LIGHT);
        }
        double dt=(mc.world.getTime()-scene.start()+mc.getRenderTickCounter().getTickDelta(false)-Awakening.FINAL)/20.;
        impactSequence(dt);
        if(dt>=0&&dt<1.05)shards(v(2.82,2.23,.42),dt*1.65,false);
    }
    private void impactSequence(double dt){
        if(dt<-.36||dt>=.17)return;
        if(dt<-.17)impactFrame((dt+.36)/.19,false,true);
        else if(dt<-.05)impactFrame((dt+.17)/.12,true,false);
        else if(dt<.05)impactFrame((dt+.05)/.1,false,false);
        else if(dt<.17)impactFrame((dt-.05)/.12,true,true);
    }
    private void corrosionFinish(){
        double dt=(t-24.7)*(t<24.7?10.8/8.9:1.65/2.3);
        if(dt<-.36||dt>1.05)return;
        impactSequence(dt);
        Vec3d joint=v(-1.28,2.19,1.35);
        shards(joint,dt*1.65,true);
        double shock=r(dt,-.07,.015)*(1-r(dt,.06,.39));
        if(shock>0){
            for(int i=0;i<54;i++){
                double a=i*2.39996;
                Vec3d dir=v(cos(a),sin(a)*.32,.18*sin(i));
                Vec3d p=joint.add(dir.multiply(1.3+2*dt)),end=joint.add(dir.multiply(7+2*sin(i)));
                Vec3d edge=v(.08,.39*shock*sin(i*17),0);
                q(p,end,p.add(edge),joint,tint(i%3==0?LIGHT:GOLD,.72*shock));
            }
        }
        double reveal=r(dt,-.055,.035),fade=1-r(dt,.22,.86);
        if(reveal<=0)return;
        Vec3d prev=null,inner=null;
        for(int j=0;j<=64;j++){
            double u=j/64.,y=6.1-10.4*u*reveal;
            double width=(.095+.76*exp(-pow((dt-.12)*8.6,2))+.4*shock)*pow(sin(PI*u),.66);
            Vec3d p=joint.add(-.18*y+.022*sin(41*u),y,.22);
            Vec3d e=p.add(width,0,0);
            if(prev!=null){
                q(prev,p,e,inner,tint(0xfff9dc,fade));
                line(prev,p,width*.32,tint(0xff3015,.69*fade));
                line(inner,e,width*.13,tint(LIGHT,fade));
                if(j%6<4)line(prev.add(-.23,0,0),p.add(-.23,0,0),.023*fade,GOLD);
            }
            prev=p;inner=e;
        }
    }
    private void burningDomain(){
        // Burning screen of embers behind the captives.
        for(int i=0;i<88;i++){
            double u=i*.61803398875,xx=17*(u-floor(u)) -8.5;
            double phase=t*(.35+.14*sin(i))+i*.27;
            double h=6*(phase-floor(phase));
            Vec3d p=v(xx+.38*sin(phase*6),h,-6+2*sin(i*13));
            line(p,p.add(.06,.12+.16*abs(sin(i)),0),.018,GOLD);
            double flame=(.65+.48*sin(i*3+7*t))*(1+.56*r(t,11,16));
            q(v(xx-.31,0,-8),v(xx+.39,0,-8),v(xx+.42*sin(t*8+i),flame*2,-8),
                v(xx-.2,flame,-8),0x99ff3810);
        }
        double visible=1-r(t,24.70,24.96);
        if(visible>0){
            double saved=opacity;
            try{
                opacity=visible;
                Vec3d grip=v(-1.37,3.28,1.35);
                for(int j=-1;j<=1;j++)line(grip.add(j*.03,.32,0),v(j*1.84,9,1.35),.008,RED);
                weapon(grip,0,-90+2*sin(t*2),2,1);
            }finally{opacity=saved;}
        }
    }
    private void fireTrail(){
        for(double hit:new double[]{11.7,15.8}){
            if(!corroding()&&hit!=11.7)continue;
            double age=t-hit;
            if(age<-.19||age>.97)continue;
            double reveal=r(age,-.19,.09),power=1-r(age,.06,.97);
            for(int i=0;i<50;i++){
                double u=i/50.,xx=(hit==11.7?1:-1)*(u*14-7);
                if(u>reveal)break;
                Vec3d a=v(xx,1.5+.36*sin(u*PI),.14);
                Vec3d b=a.add(hit==11.7?.29:-.29,0,0);
                double height=power*sin(PI*u)*(.75+.62*sin(i*31+t*17));
                q(a,b,b.add(.24,height*.54,0),a.add(.34,height,0),0xbaff4706);
                glow(a,b,.156*power,GOLD);
            }
        }
    }
    private void effects(){
        fireTrail();
        if(corroding())corrosionFinish();else awakeningFinish();
        for(int j=0;j<(t>=23.65?5:24);j++){
            double a=j*2.4+t*.6;
            var p=v(x(t),1,1);
            line(p.add(.3*cos(a),.18*sin(j),.3*sin(a)),p.add(8*cos(a),3*sin(j*4),8*sin(a)),.009,0xbbe70826);
        }
        for(double hit:new double[]{11.7,15.8}){
            double dt=t-hit;
            if(dt<-.55||dt>1.45)continue;

            if(!corroding()){
                // One straight crossing streak per strike.
                double strength=r(dt,-.12,.01)*(1-r(dt,.08,.49));
                if(strength<=0)continue;
                double sign=hit==11.7?1:-1;
                for(int i=0;i<36;i++){
                    double a=i/36.,b=(i+1)/36.;
                    Vec3d from=v(sign*(14*a-7),1.3+.47*a,-.5);
                    Vec3d to=v(sign*(14*b-7),1.3+.47*b,-.5);
                    double width=.132*strength*sin(PI*(a+b)*.5);
                    glow(from,to,width,sign>0?GOLD:LIGHT);
                }
                shards(v(0,1.52,0),dt*3,false);
                continue;
            }
            double power=r(dt,-.55,0)*(1-r(dt,.08,1.45));
            Vec3d p=v(0,1.85,-1);
            for(int j=0;j<6;j++){
                double a=t*6+j*2.3,radius=5.2*(1+.32*dt+j*.054);
                Vec3d prev=null;
                for(int l=0;l<=44;l++){
                    double u=l/44.,b=a+u*4.8;
                    var next=p.add(radius*cos(b),radius*.14*sin(b+j),radius*sin(b)*.65);
                    if(prev!=null)glow(prev,next,(j==0?.119:.031)*power*sin(PI*u),GOLD);
                    prev=next;
                }
            }
            if(abs(dt)<.14){
                glow(p.add(-12,0,.4),p.add(12,0,.4),.096*power,LIGHT);
                for(int j=0;j<24;j++){
                    double a=j*2.4;
                    line(p,p.add(9*cos(a),6*sin(a),.5),.021,LIGHT);
                }
            }
        }
    }
}
