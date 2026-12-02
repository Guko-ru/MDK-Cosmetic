package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.AdditionalModelsEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ModelBakery.class)
abstract class ForgeStandaloneModelMixin {
    @Shadow @Final private Map<Identifier, ResolvedModel> resolvedModels;
    @Shadow @Final private ResolvedModel missingModel;

    @Inject(method = "bakeModels", at = @At("HEAD"))
    private void mdk$bakeCustomParts(MaterialBaker materials, Executor executor,
                                     CallbackInfoReturnable<CompletableFuture<ModelBakery.BakingResult>> result) {
        Map<Identifier, BlockStateModel> models = new HashMap<>();
        Map<org.joml.Vector3fc, org.joml.Vector3fc> vectors = new HashMap<>();
        var cachedMaterials = new HashMap<BakedQuad.MaterialInfo, BakedQuad.MaterialInfo>();
        ModelBaker.Interner interner = new ModelBaker.Interner() {
            @Override public org.joml.Vector3fc vector(org.joml.Vector3fc point) {
                return vectors.computeIfAbsent(new org.joml.Vector3f(point), key -> key);
            }
            @Override public BakedQuad.MaterialInfo materialInfo(BakedQuad.MaterialInfo data) {
                return cachedMaterials.computeIfAbsent(data, key -> key);
            }
        };
        var missingPart = ModelBakery.MissingModels.bake(missingModel, materials, interner).blockPart();
        ModelBaker baker = new ModelBaker() {
            @Override public ResolvedModel getModel(Identifier id) { return resolvedModels.getOrDefault(id, missingModel); }
            @Override public BlockStateModelPart missingBlockModelPart() { return missingPart; }
            @Override public MaterialBaker materials() { return materials; }
            @Override public Interner interner() { return interner; }
            @Override public <T> T compute(SharedOperationKey<T> key) { return key.compute(this); }
        };
        AdditionalModelsEvent.discover(id -> {
            var resolved = baker.getModel(id);
            var quads = resolved.bakeTopGeometry(resolved.getTopTextureSlots(), baker, BlockModelRotation.IDENTITY);
            var particle = resolved.resolveParticleMaterial(resolved.getTopTextureSlots(), baker);
            int flags = quads.getAll().stream().mapToInt(quad -> quad.materialInfo().flags()).reduce(0, (a, b) -> a | b);
            models.put(id, new SingleVariant(new BlockStateModelPart() {
                @Override public List<BakedQuad> getQuads(Direction face) { return quads.getQuads(face); }
                @Override public boolean useAmbientOcclusion() { return resolved.getTopAmbientOcclusion(); }
                @Override public Material.Baked particleMaterial() { return particle; }
                @Override public int materialFlags() { return flags; }
            }));
        });
        AdditionalModelsEvent.install(models);
    }
}
