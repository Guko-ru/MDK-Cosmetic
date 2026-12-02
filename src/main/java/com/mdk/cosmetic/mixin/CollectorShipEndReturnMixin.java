package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorShip;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Repeat End exits use the portal directly, rather than PlayerList's respawn event. */
@Mixin(EndPortalBlock.class)
public abstract class CollectorShipEndReturnMixin {
    @Inject(method="getPortalDestination",at=@At("HEAD"),cancellable=true)
    private void collectorHome(ServerLevel source,Entity entity,BlockPos portal,CallbackInfoReturnable<DimensionTransition> result){
        if(source.dimension()!=Level.END || !(entity instanceof ServerPlayer player))return;
        var home=CollectorShip.boundReturn(player);
        if(home!=null)result.setReturnValue(home);
    }
}
