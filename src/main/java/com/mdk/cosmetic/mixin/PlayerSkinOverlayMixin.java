package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.eyes.SkinOverlays;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(AvatarRenderer.class)
abstract class PlayerSkinOverlayMixin {
    @WrapMethod(method = "renderHand")
    private void mdk$handPass(PoseStack poses, SubmitNodeCollector buffers, int light, ResourceLocation skin,
                              ModelPart arm, boolean showSleeve, Operation<Void> operation) {
        AbstractClientPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            operation.call(poses, buffers, light, skin, arm, showSleeve);
            return;
        }
        var previous = SkinOverlays.begin(player, model(), true);
        try {
            operation.call(poses, buffers, light, skin, arm, showSleeve);
        } finally {
            SkinOverlays.restore(previous);
        }
    }

    private PlayerModel model() { return ((AvatarRenderer<?>) (Object) this).getModel(); }
}

