package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.AdditionalModelsEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.block.model.SingleVariant;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.SpriteGetter;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ModelBakery.class)
abstract class ForgeStandaloneModelMixin {
    @Shadow @Final private Map<ResourceLocation, ResolvedModel> resolvedModels;
    @Shadow @Final private ResolvedModel missingModel;

    @Inject(method = "bakeModels", at = @At("HEAD"))
    private void mdk$bakeCustomParts(SpriteGetter textures, Executor executor,
                                     CallbackInfoReturnable<CompletableFuture<ModelBakery.BakingResult>> result) {
        Map<ResourceLocation, BlockStateModel> models = new HashMap<>();
        ModelBaker baker = new ModelBaker() {
            @Override public ResolvedModel getModel(ResourceLocation id) { return resolvedModels.getOrDefault(id, missingModel); }
            @Override public SpriteGetter sprites() { return textures; }
            @Override public <T> T compute(SharedOperationKey<T> key) { return key.compute(this); }
        };
        AdditionalModelsEvent.discover(id -> {
            var resolved = baker.getModel(id);
            var quads = resolved.bakeTopGeometry(resolved.getTopTextureSlots(), baker, BlockModelRotation.X0_Y0);
            var particle = net.minecraft.client.resources.model.ResolvedModel.resolveParticleSprite(resolved.getTopTextureSlots(), baker, resolved);
            models.put(id, new SingleVariant(new BlockModelPart() {
                @Override public List<BakedQuad> getQuads(Direction face) { return quads.getQuads(face); }
                @Override public boolean useAmbientOcclusion() { return resolved.getTopAmbientOcclusion(); }
                @Override public TextureAtlasSprite particleIcon() { return particle; }
            }));
        });
        AdditionalModelsEvent.install(models);
    }
}
