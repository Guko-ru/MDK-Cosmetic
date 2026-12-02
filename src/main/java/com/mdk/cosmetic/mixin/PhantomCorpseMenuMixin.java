package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorHelperEntities;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets="de.maxhenkel.corpse.gui.CorpseContainerBase",remap=false)
abstract class PhantomCorpseMenuMixin {
    @Redirect(method="stillValid",at=@At(value="INVOKE",
            target="Lde/maxhenkel/corpse/entities/CorpseEntity;distanceTo(Lnet/minecraft/world/entity/Entity;)F"),require=0)
    private float mdkcosmetic$validateFromPhantom(@org.spongepowered.asm.mixin.injection.Coerce Entity corpse,Entity player){
        Entity origin=player instanceof Player owner?CollectorHelperEntities.phantomMenuTarget(owner,corpse):player;
        return corpse.distanceTo(origin);
    }
}
