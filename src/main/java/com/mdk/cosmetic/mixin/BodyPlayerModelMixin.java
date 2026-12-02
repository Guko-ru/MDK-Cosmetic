package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mdk.cosmetic.combat.DualCombat;
import com.mdk.cosmetic.eyes.BodyNetwork.Feature;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerModel.class)
abstract class BodyPlayerModelMixin {
    @Inject(method = "createMesh", at = @At("RETURN"))
    private static void mdk$rig(CubeDeformation inflate, boolean slim, CallbackInfoReturnable<MeshDefinition> result) {
        BodyRig.playerMesh(result.getReturnValue(), inflate, slim);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void mdk$resetPose(LivingEntity actor, float limb, float motion, float age, float yaw, float pitch, CallbackInfo info) {
        var model = (PlayerModel<?>) (Object) this;
        model.body.resetPose();
        model.head.resetPose();
        model.leftArm.resetPose();
        model.rightArm.resetPose();
        model.leftLeg.resetPose();
        model.rightLeg.resetPose();
        if (age != 0 && actor instanceof AbstractClientPlayer player && !player.isUsingItem()
                && DualCombat.equipped(player) && !net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("bettercombat")) {
            int flags = BodyClient.flags(player);
            // Paired combat owns the pose. A new vanilla swing must not reset its shoulder anchors mid-blend.
            if (Feature.BODY.in(flags) && Feature.COMBAT.in(flags)) model.attackTime = 0;
        }
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void mdk$bodyPose(LivingEntity actor, float limb, float motion, float age, float yaw, float pitch, CallbackInfo info) {
        BodyClient.pose((PlayerModel<?>) (Object) this, actor, limb, motion, age);
    }

    @Inject(method = "translateToHand", at = @At("TAIL"))
    private void mdk$jointGrip(HumanoidArm arm, PoseStack pose, CallbackInfo info) {
        var model = (PlayerModel<?>) (Object) this;
        BodyRig.attachHand(arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm, pose);
    }
}
