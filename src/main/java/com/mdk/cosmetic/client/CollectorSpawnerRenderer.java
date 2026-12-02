package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorSpawnerBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;


final class CollectorSpawnerRenderer implements BlockEntityRenderer<CollectorSpawnerBlockEntity> {

    private final ItemRenderer renderer;

    private final ItemStack shard = new ItemStack(MDKCosmetic.POWER_ESSENCE.get());



    CollectorSpawnerRenderer(BlockEntityRendererProvider.Context context) {

        renderer = context.getItemRenderer();

    }



    public AABB getRenderBoundingBox(CollectorSpawnerBlockEntity spawner) {

        var bounds = new AABB(spawner.getBlockPos());

        return spawner.borders() ? bounds.inflate(spawner.radius(), 1, spawner.radius()) : bounds;

    }



    @Override public void render(CollectorSpawnerBlockEntity spawner, float partial, PoseStack pose,

            MultiBufferSource buffers, int light, int overlay, net.minecraft.world.phys.Vec3 camera) {

        var level = spawner.getLevel();

        if (level == null) return;

        double time = level.getGameTime() + partial;

        pose.pushPose();

        pose.translate(.5, .5 + .045 * Math.sin(time * .105), .5);

        pose.mulPose(Axis.YP.rotationDegrees((float) (net.minecraft.util.Mth.lerp(partial, spawner.previousSpin, spawner.spin) % 360)));

        pose.mulPose(Axis.ZP.rotationDegrees(19));

        float scale = spawner.burst() > 0 ? .43F + spawner.burst() * .005F : .43F;

        pose.scale(scale, scale, scale);

        renderer.renderStatic(shard, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,

                OverlayTexture.NO_OVERLAY, pose, buffers, level, 0);

        pose.popPose();

        if (spawner.borders()) {

            int r = spawner.radius();

            ShapeRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()),

                    new AABB(-r, -1, -r, r + 1, 2, r + 1), .71F, .43F, .93F, .8F);

        }

    }

}

