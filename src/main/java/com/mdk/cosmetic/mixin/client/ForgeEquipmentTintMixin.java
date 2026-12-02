package com.mdk.cosmetic.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mdk.cosmetic.client.ArmorRendering;
import com.mdk.cosmetic.client.ArmorSnapshotModel;
import com.mdk.cosmetic.client.CustomArmorGeometryModel;
import com.mdk.cosmetic.client.DeferredGeometry;
import com.mdk.cosmetic.client.ForgeArmorExtensions;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.equipment.EquipmentAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EquipmentLayerRenderer.class)
public abstract class ForgeEquipmentTintMixin {
    @Unique private static final ThreadLocal<ItemStack> MDK_EQUIPMENT = new ThreadLocal<>();
    @Unique private final java.util.Map<ModelPart, ArmorSnapshotModel> mdk$snapshots = new java.util.IdentityHashMap<>();

    @WrapMethod(method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/ResourceLocation;II)V")
    private void mdk$withStack(EquipmentClientInfo.LayerType type, ResourceKey<EquipmentAsset> id, Model<?> model,
                               Object state, ItemStack stack, PoseStack pose, SubmitNodeCollector queue,
                               int light, ResourceLocation texture, int outline, int flags,
                               Operation<Void> original) {
        ItemStack previous = MDK_EQUIPMENT.get();
        MDK_EQUIPMENT.set(stack);
        try {
            original.call(type, id, model, state, stack, pose, queue, light, texture, outline, flags);
        } finally {
            if (previous == null) MDK_EQUIPMENT.remove(); else MDK_EQUIPMENT.set(previous);
        }
    }

    @WrapOperation(method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/ResourceLocation;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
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

    @Inject(method = "getColorForLayer", at = @At("RETURN"), cancellable = true)
    private static void mdk$armorTint(EquipmentClientInfo.Layer layer, int dyedColor, CallbackInfoReturnable<Integer> result) {
        ItemStack stack = MDK_EQUIPMENT.get();
        if (stack == null) return;
        var appearance = ForgeArmorExtensions.RENDERERS.get(stack.getItem());
        if (appearance == null) return;
        int fallback = result.getReturnValueI();
        result.setReturnValue(appearance.getArmorLayerTintColor(stack, ArmorRendering.actor(), layer, 0, fallback));
    }
}
