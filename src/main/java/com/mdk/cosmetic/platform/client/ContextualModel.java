package com.mdk.cosmetic.platform.client;

import com.mdk.cosmetic.platform.ModelData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.UnbakedExtraModel;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.block.model.SimpleModelWrapper;
import net.minecraft.client.renderer.block.model.SingleVariant;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

public abstract class ContextualModel implements BlockStateModel {
    private static final Map<Identifier, Key> KEYS = new ConcurrentHashMap<>();
    protected final BlockStateModel wrapped;

    protected ContextualModel(BlockStateModel wrapped) { this.wrapped = wrapped; }

    public record Key(Identifier id, ExtraModelKey<BlockStateModel> handle) {}

    public static Key standalone(Identifier id) {
        return KEYS.computeIfAbsent(id, key -> new Key(key, ExtraModelKey.create(key::toString)));
    }

    public static void register(ModelLoadingPlugin.Context context, Key key) {
        context.addModel(key.handle, new UnbakedExtraModel<>() {
            @Override public void resolveDependencies(ResolvableModel.Resolver resolver) { resolver.markDependency(key.id); }
            @Override public BlockStateModel bake(ModelBaker baker) { return ContextualModel.bake(baker, key); }
        });
    }

    public static BlockStateModel bake(ModelBaker baker, Key key) {
        return new SingleVariant(SimpleModelWrapper.bake(baker, key.id, BlockModelRotation.IDENTITY));
    }

    public static BlockStateModel lookup(ModelManager models, Key key) {
        var resolved = models.getModel(key.handle);
        return resolved == null ? models.getMissingBlockStateModel() : resolved;
    }

    @Override public void collectParts(RandomSource random, List<BlockModelPart> output) { wrapped.collectParts(random, output); }

    @Override public TextureAtlasSprite particleIcon() { return wrapped.particleIcon(); }

    public static List<BakedQuad> standardQuads(BlockStateModel model, Direction face, RandomSource random) {
        var parts = model.collectParts(random);
        if (parts.size() == 1) return parts.getFirst().getQuads(face);
        var output = new ArrayList<BakedQuad>();
        for (var part : parts) output.addAll(part.getQuads(face));
        return output;
    }

    public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData data) { return data; }

    public List<BakedQuad> getQuads(BlockState state, Direction face, RandomSource random, ModelData data, RenderType layer) {
        return standardQuads(wrapped, face, random);
    }

    public Iterable<RenderType> getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return List.of(renderType(ItemBlockRenderTypes.getChunkRenderType(state)));
    }

    public static ModelData data(BlockStateModel model, BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData seed) {
        return model instanceof ContextualModel variant ? variant.getModelData(world, pos, state, seed) : seed;
    }

    public static List<BakedQuad> quads(BlockStateModel model, BlockState state, Direction face, RandomSource random,
            ModelData data, RenderType layer) {
        return model instanceof ContextualModel variant ? variant.getQuads(state, face, random, data, layer)
                : standardQuads(model, face, random);
    }

    public static Iterable<RenderType> layers(BlockStateModel model, BlockState state, RandomSource random, ModelData data) {
        return model instanceof ContextualModel variant ? variant.getRenderTypes(state, random, data)
                : List.of(renderType(ItemBlockRenderTypes.getChunkRenderType(state)));
    }

    public static BlockStateModel sample(BlockStateModel model, BlockState state, ModelData data, RenderType layer) {
        if (!(model instanceof ContextualModel variant)) return model;
        return new ContextualModel(model) {
            @Override public void collectParts(RandomSource random, List<BlockModelPart> output) {
                long seed = random.nextLong();
                output.add(new BlockModelPart() {
                    @Override public List<BakedQuad> getQuads(Direction face) {
                        return variant.getQuads(state, face, RandomSource.create(seed), data, layer);
                    }
                    @Override public boolean useAmbientOcclusion() { return true; }
                    @Override public TextureAtlasSprite particleIcon() { return wrapped.particleIcon(); }
                });
            }
        };
    }

    public static RenderType renderType(ChunkSectionLayer layer) {
        return switch (layer) {
            case SOLID -> RenderTypes.solidMovingBlock();
            case CUTOUT -> RenderTypes.cutoutMovingBlock();
            case TRANSLUCENT -> RenderTypes.translucentMovingBlock();
            case TRIPWIRE -> RenderTypes.tripwireMovingBlock();
        };
    }

    private static ChunkSectionLayer chunkLayer(RenderType type) {
        for (var layer : ChunkSectionLayer.values()) if (type == renderType(layer)) return layer;
        return ChunkSectionLayer.SOLID;
    }

    @Override public void emitQuads(QuadEmitter emitter, BlockAndTintGetter world, BlockPos pos, BlockState state,
            RandomSource random, Predicate<Direction> cullTest) {
        var renderer = Renderer.get();
        if (renderer == null) {
            wrapped.emitQuads(emitter, world, pos, state, random, cullTest);
            return;
        }
        var data = getModelData(world, pos, state, ModelData.of(world.getBlockEntity(pos)));
        long seed = random.nextLong();
        for (var layer : getRenderTypes(state, RandomSource.create(seed), data)) {
            var section = chunkLayer(layer);
            for (var face : Direction.values()) {
                if (!cullTest.test(face)) {
                    for (var quad : getQuads(state, face, RandomSource.create(seed), data, layer)) {
                        emitter.fromBakedQuad(quad).renderLayer(section).cullFace(face).emit();
                    }
                }
            }
            for (var quad : getQuads(state, null, RandomSource.create(seed), data, layer)) {
                emitter.fromBakedQuad(quad).renderLayer(section).cullFace(null).emit();
            }
        }
    }
}
