package com.miseru.starblades.client;

import com.miseru.starblades.BladeHandLayout;
import com.miseru.starblades.BladeStance;
import com.miseru.starblades.SwordDance;
import com.miseru.starblades.item.ModItems;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * Daily Di Hui carry stance imported from the user's Blockbench preview model.
 *
 * The source project's default pose is the hold pose: sword is parented to
 * right_arm, sheath is parented to left_arm, and both arm groups have zero
 * authored rotation.  The `持刀.player.new` loop contains no arm rotation
 * tracks; it deliberately relies on that model-default pose.  Consequently we
 * do not apply the older overhead-sheathe animation to the idle stance.
 */
public final class DihuiHoldPose {
    private DihuiHoldPose() {}

    /** Only use the model-default two-hand carry while Di Hui is drawn and idle. */
    public static boolean active(AbstractClientPlayerEntity player) {
        int phase = BladeAnimations.currentPhase(player.getId());
        boolean idlePhase = phase < 0 || phase == SwordDance.BRANCH_IDLE;
        return idlePhase
                && BladeHandLayout.managed(player)
                && BladeAnimations.activeRole(player) == BladeStance.Role.DIHUI
                && BladeAnimations.activeBlade(player) == ModItems.DI_HUI_STAR_BLADE
                && BladeAnimations.isBladeDrawn(player, ModItems.DI_HUI_STAR_BLADE);
    }

    /**
     * Match the source Blockbench default: both arms rest naturally at the
     * sides while the sword and saya are attached to their respective hands.
     * EMPTY is set before vanilla calculates arm angles, preserving walk swing.
     */
    public static void prepareModel(PlayerEntityModel<?> model) {
        model.rightArmPose = BipedEntityModel.ArmPose.EMPTY;
        model.leftArmPose = BipedEntityModel.ArmPose.EMPTY;
    }

    /** Keep clothing layers aligned without replacing the vanilla default pose. */
    public static void apply(PlayerEntityModel<?> model, float ageTicks) {
        model.jacket.copyTransform(model.body);
        model.hat.copyTransform(model.head);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
    }

    /**
     * Idle carry uses the integrated item's rest transforms from its GeoModel.
     * Reset only sword and sheath so the item's own idle tassel animation remains
     * active; never replay the obsolete overhead-sheathe weapon offsets here.
     */
    public static void applyWeaponBones(GeoModel<?> model, float ageTicks) {
        reset(model.getBone("sword").orElse(null));
        reset(model.getBone("sheath").orElse(null));
    }

    private static void reset(GeoBone bone) {
        if (bone == null) return;
        var initial = bone.getInitialSnapshot();
        if (initial == null) return;
        bone.setRotX(initial.getRotX());
        bone.setRotY(initial.getRotY());
        bone.setRotZ(initial.getRotZ());
        bone.setPosX(initial.getOffsetX());
        bone.setPosY(initial.getOffsetY());
        bone.setPosZ(initial.getOffsetZ());
    }
}
