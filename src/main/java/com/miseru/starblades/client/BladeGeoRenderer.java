package com.miseru.starblades.client;

import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.DimensionalCutTimeline;
import com.miseru.starblades.SwordDance;
import com.miseru.starblades.item.BladeGeoItem;
import com.miseru.starblades.item.ModItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import java.util.TreeMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Uses the same bone-origin sampling hook verified in PalermoItemRenderer. */
public final class BladeGeoRenderer extends GeoItemRenderer<BladeGeoItem> {
    static boolean specialSheath;
    static AbstractClientPlayerEntity equipmentOwner;
    private ModelTransformationMode context;
    private AbstractClientPlayerEntity owner;
    private long key;
    private final TreeMap<Integer,Vec3d> points=new TreeMap<>();
    private static final ThreadLocal<Float> SPACE_SLASH_AGE = new ThreadLocal<>();
    private static final ThreadLocal<Float> DIHUI_HOLD_AGE = new ThreadLocal<>();

    static Float spaceSlashAge(){return SPACE_SLASH_AGE.get();}
    static Float dihuiHoldAge(){return DIHUI_HOLD_AGE.get();}


    public BladeGeoRenderer(BladeGeoItem item){super(new BladeGeoModel(item));}

    private static boolean first(ModelTransformationMode m){return DihuiFirstPerson.rendering()||m==ModelTransformationMode.FIRST_PERSON_RIGHT_HAND||m==ModelTransformationMode.FIRST_PERSON_LEFT_HAND;}
    private static boolean held(ModelTransformationMode m){return first(m)||m==ModelTransformationMode.THIRD_PERSON_RIGHT_HAND||m==ModelTransformationMode.THIRD_PERSON_LEFT_HAND;}
    private static boolean right(ModelTransformationMode m){return m==ModelTransformationMode.FIRST_PERSON_RIGHT_HAND||m==ModelTransformationMode.THIRD_PERSON_RIGHT_HAND;}
    private static Hand hand(AbstractClientPlayerEntity p,ModelTransformationMode m){return BladeHandLayout.handForSide(p,!right(m));}
    private static AbstractClientPlayerEntity findOwner(ItemStack stack,ModelTransformationMode mode){
        var c=MinecraftClient.getInstance();if(c.world==null||!held(mode)||GhostRenderer.renderingSynthetic())return null;
        // First-person ownership is needed for iaido sheath visibility, but its
        // camera-local matrices are never submitted as world-space blade trails.
        if(first(mode)){
            var p=c.player;
            return p!=null&&BladePresentation.stack(p,hand(p,mode)).isOf(stack.getItem())?p:null;
        }
        // Never choose another player merely because they hold the same item type.
        for(var p:c.world.getPlayers())if(BladePresentation.isVisualProxyFor(p,hand(p,mode),stack))return p;
        return null; // Exclude inventory, dropped items and synthetic ghost copies.
    }
    @Override public void render(ItemStack stack,ModelTransformationMode mode,MatrixStack matrices,VertexConsumerProvider consumers,int light,int overlay){
        context=mode;owner=findOwner(stack,mode);points.clear();
        var wearer=owner!=null?owner:equipmentOwner;
        boolean previousSpecial=specialSheath;
        specialSheath=BladeRenderContext.current()==BladeRenderContext.Purpose.SPECIAL_EMPTY || BladeRenderContext.current()==BladeRenderContext.Purpose.SPECIAL_LOADED || wearer!=null && (wearer==MinecraftClient.getInstance().player ? com.miseru.starblades.SheathStorage.carriesRenketsuen(wearer) : (GhostRenderer.wearState(wearer.getId()) & 16)!=0);
        if(owner!=null) {
            key=((long)owner.getId()<<4)|(right(mode)?1:0)|(first(mode)?2:0);
        }
        Float previousSpaceSlashAge=SPACE_SLASH_AGE.get();
        Float previousDihuiHoldAge=DIHUI_HOLD_AGE.get();
        float tickDelta=MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
        float currentPhaseAge=owner==null?0.0f:BladeAnimations.phaseAge(owner.getId(),tickDelta);
        boolean autoStow=owner!=null && com.miseru.starblades.AutoSheathTimeline.isStow(BladeAnimations.currentPhase(owner.getId()));
        if(autoStow) currentPhaseAge=SpaceSlashPoseAnimator.autoStowAge(currentPhaseAge);
        if(autoStow || owner!=null&&stack.isOf(ModItems.DI_HUI_STAR_BLADE)
                &&SpaceSlashPoseAnimator.active(BladeAnimations.currentPhase(owner.getId()),currentPhaseAge)){
            SPACE_SLASH_AGE.set(currentPhaseAge);
        }else SPACE_SLASH_AGE.remove();
        if(owner!=null&&stack.isOf(ModItems.DI_HUI_STAR_BLADE)&&DihuiHoldPose.active(owner))
            DIHUI_HOLD_AGE.set(owner.age+tickDelta);
        else DIHUI_HOLD_AGE.remove();
        try{
            matrices.push();
            try {
                boolean supportSaya=owner!=null
                        ?BladePresentation.isSupportHand(owner,hand(owner,mode))
                        :GhostRenderer.renderingSynthetic()&&BladeRenderContext.current()==BladeRenderContext.Purpose.SHEATH_ONLY;
                boolean actualBladeHand = owner != null
                        && BladePresentation.isBladeHand(owner, hand(owner, mode), stack.getItem());
                if(actualBladeHand&&(stack.isOf(ModItems.DI_HUI_STAR_BLADE)||stack.isOf(ModItems.TIAN_SHA_STAR_BLADE))){
                    int phase=BladeAnimations.currentPhase(owner.getId());
                    float age=BladeAnimations.phaseAge(owner.getId(),MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false));
                    if(stack.isOf(ModItems.TIAN_SHA_STAR_BLADE)&&TianshaDancePose.active(phase)){
                        DihuiComboPose.weapon(matrices,phase,age,!right(mode));
                    }else if(stack.isOf(ModItems.DI_HUI_STAR_BLADE)&&CallistoThrustPose.active(phase)){
                        CallistoThrustPose.weapon(matrices,phase,age,first(mode));
                    }else if(stack.isOf(ModItems.TIAN_SHA_STAR_BLADE)&&ImportedSkillPose.active(phase)){
                        ImportedSkillPose.weapon(matrices,phase,age);
                    }else if(stack.isOf(ModItems.DI_HUI_STAR_BLADE)){
                        if(ReunionPose.active(phase)){
                            if(first(mode))ReunionPose.firstPersonWeapon(matrices,age);
                            else ReunionPose.weapon(matrices,age);
                        }else if(FuriosoPose.active(phase))FuriosoPose.weapon(matrices,phase,age);
                        else if(phase!=22)
                            DihuiComboPose.weapon(matrices,phase,age,!right(mode));
                    }
                    if(!first(mode))BranchFinishPose.wrist(matrices,phase,age);
                }else if(GhostRenderer.renderingSynthetic()&&BladeRenderContext.replayPose()!=null){
                    var replay=BladeRenderContext.replayPose();
                    if(stack.isOf(ModItems.DI_HUI_STAR_BLADE)){
                        if(CallistoThrustPose.active(replay.phase()))CallistoThrustPose.weapon(matrices,replay.phase(),replay.tick(),false);
                        else if(replay.phase()==SwordDance.FREE_THRUST)SpaceSlashPoseAnimator.aimThrust(matrices,SpaceSlashPoseAnimator.thrustAge(replay.phase(),replay.tick()));
                        else if(ReunionPose.active(replay.phase()))ReunionPose.weapon(matrices,replay.tick());
                        else if(FuriosoPose.active(replay.phase()))FuriosoPose.weapon(matrices,replay.phase(),replay.tick());
                        else if(ImportedSkillPose.active(replay.phase()))ImportedSkillPose.weapon(matrices,replay.phase(),replay.tick());
                        else DihuiComboPose.weapon(matrices,replay.phase(),replay.tick(),!right(mode));
                        if(!supportSaya)BranchFinishPose.wrist(matrices,replay.phase(),replay.tick());
                    }else if(stack.isOf(ModItems.TIAN_SHA_STAR_BLADE)){
                        if(TianshaDancePose.active(replay.phase()))DihuiComboPose.weapon(matrices,replay.phase(),replay.tick(),!right(mode));
                        else if(ImportedSkillPose.active(replay.phase()))ImportedSkillPose.weapon(matrices,replay.phase(),replay.tick());
                    }
                }
                if (held(mode)) {
                    boolean dihui = stack.isOf(ModItems.DI_HUI_STAR_BLADE);
                    // ItemRenderer has already subtracted the baked model centre.
                    matrices.translate(.5, .5, .5);
                    matrices.scale(1.13f, 1.13f, 1.13f);
                    if (first(mode)) {
                        float size=owner!=null && !BladeAnimations.isBladeDrawn(owner,stack.getItem()) ? 1f : supportSaya && !autoStow && owner!=null && BladeAnimations.currentPhase(owner.getId())!=22 ? .83f : 1.24f;
                        matrices.scale(size,size,size);
                    }
                    else if (!dihui) matrices.scale(1.22f, 1.22f, 1.22f);
                    boolean loaded = owner != null && !BladeAnimations.isBladeDrawn(owner, stack.getItem());
                    if (loaded && BladePresentation.idleCarry(owner)) {
                        if (DihuiFirstPerson.rendering() || first(mode)) matrices.scale(1.90f, 1.90f, 1.90f);
                        // Turn the saya across the hip, with the hilt forward of the palm.
                        matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(right(mode) ? 168 : -168));
                    }
                    if (actualBladeHand && !loaded && !supportSaya) {
                        int phase = BladeAnimations.currentPhase(owner.getId());
                        if (phase < 0 || phase == SwordDance.BRANCH_IDLE || SwordDance.isDual(phase)) {
                            // Cant the cutting plane outward at the palm before aligning the hilt.
                            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees((right(mode) ? -1 : 1)*(first(mode)?8:28)));
                        }
                    }
                    if (owner != null && (DihuiFirstPerson.rendering() || first(mode)) && supportSaya && !loaded
                            && !autoStow && !SpaceSlashPoseAnimator.active(BladeAnimations.currentPhase(owner.getId()),currentPhaseAge)
                            && BladeAnimations.currentPhase(owner.getId()) != 22) {
                        matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(180));
                    }
                    if (!autoStow && owner != null && (loaded && BladePresentation.idleCarry(owner)
                            || supportSaya && (BladeAnimations.currentPhase(owner.getId()) < 0
                            || BladeAnimations.currentPhase(owner.getId()) == SwordDance.BRANCH_IDLE
                            || SwordDance.isNormal(BladeAnimations.currentPhase(owner.getId()))))) {
                        matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(180));
                        if (supportSaya && !DihuiFirstPerson.rendering() && !first(mode)) {
                            // Reverse the longitudinal axis around the curve axis at the palm.
                            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(180));
                        }
                    }
                    if(actualBladeHand && !supportSaya && BladeAnimations.currentPhase(owner.getId())==SwordDance.FREE_THRUST)
                        SpaceSlashPoseAnimator.aimThrust(matrices,SpaceSlashPoseAnimator.thrustAge(SwordDance.FREE_THRUST,currentPhaseAge));
                    float centre = supportSaya || loaded ? 1f : 0f;
                    if (loaded && (autoStow || dihui && BladeAnimations.currentPhase(owner.getId()) == 22))
                        centre = SpaceSlashPoseAnimator.loadedGripProgress(currentPhaseAge);
                    float hiltY = dihui ? -2.75f : -2.25f;
                    float carryY = loaded ? (dihui ? 6.5f : 5.5f) : (dihui ? 12.335f : 10.685f);
                    float gripY = net.minecraft.util.math.MathHelper.lerp(centre, hiltY, carryY);
                    float gripZ = net.minecraft.util.math.MathHelper.lerp(centre, dihui ? .14f : .1f, loaded ? .42f : (dihui ? 1.225f : .843f));
                    if (autoStow || owner != null && dihui && BladeAnimations.currentPhase(owner.getId()) == 22) {
                        if (currentPhaseAge < DimensionalCutTimeline.SHEATH_START) {
                            if (!supportSaya) SpaceSlashPoseAnimator.aimThrust(matrices, currentPhaseAge);
                        } else {
                            float distance = SpaceSlashPoseAnimator.alignSheathing(matrices, owner, currentPhaseAge, supportSaya);
                            if (supportSaya) {
                                float lock = SpaceSlashPoseAnimator.insertionProgress(currentPhaseAge);
                                gripY += lock * (distance + hiltY - gripY);
                                gripZ += lock * (.14f - gripZ);
                            }
                        }
                    }
                    matrices.translate(-.5, -.51 - gripY / 16, -.5 - gripZ / 16);
                }
                super.render(stack,mode,matrices,consumers,light,overlay);
            } finally {
                matrices.pop();
            }
            var replay=BladeRenderContext.replayPose();
            if(replay!=null&&!GhostRenderer.frozenBlade()&&GhostRenderer.renderingSynthetic()&&stack.isOf(ModItems.DI_HUI_STAR_BLADE)
                    &&BladeRenderContext.current()!=BladeRenderContext.Purpose.SHEATH_ONLY&&points.size()==9){
                // Each clone owns its own sample history, independent of the live actor and other clones.
                BladeTrailRenderer.submitBoneChain(-replay.eventId(),replay.eventId(),replay.phase(),new ArrayList<>(points.values()),ReunionPose.active(replay.phase())?ReunionPose.trailActive(replay.phase(),replay.tick())
                        :FuriosoPose.active(replay.phase())?FuriosoPose.trailActive(replay.phase(),(long)replay.tick())
                        :HuntPose.active(replay.phase())?HuntPose.trailActive(replay.tick())
                        :SwordDance.trailActive(replay.phase(),(long)replay.tick()),false);
            }
            if(owner!=null&&!first(mode)
                    && BladePresentation.isBladeHand(owner, hand(owner, mode), stack.getItem())
                    && BladeAnimations.isBladeDrawn(owner, stack.getItem()) && points.size()==9){
                // Only build a swept surface while the actual held hand is swinging.
                boolean active=BladeAnimations.trails(owner.getId(),hand(owner,mode));
                BladeTrailRenderer.submitBoneChain(key,BladeAnimations.currentSequence(owner.getId()),BladeAnimations.currentTrailStage(owner.getId()),new ArrayList<>(points.values()),active,stack.isOf(ModItems.TIAN_SHA_STAR_BLADE));
            }
        }finally{
            if(previousSpaceSlashAge==null)SPACE_SLASH_AGE.remove();else SPACE_SLASH_AGE.set(previousSpaceSlashAge);
            if(previousDihuiHoldAge==null)DIHUI_HOLD_AGE.remove();else DIHUI_HOLD_AGE.set(previousDihuiHoldAge);
            specialSheath=previousSpecial;points.clear();owner=null;context=null;
        }
    }
    @Override public net.minecraft.client.render.RenderLayer getRenderType(BladeGeoItem item, net.minecraft.util.Identifier texture,
            VertexConsumerProvider source, float partialTick) {
        if (GhostRenderer.renderingSynthetic())
            return net.minecraft.client.render.RenderLayer.getEntityTranslucentEmissive(texture,false);
        return super.getRenderType(item,texture,source,partialTick);
    }

    @Override public void renderCubesOfBone(MatrixStack matrices,GeoBone bone,VertexConsumer buffer,int light,int overlay,int color){
        if (GhostRenderer.renderingSynthetic()) color = GhostRenderer.weaponTint();
        String boneName = bone.getName();
        boolean supportSaya = owner != null
                && BladePresentation.isSupportHand(owner,hand(owner,context));
        boolean sheathOnly = BladeRenderContext.current()==BladeRenderContext.Purpose.SPECIAL_EMPTY || supportSaya
                || BladeRenderContext.current() == BladeRenderContext.Purpose.SHEATH_ONLY;
        Item activeBlade = owner == null ? null : BladeAnimations.activeBlade(owner);
        boolean actualBladeHand = owner != null && activeBlade != null
                && BladePresentation.isBladeHand(owner, hand(owner, context), activeBlade);
        boolean drawnBladeHand = actualBladeHand
                && BladeAnimations.isBladeDrawn(owner, activeBlade);

        // The integrated model has two independent top-level bones:
        // sword (+ tassel/trail anchors) and sheath. Selectively render those bones.
        if (sheathOnly && (boneName.equals("sword") || boneName.equals("tassel") || boneName.startsWith("trail_"))) return;
        if (!sheathOnly && (drawnBladeHand || GhostRenderer.renderingSynthetic()) && boneName.equals("sheath")) return;

        boolean replayBlade=GhostRenderer.renderingSynthetic()&&BladeRenderContext.replayPose()!=null&&!sheathOnly;
        if((drawnBladeHand||replayBlade) && boneName.startsWith("trail_")){
            int i=Integer.parseInt(boneName.substring(6));
            if(i>=0&&i<9){
                var mat=new Matrix4f(matrices.peek().getPositionMatrix());
                mat.translate(bone.getPivotX()/16f,bone.getPivotY()/16f,bone.getPivotZ()/16f);
                Vector3f v=mat.transformPosition(new Vector3f());
                var camera=MinecraftClient.getInstance().gameRenderer.getCamera();
                Vec3d pos=camera.getPos().add(v.x,v.y,v.z);points.put(i,pos);
            }
        }
        if (boneName.equals("tassel") && (held(context) || BladeRenderContext.current() == BladeRenderContext.Purpose.BACK)) {
            var camera = MinecraftClient.getInstance().gameRenderer.getCamera();
            Vector3f down = new Vector3f(0,-1,0);
            if (!first(context)) new org.joml.Quaternionf(camera.getRotation()).conjugate().transform(down);
            new Matrix4f(matrices.peek().getPositionMatrix()).invert().transformDirection(down).normalize();
            matrices.push();
            try {
                matrices.translate(bone.getPivotX()/16f,bone.getPivotY()/16f,bone.getPivotZ()/16f);
                matrices.multiply(new org.joml.Quaternionf().rotationTo(new Vector3f(0,-1,0),down));
                matrices.translate(-bone.getPivotX()/16f,-bone.getPivotY()/16f,-bone.getPivotZ()/16f);
                super.renderCubesOfBone(matrices,bone,buffer,light,overlay,color);
            } finally { matrices.pop(); }
            return;
        }
        super.renderCubesOfBone(matrices,bone,buffer,light,overlay,color);
    }
}
