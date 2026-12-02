package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorMachineAssembly;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import com.mdk.cosmetic.platform.client.ClientEvents.EntityRenderersEvent;
import com.mdk.cosmetic.platform.client.ClientEvents.ModelEvent;

/** Chunk-baked architecture with animated machine parts sharing the blocks atlas. */
final class CollectorGeologyRendering {
    private static final ModelResourceLocation GENERATOR = model("collector_geology_generator");
    private static final ModelResourceLocation COMPRESSOR = model("collector_ore_compressor");
    private static final ModelResourceLocation PLANT = model("collector_plant_press");
    private static final ModelResourceLocation WOOD = model("collector_wood_press");
    private static final RenderType PARTS = RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);
    private static final Parts[] ASSEMBLIES = java.util.Arrays.stream(CollectorMachineAssembly.Kind.values())
            .map(Parts::new).toArray(Parts[]::new);

    private record Parts(ModelResourceLocation primary, ModelResourceLocation secondary,
                         ModelResourceLocation indicator, ModelResourceLocation dimIndicator) {
        Parts(CollectorMachineAssembly.Kind kind) {
            this(section(kind, switch (kind) { case CRUSHER -> "front"; case DRUM -> "drum"; case TIMBER -> "upper"; default -> "piston"; }),
                    kind == CollectorMachineAssembly.Kind.CRUSHER ? section(kind, "rear") :
                            kind == CollectorMachineAssembly.Kind.TIMBER ? section(kind, "lower") : null,
                    section(kind, "indicator"), section(kind, "indicator_idle"));
        }
    }

    private CollectorGeologyRendering() {}

    static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CollectorGeology.ENTITY.get(), context -> renderer(BlockStateProperties.LIT));
        event.registerBlockEntityRenderer(CollectorEssenceIndustry.PROCESSOR_BE.get(),
                context -> renderer(CollectorEssenceIndustry.PRESS_ACTIVE));
    }

    static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(GENERATOR);
        event.register(COMPRESSOR);
        event.register(PLANT);
        event.register(WOOD);
        for (var outline : ASSEMBLIES) {
            event.register(outline.primary);
            if (outline.secondary != null) event.register(outline.secondary);
            event.register(outline.indicator);
            event.register(outline.dimIndicator);
        }
    }

    private static <T extends BlockEntity> BlockEntityRenderer<T> renderer(BooleanProperty powered) {
        return new BlockEntityRenderer<>() {
            @Override public void render(T machine, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
                var state = machine.getBlockState();
                if (state.getValue(CollectorMachineAssembly.ASSEMBLED)) {
                    renderAssembly(machine, powered, partial, pose, buffers, light, overlay);
                } else renderLegacy(machine, powered, partial, pose, buffers, light, overlay);
            }

            @Override public boolean shouldRender(T machine, net.minecraft.world.phys.Vec3 camera) {
                var state = machine.getBlockState();
                var bounds = state.getValue(CollectorMachineAssembly.ASSEMBLED)
                        ? CollectorMachineAssembly.bounds(machine.getBlockPos(), state, CollectorMachineAssembly.controller(state))
                        : new AABB(machine.getBlockPos());
                double distance = getViewDistance();
                return bounds.distanceToSqr(camera) <= distance * distance;
            }
        };
    }

    private static ModelResourceLocation model(String id) {
        return com.mdk.cosmetic.platform.client.ContextualModel.standalone(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "block/" + id + "_mechanism"));
    }

    private static ModelResourceLocation section(CollectorMachineAssembly.Kind kind, String part) {
        return com.mdk.cosmetic.platform.client.ContextualModel.standalone(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,
                "block/assembled/" + kind.id() + "_" + part));
    }

    private static void renderAssembly(BlockEntity machine, BooleanProperty powered, float partial, PoseStack pose,
                                       MultiBufferSource buffers, int light, int overlay) {
        var level = machine.getLevel();
        if (level == null) return;
        var state = machine.getBlockState();
        var kind = CollectorMachineAssembly.controller(state);
        var parts = ASSEMBLIES[kind.ordinal()];
        var facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        boolean on = state.getValue(powered);
        double time = on ? level.getGameTime() % 2880 + partial : 0;
        var sink = buffers.getBuffer(PARTS);
        pose.pushPose();
        pose.translate(.5, -kind.controllerY(), .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        pose.translate(-1.5, 0, -.5);
        pose.pushPose();
        switch (kind) {
            case CRUSHER -> turn(pose, 24, 12, time * 6);
            case DRUM -> turn(pose, 24, 18, time * 4);
            case TIMBER -> turn(pose, 29.8, 25.4, time * 5);
            case ORE -> pose.translate(0, -(1 - Math.cos(time * Math.PI / 16)) * 2.2 / 16, 0);
            case PLANT -> pose.translate(0, -(1 - Math.cos(time * Math.PI / 18)) * 2.4 / 16, 0);
        }
        drawAssembly(pose, sink, state, parts.primary, light, overlay);
        pose.popPose();
        if (parts.secondary != null) {
            pose.pushPose();
            if (kind == CollectorMachineAssembly.Kind.CRUSHER) turn(pose, 25.6, 26.5, -time * 6);
            else turn(pose, 18.2, 29.8, -time * 6);
            drawAssembly(pose, sink, state, parts.secondary, light, overlay);
            pose.popPose();
        }
        drawAssembly(pose, sink, state, on ? parts.indicator : parts.dimIndicator, on ? LightTexture.FULL_BRIGHT : light, overlay);
        pose.popPose();
    }

    private static void turn(PoseStack pose, double y, double z, double degrees) {
        if (degrees == 0) return;
        pose.translate(0, y / 16, z / 16);
        pose.mulPose(Axis.XP.rotationDegrees((float) degrees));
        pose.translate(0, -y / 16, -z / 16);
    }

    private static void drawAssembly(PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer sink,
                                     net.minecraft.world.level.block.state.BlockState state, ModelResourceLocation part,
                                     int light, int overlay) {
        var game = Minecraft.getInstance();
        pose.pushPose();
        pose.scale(4, 4, 4);
        var model = game.getModelManager().getModel(part);
        game.getBlockRenderer().getModelRenderer().renderModel(pose.last(), sink, state, model, 1, 1, 1, light, overlay);
        pose.popPose();
    }

    private static void renderLegacy(BlockEntity machine, BooleanProperty powered, float partial, PoseStack pose,
                               MultiBufferSource buffers, int light, int overlay) {
        if (machine.getLevel() == null) return;
        var state = machine.getBlockState();
        if (state.is(CollectorGeology.CRUSHER.get())) return;
        ModelResourceLocation mechanism;
        if (state.is(CollectorGeology.COMPRESSOR.get())) mechanism = COMPRESSOR;
        else if (state.is(CollectorEssenceIndustry.PLANT_PRESS.get())) mechanism = PLANT;
        else if (state.is(CollectorEssenceIndustry.WOOD_PRESS.get())) mechanism = WOOD;
        else mechanism = GENERATOR;

        var facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        pose.translate(-.5, 0, -.5);
        if (state.getValue(powered)) {
            double time = machine.getLevel().getGameTime() % 2880 + partial;
            if (mechanism == GENERATOR || mechanism == WOOD) {
                pose.translate(.5, .5, 2.6 / 16);
                pose.mulPose(Axis.XP.rotationDegrees((float) (time * 4)));
                pose.translate(-.5, -.5, -2.6 / 16);
            } else {
                pose.translate(0, -(1 - Math.cos(time * Math.PI / 16)) * .054, 0);
            }
        }
        var game = Minecraft.getInstance();
        var model = game.getModelManager().getModel(mechanism);
        game.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(PARTS), state,
                model, 1, 1, 1, light, overlay);
        pose.popPose();
    }
}
