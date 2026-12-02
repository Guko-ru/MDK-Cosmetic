package com.mdk.cosmetic.client;
import net.minecraft.world.item.ItemStack;
public interface EquipmentRenderData {
 ItemStack mdk$getHelmet();
 ItemStack mdk$getBackpack();
 int mdk$getEntityId();
 net.minecraft.world.entity.LivingEntity mdk$getActor();
 void mdk$setEquipment(ItemStack helmet,ItemStack backpack,net.minecraft.world.entity.LivingEntity actor);

 static net.minecraft.world.entity.LivingEntity actor(net.minecraft.client.renderer.entity.state.EntityRenderState state) {
     return state instanceof EquipmentRenderData data ? data.mdk$getActor() : null;
 }
}
