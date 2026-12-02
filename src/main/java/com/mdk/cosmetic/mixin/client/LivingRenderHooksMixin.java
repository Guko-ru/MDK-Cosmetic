package com.mdk.cosmetic.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mdk.cosmetic.client.eyes.ArmorRenderView;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mdk.cosmetic.client.eyes.SkinOverlays;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingRenderHooksMixin {
    @WrapMethod(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V")
    private void mdk$render(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector buffers, CameraRenderState camera,
            Operation<Void> original) {
        var entity = EquipmentRenderData.actor(state);
        var renderer = (LivingEntityRenderer<?, ?, ?>) (Object) this;
        if (entity == null) {
            original.call(state, pose, buffers, camera);
            return;
        }

        Events.dispatch(new ClientEvents.RenderLivingEvent.Pre<>(entity, renderer));
        try {
            if (entity instanceof AbstractClientPlayer player && renderer instanceof AvatarRenderer<?> playerRenderer) {
                var previousSkin = SkinOverlays.begin(player, playerRenderer.getModel(), false);
                var previousArmor = ArmorRenderView.begin(player);
                boolean firstPerson = FirstPersonBody.drawing(player);
                if (firstPerson) pose.pushPose();
                try {
                    if (firstPerson) FirstPersonBody.project(player, pose);
                    Events.dispatch(new ClientEvents.RenderPlayerEvent.Pre(player, playerRenderer));
                    original.call(state, pose, buffers, camera);
                    Events.dispatch(new ClientEvents.RenderPlayerEvent.Post(player, playerRenderer));
                } finally {
                    if (firstPerson) pose.popPose();
                    ArmorRenderView.restore(previousArmor);
                    SkinOverlays.restore(previousSkin);
                }
            } else {
                original.call(state, pose, buffers, camera);
            }
        } finally {
            Events.dispatch(new ClientEvents.RenderLivingEvent.Post<>(entity, renderer));
        }
    }
}
