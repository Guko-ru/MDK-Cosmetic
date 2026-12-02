package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;




public final class CollectorBackpackLayer extends RenderLayer<AvatarRenderState, PlayerModel> {

    private final java.util.function.Supplier<ItemStack> worn = Suppliers.memoize(
            () -> new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get()));



    public CollectorBackpackLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {

        super(parent);

    }



    @Override public void submit(PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector queue, int light, AvatarRenderState state, float yaw, float pitch) {

        var player = EquipmentRenderData.actor(state);

        if (player == null || player.isInvisible() || CollectorEquipmentVisuals.get(player.getUUID()) == 0) return;

        pose.pushPose();

        getParentModel().body.translateAndRotate(pose);

        pose.translate(0, .33, .36);

        pose.scale(-.72f, -.72f, .72f);

        ModelSubmission.item(worn.get(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, queue,
                player.getId(), state.outlineColor, player.level(), player);

        pose.popPose();

    }

}

