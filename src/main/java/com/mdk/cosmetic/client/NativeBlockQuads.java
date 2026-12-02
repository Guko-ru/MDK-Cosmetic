package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** Emits the original textured model quads for stand-alone machine parts and wiki previews. */
public final class NativeBlockQuads {
    private static final Direction[] FACES = Direction.values();

    private NativeBlockQuads() {}

    static void renderModel(PoseStack.Pose pose, VertexConsumer vertices, BlockStateModel model,
            float red, float green, float blue, int light, int overlay) {
        int tinted = ARGB.colorFromFloat(1, red, green, blue);
        draw(pose, model, ignored -> vertices, index -> tinted, true, light, overlay);
    }

    static void renderBlock(PoseStack.Pose pose, MultiBufferSource buffers, BlockState state, int light, int overlay) {
        var client = Minecraft.getInstance();
        var model = client.getModelManager().getBlockStateModelSet().get(state);
        draw(pose, model, quad -> buffers.getBuffer(quad.materialInfo().itemRenderType()),
                index -> client.getBlockColors().getTintSource(state, index).color(state), false, light, overlay);
    }

    private static void draw(PoseStack.Pose pose, BlockStateModel model, Function<BakedQuad, VertexConsumer> target,
            java.util.function.IntUnaryOperator tint, boolean flatColor, int light, int overlay) {
        var parts = new ArrayList<BlockStateModelPart>(2);
        model.collectParts(RandomSource.create(42L), parts);
        var parameters = new QuadInstance();
        parameters.setOverlayCoords(overlay);
        parameters.setLightCoords(light);
        for (var part : parts) {
            for (var face : FACES) {
                for (var quad : part.getQuads(face)) emit(pose, target, tint, flatColor, parameters, quad);
            }
            for (var quad : part.getQuads(null)) emit(pose, target, tint, flatColor, parameters, quad);
        }
    }

    private static void emit(PoseStack.Pose pose, Function<BakedQuad, VertexConsumer> target,
            java.util.function.IntUnaryOperator tint, boolean flatColor, QuadInstance parameters, BakedQuad quad) {
        parameters.setColor(flatColor || quad.materialInfo().isTinted() ? tint.applyAsInt(quad.materialInfo().tintIndex()) : -1);
        target.apply(quad).putBakedQuad(pose, quad, parameters);
    }
}
