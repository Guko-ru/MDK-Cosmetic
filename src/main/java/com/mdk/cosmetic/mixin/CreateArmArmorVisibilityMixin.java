package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyClient;
import net.minecraftforge.client.event.RenderArmEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// These gloves cache equipped armor at client tick time and cancel the normal hand render.
// Skip only their optional draw call so subsequent handlers and the player's own arm still render.
@Pseudo
@Mixin(targets={
        "com.simibubi.create.content.equipment.armor.NetheriteBacktankFirstPersonRenderer",
        "net.mcreator.createstuffadditions.client.renderer.exoskeleton.AndesiteExoskeletonFirstPersonRenderer",
        "net.mcreator.createstuffadditions.client.renderer.exoskeleton.BrassExoskeletonFirstPersonRenderer",
        "net.mcreator.createstuffadditions.client.renderer.exoskeleton.CopperExoskeletonFirstPersonRenderer",
        "net.mcreator.createstuffadditions.client.renderer.jetpack.NetheriteJetpackFirstPersonRenderer"
}, remap=false)
abstract class CreateArmArmorVisibilityMixin {
    @Inject(method="onRenderPlayerHand", at=@At("HEAD"), cancellable=true, require=0)
    private static void mdk$hideGloves(RenderArmEvent event, CallbackInfo info) {
        if (BodyClient.hidesArmor(net.minecraft.client.Minecraft.getInstance().player, net.minecraft.world.entity.EquipmentSlot.CHEST)) info.cancel();
    }
}
