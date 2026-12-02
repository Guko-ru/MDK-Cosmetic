package com.mdk.cosmetic.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mdk.cosmetic.client.ArmorRendering;
import com.mdk.cosmetic.client.ArmorSnapshotModel;
import com.mdk.cosmetic.client.CustomArmorGeometryModel;
import com.mdk.cosmetic.client.DeferredGeometry;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EquipmentLayerRenderer.class)
public abstract class NativeEquipmentPoseMixin {
    @Unique private final java.util.Map<ModelPart, ArmorSnapshotModel> mdk$snapshots = new java.util.IdentityHashMap<>();

    @WrapOperation(method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private void mdk$freezePose(OrderedSubmitNodeCollector queue, Model<?> model, Object state, PoseStack pose,
            RenderType layer, int light, int overlay, int color, TextureAtlasSprite sprite, int outline,
            ModelFeatureRenderer.CrumblingOverlay crumbling, Operation<Void> original) {
        if (model instanceof CustomArmorGeometryModel custom) {
            DeferredGeometry.submit(queue, layer, output -> custom.renderGeometry(pose,
                    sprite == null ? output : sprite.wrap(output), light, overlay, color));
        } else if (model instanceof HumanoidModel<?> humanoid
                && ArmorRendering.actor() instanceof net.minecraft.client.player.AbstractClientPlayer) {
            var snapshot = mdk$snapshots.computeIfAbsent(humanoid.root(), ArmorSnapshotModel::new);
            queue.submitModel(snapshot, snapshot.capture(), pose, layer, light, overlay, color, sprite, outline, crumbling);
        } else {
            original.call(queue, model, state, pose, layer, light, overlay, color, sprite, outline, crumbling);
        }
    }

}
