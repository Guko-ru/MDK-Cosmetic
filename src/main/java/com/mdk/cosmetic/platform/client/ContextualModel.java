package com.mdk.cosmetic.platform.client;

import com.mdk.cosmetic.platform.ModelData;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

public abstract class ContextualModel extends ForwardingBakedModel {
    protected ContextualModel(BakedModel wrapped) { this.wrapped = wrapped; }

    public static ModelResourceLocation standalone(ResourceLocation id) {
        return new ModelResourceLocation(id, "fabric_resource");
    }

    @Override public boolean isVanillaAdapter() { return false; }

    public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData data) {
        return data;
    }

    public List<BakedQuad> getQuads(BlockState state, Direction face, RandomSource random, ModelData data, RenderType layer) {
        return wrapped.getQuads(state, face, random);
    }

    public Iterable<RenderType> getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return List.of(ItemBlockRenderTypes.getChunkRenderType(state));
    }

    public static ModelData data(BakedModel model, BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData seed) {
        return model instanceof ContextualModel contextual ? contextual.getModelData(world, pos, state, seed) : seed;
    }

    public static List<BakedQuad> quads(BakedModel model, BlockState state, Direction face, RandomSource random,
            ModelData data, RenderType layer) {
        return model instanceof ContextualModel contextual ? contextual.getQuads(state, face, random, data, layer)
                : model.getQuads(state, face, random);
    }

    public static Iterable<RenderType> layers(BakedModel model, BlockState state, RandomSource random, ModelData data) {
        return model instanceof ContextualModel contextual ? contextual.getRenderTypes(state, random, data)
                : List.of(ItemBlockRenderTypes.getChunkRenderType(state));
    }

    public static BakedModel sample(BakedModel model, ModelData data, RenderType layer) {
        if (!(model instanceof ContextualModel contextual)) return model;
        return new ForwardingBakedModel() {
            { wrapped = model; }
            @Override public List<BakedQuad> getQuads(BlockState state, Direction face, RandomSource random) {
                return contextual.getQuads(state, face, random, data, layer);
            }
        };
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter world, BlockState state, BlockPos pos, Supplier<RandomSource> random,
            RenderContext context) {
        var renderer = RendererAccess.INSTANCE.getRenderer();
        if (renderer == null) {
            super.emitBlockQuads(world, state, pos, random, context);
            return;
        }
        var data = getModelData(world, pos, state, ModelData.of(world.getBlockEntity(pos)));
        for (var layer : getRenderTypes(state, random.get(), data)) {
            var material = renderer.materialFinder().blendMode(BlendMode.fromRenderLayer(layer)).find();
            for (var face : Direction.values()) {
                if (!context.isFaceCulled(face)) {
                    for (var quad : getQuads(state, face, random.get(), data, layer)) {
                        context.getEmitter().fromVanilla(quad, material, face).emit();
                    }
                }
            }
            for (var quad : getQuads(state, null, random.get(), data, layer)) {
                context.getEmitter().fromVanilla(quad, material, null).emit();
            }
        }
    }
}

