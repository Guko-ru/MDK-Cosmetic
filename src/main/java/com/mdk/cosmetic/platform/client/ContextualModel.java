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
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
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
        return resolved == null ? models.getBlockStateModelSet().missingModel() : resolved;
    }

    @Override public void collectParts(RandomSource random, List<BlockStateModelPart> output) { wrapped.collectParts(random, output); }

    @Override public Material.Baked particleMaterial() { return wrapped.particleMaterial(); }
    @Override public int materialFlags() { return wrapped.materialFlags(); }

    public static List<BakedQuad> standardQuads(BlockStateModel model, Direction face, RandomSource random) {
        var parts = new ArrayList<BlockStateModelPart>();
        model.collectParts(random, parts);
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
        return List.of(renderType(sectionFor(wrapped)));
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
                : List.of(renderType(sectionFor(model)));
    }

    public static BlockStateModel sample(BlockStateModel model, BlockState state, ModelData data, RenderType layer) {
        if (!(model instanceof ContextualModel variant)) return model;
        return new ContextualModel(model) {
            @Override public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
                long seed = random.nextLong();
                output.add(new BlockStateModelPart() {
                    @Override public List<BakedQuad> getQuads(Direction face) {
                        return variant.getQuads(state, face, RandomSource.create(seed), data, layer);
                    }
                    @Override public boolean useAmbientOcclusion() { return true; }
                    @Override public Material.Baked particleMaterial() { return wrapped.particleMaterial(); }
                    @Override public int materialFlags() { return wrapped.materialFlags(); }
                });
            }
        };
    }

    public static RenderType renderType(ChunkSectionLayer layer) {
        return switch (layer) {
            case SOLID -> RenderTypes.solidMovingBlock();
            case CUTOUT -> RenderTypes.cutoutMovingBlock();
            case TRANSLUCENT -> RenderTypes.translucentMovingBlock();
        };
    }

    private static ChunkSectionLayer sectionFor(BlockStateModel model) {
        return model.hasMaterialFlag(BakedQuad.FLAG_TRANSLUCENT) ? ChunkSectionLayer.TRANSLUCENT : ChunkSectionLayer.CUTOUT;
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
            for (var face : Direction.values()) {
                if (!cullTest.test(face)) {
                    for (var quad : getQuads(state, face, RandomSource.create(seed), data, layer)) {
                        emitter.fromBakedQuad(quad).cullFace(face).emit();
                    }
                }
            }
            for (var quad : getQuads(state, null, RandomSource.create(seed), data, layer)) {
                emitter.fromBakedQuad(quad).cullFace(null).emit();
            }
        }
    }
}
