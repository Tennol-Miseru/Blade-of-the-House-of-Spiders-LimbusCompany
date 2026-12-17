package com.miseru.starblades.client;

import com.miseru.starblades.item.BladeGeoItem;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedItemGeoModel;

/** Per-render-pass adapter for the hand-following Y-key sheathing pose and tassel secondary motion. */
public final class BladeGeoModel extends DefaultedItemGeoModel<BladeGeoItem> {
    public BladeGeoModel(BladeGeoItem item) {
        super(Identifier.of("starblades", item.modelKey()));
    }

    private boolean standard(BladeGeoItem item){
        return item.modelKey().equals("tian_sha_star_blade") && !BladeGeoRenderer.specialSheath;
    }
    @Override public Identifier getModelResource(BladeGeoItem item){
        return standard(item)?Identifier.of("starblades","geo/item/tiansha_standard.geo.json"):super.getModelResource(item);
    }
    @Override public Identifier getTextureResource(BladeGeoItem item){
        if (item.modelKey().equals("tian_sha_star_blade"))
            return Identifier.of("starblades", standard(item) ? "textures/item/tiansha_standard.png" : "textures/item/tian_sha_star_blade_geo.png");
        return super.getTextureResource(item);
    }

    @Override
    public void setCustomAnimations(BladeGeoItem animatable, long instanceId,
                                    AnimationState<BladeGeoItem> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        Float phaseAge = BladeGeoRenderer.spaceSlashAge();
        Float holdAge = BladeGeoRenderer.dihuiHoldAge();
        if (phaseAge != null) {
            SpaceSlashPoseAnimator.applyWeaponBones(this, SpaceSlashPoseAnimator.localSeconds(phaseAge));
        } else if (holdAge != null) {
            DihuiHoldPose.applyWeaponBones(this, holdAge);
        } else {
            SpaceSlashPoseAnimator.resetWeaponBones(this);
        }
    }
}
