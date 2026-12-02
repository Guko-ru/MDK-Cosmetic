package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mdk.cosmetic.combat.DualCombat;
import com.mdk.cosmetic.eyes.BodyNetwork.Feature;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import com.mdk.cosmetic.client.EquipmentRenderData;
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
    @org.spongepowered.asm.mixin.injection.Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/geom/ModelPart;getChild(Ljava/lang/String;)Lnet/minecraft/client/model/geom/ModelPart;"))
    private net.minecraft.client.model.geom.ModelPart mdk$riggedApparel(
            net.minecraft.client.model.geom.ModelPart parent, String name,
            net.minecraft.client.model.geom.ModelPart root, boolean slim) {
        return root.hasChild(name) ? root.getChild(name) : parent.getChild(name);
    }

    @Inject(method = "createMesh", at = @At("RETURN"))
    private static void mdk$rig(CubeDeformation inflate, boolean slim, CallbackInfoReturnable<MeshDefinition> result) {
        BodyRig.playerMesh(result.getReturnValue(), inflate, slim);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("HEAD"))
    private void mdk$resetPose(AvatarRenderState state, CallbackInfo info) {
        LivingEntity actor = EquipmentRenderData.actor(state);
        var model = (PlayerModel) (Object) this;
        model.body.resetPose();
        model.head.resetPose();
        model.leftArm.resetPose();
        model.rightArm.resetPose();
        model.leftLeg.resetPose();
        model.rightLeg.resetPose();
        if (state.ageInTicks != 0 && actor instanceof AbstractClientPlayer player && !player.isUsingItem()
                && DualCombat.equipped(player) && !FabricLoader.getInstance().isModLoaded("bettercombat")) {
            int flags = BodyClient.flags(player);
            // Paired combat owns the pose. A new vanilla swing must not reset its shoulder anchors mid-blend.
            if (Feature.BODY.in(flags) && Feature.COMBAT.in(flags)) state.swingAnimation = 0;
        }
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void mdk$bodyPose(AvatarRenderState state, CallbackInfo info) {
        LivingEntity actor = EquipmentRenderData.actor(state);
        if (actor != null) BodyClient.pose((PlayerModel) (Object) this, actor,
                state.walkAnimationPos, state.walkAnimationSpeed, state.ageInTicks);
        if (com.mdk.cosmetic.client.eyes.FirstPersonBody.drawing(actor)) {
            var model = (PlayerModel)(Object)this;
            com.mdk.cosmetic.client.eyes.FirstPersonBody.hide(model.head);
            com.mdk.cosmetic.client.eyes.FirstPersonBody.hide(model.hat);
            com.mdk.cosmetic.client.eyes.FirstPersonBody.maskArms(model.leftArm, model.rightArm);
            com.mdk.cosmetic.client.eyes.FirstPersonBody.maskArms(model.leftSleeve, model.rightSleeve);
        }
    }

    @Inject(method = "translateToHand(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("TAIL"))
    private void mdk$jointGrip(AvatarRenderState state, HumanoidArm arm, PoseStack pose, CallbackInfo info) {
        var model = (PlayerModel) (Object) this;
        BodyRig.attachHand(arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm, pose);
    }
}
