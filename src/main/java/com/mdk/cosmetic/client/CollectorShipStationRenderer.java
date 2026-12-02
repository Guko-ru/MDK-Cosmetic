package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorShip;
import com.mdk.cosmetic.CollectorShipStationBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.CollectorResonanceData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;
import com.mdk.cosmetic.platform.FabricLifecycle;
import com.mdk.cosmetic.platform.client.ClientEvents.ModelEvent;

/** Chunk-baked pedestal/cabinet, one baked moving wheel, and bounded emissive inserts. */
final class CollectorShipStationRenderer implements BlockEntityRenderer<CollectorShipStationBlockEntity> {
    private static final ModelResourceLocation WHEEL = model("collector_ship_helm_wheel");
    private static final ModelResourceLocation HELM_LIGHTS = model("collector_ship_helm_body_lights");
    private static final ModelResourceLocation WHEEL_LIGHTS = model("collector_ship_helm_wheel_lights");
    private static final ModelResourceLocation CONSOLE_LIGHTS = model("collector_ship_control_body_lights");
    private static final RenderType TYPE = RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);

    CollectorShipStationRenderer(BlockEntityRendererProvider.Context context) { }

    static void registerModels(FabricLifecycle bus) {
        bus.addListener((ModelEvent.RegisterAdditional event) -> {
            event.register(WHEEL);
            event.register(HELM_LIGHTS);
            event.register(WHEEL_LIGHTS);
            event.register(CONSOLE_LIGHTS);
        });
    }

    private static ModelResourceLocation model(String name) {
        return com.mdk.cosmetic.platform.client.ContextualModel.standalone(ResourceLocation.fromNamespaceAndPath(
                MDKCosmetic.MOD_ID, "block/" + name));
    }

    @Override public int getViewDistance() { return 64; }

    public AABB getRenderBoundingBox(CollectorShipStationBlockEntity station) {
        return new AABB(station.getBlockPos()).inflate(.22, 0, .22).expandTowards(0, .6, 0);
    }

    @Override public void render(CollectorShipStationBlockEntity station, float partial,
            PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (station.getLevel() == null) return;
        boolean helm = station.getBlockState().is(CollectorShip.HELM_ITEM.get().getBlock());
        double time = station.getLevel().getGameTime() + partial;
        double wave = .5 + .5 * Math.sin(time * .035);
        int color = CollectorResonanceData.mix(station.primary(), station.secondary(), wave);
        int pale = CollectorResonanceData.mix(color, 0xFFFFFF, .18);
        float pulse = (float) (.91 + .055 * Math.sin(time * .095));
        pose.pushPose();
        pose.translate(.5, 0, .5);
        var facing = station.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        pose.translate(-.5, 0, -.5);
        if (station.powered()) render(helm ? HELM_LIGHTS : CONSOLE_LIGHTS, station, pose, buffers,
                LightTexture.FULL_BRIGHT, overlay, color, pulse);
        if (helm) {
            pose.translate(.5, 15 / 16.0, 5.2 / 16.0);
            pose.mulPose(Axis.ZP.rotationDegrees(station.wheelAngle(partial)));
            pose.translate(-.5, -15 / 16.0, -5.2 / 16.0);
            render(WHEEL, station, pose, buffers, light, overlay, 0xFFFFFF, 1);
            if (station.powered()) render(WHEEL_LIGHTS, station, pose, buffers,
                    LightTexture.FULL_BRIGHT, overlay, pale, pulse);
        }
        pose.popPose();
    }

    private static void render(ModelResourceLocation id, CollectorShipStationBlockEntity station,
            PoseStack pose, MultiBufferSource buffers, int light, int overlay, int color, float strength) {
        var minecraft = Minecraft.getInstance();
        var model = com.mdk.cosmetic.platform.client.ContextualModel.lookup(minecraft.getModelManager(), id);
        minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(TYPE),
                station.getBlockState(), model, ((color >> 16) & 255) / 255F * strength,
                ((color >> 8) & 255) / 255F * strength, (color & 255) / 255F * strength, light, overlay);
    }
}
