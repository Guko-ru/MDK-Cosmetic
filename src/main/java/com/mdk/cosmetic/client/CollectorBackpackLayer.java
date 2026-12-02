package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class CollectorBackpackLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private final ItemStack worn = new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get());

    public CollectorBackpackLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                 float limb, float amount, float partial, float age, float yaw, float pitch) {
        if (player.isInvisible() || CollectorEquipmentVisuals.get(player.getUUID()) == 0) return;
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        pose.translate(0, .33, .36);
        pose.scale(-.72f, -.72f, .72f);
        Minecraft.getInstance().getItemRenderer().renderStatic(player, worn, ItemDisplayContext.NONE, false, pose,
                buffers, player.level(), light, OverlayTexture.NO_OVERLAY, player.getId());
        pose.popPose();
    }
}
