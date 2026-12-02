package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorHelpers;
import com.mdk.cosmetic.client.CollectorHelpersClient;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class MimicClimbMixin {
    @Inject(method="onClimbable",at=@At("RETURN"),cancellable=true)
    private void mdkcosmetic$mimicWall(CallbackInfoReturnable<Boolean> result){
        if(result.getReturnValue() || !((Object)this instanceof Player p) || !p.horizontalCollision
                || p.isSpectator() || p.isShiftKeyDown() || p.isInWater() || p.getAbilities().flying || p.isFallFlying())return;
        if(p instanceof ServerPlayer server?CollectorHelpers.climbing(CollectorHelpers.data(server)):
                p.level().isClientSide() && CollectorHelpersClient.mimicClimbing(p))result.setReturnValue(true);
    }
}
