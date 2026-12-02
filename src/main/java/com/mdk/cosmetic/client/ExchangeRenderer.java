package com.mdk.cosmetic.client;

import com.google.common.base.Suppliers;
import com.mdk.cosmetic.EssenceWorktableBlock;
import com.mdk.cosmetic.EssenceWorktableBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

final class ExchangeRenderer implements ProceduralBlockRenderer<EssenceWorktableBlockEntity> {
    private final java.util.function.Supplier<ItemStack> mystery = Suppliers.memoize(
            () -> new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get()));
    private final java.util.function.Supplier<ItemStack> purified = Suppliers.memoize(
            () -> new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()));

    ExchangeRenderer(BlockEntityRendererProvider.Context context) {
    }

    public AABB getRenderBoundingBox(EssenceWorktableBlockEntity table) {
        return new AABB(table.getBlockPos()).expandTowards(0, 1, 0);
    }

    @Override
    public void render(EssenceWorktableBlockEntity table, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, net.minecraft.world.phys.Vec3 camera) {
        var level = table.getLevel();
        if (level == null || table.getBlockState().getValue(EssenceWorktableBlock.PART) != EssenceWorktableBlock.Part.LOWER) return;
        var facing = table.getBlockState().getValue(EssenceWorktableBlock.FACING);
        double time = (level.getGameTime() % 3600) + partialTick;
        pose.pushPose();
        pose.translate(.5, 1.21, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        drawCoin(table, pose, buffers, mystery.get(), -.185, time, overlay);
        drawCoin(table, pose, buffers, purified.get(), .185, time + 15, overlay);
        pose.popPose();
    }

    private void drawCoin(EssenceWorktableBlockEntity table, PoseStack pose, MultiBufferSource buffers,
            ItemStack coin, double x, double time, int overlay) {
        pose.pushPose();
        pose.translate(x, Math.sin(time * .115) * .045, -.06);
        pose.mulPose(Axis.YP.rotationDegrees((float) time * 4));
        pose.scale(.29F, .29F, .29F);
        ModelSubmission.render(coin, ItemDisplayContext.FIXED, LightCoordsUtil.FULL_BRIGHT, overlay,
                pose, buffers, table.getLevel(), 0);
        pose.popPose();
    }
}
