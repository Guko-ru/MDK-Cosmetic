package com.mdk.cosmetic.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets="de.maxhenkel.corpse.gui.CorpseContainerFactory",remap=false)
abstract class PhantomCorpseFactoryMixin {
    @Redirect(method="create(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/network/RegistryFriendlyByteBuf;)Lde/maxhenkel/corpse/gui/CorpseContainerBase;",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/player/Player;getBoundingBox()Lnet/minecraft/world/phys/AABB;"),require=0)
    private AABB mdkcosmetic$findCorpseAroundPhantom(Player player){
        return cameraOrigin(player).getBoundingBox();
    }

    @Redirect(method="lambda$create$0",at=@At(value="INVOKE",
            target="Lde/maxhenkel/corpse/entities/CorpseEntity;distanceTo(Lnet/minecraft/world/entity/Entity;)F"),require=0)
    private static float mdkcosmetic$checkCorpseDistance(@Coerce Entity corpse,Entity player){
        return corpse.distanceTo(cameraOrigin(player));
    }

    private static Entity cameraOrigin(Entity body){
        var client=net.minecraft.client.Minecraft.getInstance();
        return body==client.player&&client.getCameraEntity() instanceof com.mdk.cosmetic.CollectorHelperEntities.Phantom phantom?phantom:body;
    }
}
