package com.mdk.cosmetic.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mdk.cosmetic.client.eyes.ArmorRenderView;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mdk.cosmetic.client.eyes.SkinOverlays;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ModelFeatureRenderer.class)
abstract class DeferredAvatarModelMixin {
    @WrapMethod(method = "prepareModel")
    private <S> void mdk$avatarFrame(ModelFeatureRenderer.Submit<S> submission, Operation<Void> render) {
        if (!(submission.model() instanceof PlayerModel model)
                || !(submission.state() instanceof EquipmentRenderData data)
                || !(data.mdk$getActor() instanceof AbstractClientPlayer player)) {
            render.call(submission);
            return;
        }
        var skin = SkinOverlays.begin(player, model, false);
        var armor = ArmorRenderView.begin(player);
        boolean firstPerson = data.mdk$isFirstPerson() && player instanceof LocalPlayer;
        if (firstPerson) FirstPersonBody.begin((LocalPlayer) player);
        try {
            render.call(submission);
        } finally {
            if (firstPerson) FirstPersonBody.end();
            ArmorRenderView.restore(armor);
            SkinOverlays.restore(skin);
        }
    }
}
