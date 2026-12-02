package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorWeaponPedestal;
import com.mdk.cosmetic.PedestalSkills;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;

public final class CollectorPedestalRenderer implements BlockEntityRenderer<CollectorWeaponPedestal.Stand> {
    public CollectorPedestalRenderer(BlockEntityRendererProvider.Context context) {}
    @Override public void render(CollectorWeaponPedestal.Stand stand, float partial, PoseStack pose, MultiBufferSource buffer, int light, int overlay, net.minecraft.world.phys.Vec3 camera) {
        if (stand.weapon().isEmpty() || stand.getLevel() == null) return;
        float t = (stand.getLevel().getGameTime() % 3600L + partial);
        pose.pushPose();
        pose.translate(.5 + stand.facing().getStepX() * .5, 1.65 + .075 * Math.sin(t * Math.PI / 40),
                .5 + stand.facing().getStepZ() * .5);
        pose.mulPose(Axis.YP.rotationDegrees(t * 1.2f));
        pose.mulPose(Axis.ZP.rotationDegrees(-27));
        // The pick uses a 2.5× fixed transform for item frames. Scale the pedestal's copy only.
        if (PedestalSkills.isTool(stand.weapon())) pose.scale(0.28f, 0.28f, 0.28f);
        Minecraft.getInstance().getItemRenderer().renderStatic(stand.weapon(), ItemDisplayContext.FIXED, light, overlay,
                pose, buffer, stand.getLevel(), 0);
        pose.popPose();
    }
    public AABB getRenderBoundingBox(CollectorWeaponPedestal.Stand stand) {
        return new AABB(stand.getBlockPos()).inflate(1.0, 2.0, 1.0);
    }
}
