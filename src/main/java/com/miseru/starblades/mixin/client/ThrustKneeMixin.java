package com.miseru.starblades.mixin.client;

import com.miseru.starblades.client.ThrustKnee;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;

@Mixin(ModelPart.class)
public abstract class ThrustKneeMixin implements ThrustKnee {
    @Shadow @Final private List<ModelPart.Cuboid> cuboids;
    @Unique private float starblades$angle;
    @Unique private float starblades$torso;
    @Unique private float starblades$chestPitch;
    public float starblades$spinePitch(){ return starblades$chestPitch; }
    public void starblades$spinePitch(float angle){ starblades$chestPitch=angle; }
    public float starblades$twist(){ return starblades$torso; }
    public void starblades$twist(float radians){ starblades$torso=radians; }
    public float starblades$bend(){ return starblades$angle; }
    public void starblades$bend(float radians){ starblades$angle=radians; }

    @Inject(method="copyTransform",at=@At("TAIL"))
    private void starblades$copy(ModelPart from, CallbackInfo ci){
        starblades$chestPitch=((ThrustKnee)(Object)from).starblades$spinePitch();
        starblades$torso=((ThrustKnee)(Object)from).starblades$twist();
        starblades$angle=((ThrustKnee)(Object)from).starblades$bend();
    }

    @Inject(method="renderCuboids",at=@At("HEAD"),cancellable=true)
    private void starblades$render(MatrixStack.Entry entry, VertexConsumer out, int light, int overlay, int color, CallbackInfo ci){
        if(Math.abs(starblades$angle) < .001f && Math.abs(starblades$torso) < .001f && Math.abs(starblades$chestPitch)<.001f) return;
        float joint=starblades$angle<0 ? 4 : 6;
        for(var cube:cuboids) for(var face:((KneeFaces)(Object)cube).starblades$faces()){
            boolean above=false, below=false;
            for(var v:face.vertices){ above |= v.pos.y < joint; below |= v.pos.y > joint; }
            if(above) starblades$face(face,false,entry,out,light,overlay,color);
            if(below || !above) starblades$face(face,true,entry,out,light,overlay,color);
        }
        ci.cancel();
    }

    @Unique private void starblades$face(ModelPart.Quad f, boolean shin, MatrixStack.Entry entry, VertexConsumer out,int light,int overlay,int color){
        float joint=starblades$angle<0 ? 4 : 6;
        float a=shin?starblades$angle:0;
        float ny=(float)(f.direction.y*Math.cos(a)-f.direction.z*Math.sin(a));
        float nz=(float)(f.direction.y*Math.sin(a)+f.direction.z*Math.cos(a));
        for(int i=0;i<4;i++){
            var v=f.vertices[i];
            float x=v.pos.x,y=v.pos.y,z=v.pos.z,u=v.u,t=v.v;
            if(shin ? y<joint : y>joint){
                var other=f.vertices[(i+1)%4];
                if(other.pos.y==y) other=f.vertices[(i+3)%4];
                float k=(joint-y)/(other.pos.y-y);
                x+=(other.pos.x-x)*k; z+=(other.pos.z-z)*k;
                u+=(other.u-u)*k; t+=(other.v-t)*k; y=joint;
            }
            if (starblades$torso != 0 || starblades$chestPitch != 0) {
                float twist=starblades$torso*Math.clamp((12-y)/10,0,1);
                float co=(float)Math.cos(twist), si=(float)Math.sin(twist);
                float pitch=starblades$chestPitch; // Rigid hip hinge; only axial twist varies along the spine.
                float cp=(float)Math.cos(pitch), sp=(float)Math.sin(pitch);
                float depth=co*z-si*x, nzTwist=co*f.direction.z-si*f.direction.x;
                out.vertex(entry,(co*x+si*z)/16,(12+(y-12)*cp-depth*sp)/16,((y-12)*sp+depth*cp)/16).color(color).texture(u,t)
                        .overlay(overlay).light(light).normal(entry,co*f.direction.x+si*f.direction.z,
                                cp*f.direction.y-sp*nzTwist,sp*f.direction.y+cp*nzTwist);
                continue;
            }
            // Both strips share the same half-rotated knee ring and original face UVs.
            float angle=y==joint?starblades$angle*.5f:a;
            float dy=y-joint, cs=(float)Math.cos(angle), sn=(float)Math.sin(angle);
            out.vertex(entry,x/16,(joint+dy*cs-z*sn)/16,(dy*sn+z*cs)/16)
                    .color(color).texture(u,t).overlay(overlay).light(light).normal(entry,f.direction.x,ny,nz);
        }
    }
}
