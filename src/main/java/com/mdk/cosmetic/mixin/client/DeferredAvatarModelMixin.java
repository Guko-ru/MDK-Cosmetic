package com.mdk.cosmetic.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mdk.cosmetic.client.eyes.ArmorRenderView;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mdk.cosmetic.client.eyes.SkinOverlays;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ModelFeatureRenderer.class)
abstract class DeferredAvatarModelMixin {
    @WrapMethod(method = "renderModel")
    private <S> void mdk$avatarFrame(SubmitNodeStorage.ModelSubmit<S> submission, RenderType layer,
            VertexConsumer buffer, OutlineBufferSource outline, MultiBufferSource.BufferSource breaking,
            Operation<Void> render) {
        if (!(submission.model() instanceof PlayerModel model)
                || !(submission.state() instanceof EquipmentRenderData data)
                || !(data.mdk$getActor() instanceof AbstractClientPlayer player)) {
            render.call(submission, layer, buffer, outline, breaking);
            return;
        }
        var skin = SkinOverlays.begin(player, model, false);
        var armor = ArmorRenderView.begin(player);
        boolean firstPerson = data.mdk$isFirstPerson() && player instanceof LocalPlayer;
        if (firstPerson) FirstPersonBody.begin((LocalPlayer) player);
        try {
            render.call(submission, layer, buffer, outline, breaking);
        } finally {
            if (firstPerson) FirstPersonBody.end();
            ArmorRenderView.restore(armor);
            SkinOverlays.restore(skin);
        }
    }
}
