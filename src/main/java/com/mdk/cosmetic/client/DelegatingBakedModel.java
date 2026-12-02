package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.util.TriState;

abstract class DelegatingBakedModel implements BakedModel {
    private final BakedModel original;
    DelegatingBakedModel(BakedModel original) { this.original = original; }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return original.getQuads(state, side, random);
    }
    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
        return original.getQuads(state, side, random, data, type);
    }
    @Override public boolean useAmbientOcclusion() { return original.useAmbientOcclusion(); }
    @Override public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType type) {
        return original.useAmbientOcclusion(state, data, type);
    }
    @Override public boolean isGui3d() { return original.isGui3d(); }
    @Override public boolean usesBlockLight() { return original.usesBlockLight(); }
    @Override public TextureAtlasSprite getParticleIcon() { return original.getParticleIcon(); }
    @Override public TextureAtlasSprite getParticleIcon(ModelData data) { return original.getParticleIcon(data); }
    @Override public ItemTransforms getTransforms() { return original.getTransforms(); }
    @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return original.getModelData(level, pos, state, data);
    }
    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return original.getRenderTypes(state, random, data);
    }
    @Override public RenderType getRenderType(ItemStack stack) { return original.getRenderType(stack); }
    @Override public List<BakedModel> getRenderPasses(ItemStack stack) { return original.getRenderPasses(stack); }
    @Override public void applyTransform(ItemDisplayContext context, PoseStack poses, boolean left) {
        original.applyTransform(context, poses, left);
    }
}
