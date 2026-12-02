package com.mdk.cosmetic.client;
import net.minecraft.world.item.ItemStack;
public interface EquipmentRenderData {
 ItemStack mdk$getHelmet();
 ItemStack mdk$getBackpack();
 int mdk$getEntityId();
 net.minecraft.world.entity.LivingEntity mdk$getActor();
 float mdk$getPartialTick();
 void mdk$setEquipment(ItemStack helmet, ItemStack backpack, net.minecraft.world.entity.LivingEntity actor, float partialTick);

 static net.minecraft.world.entity.LivingEntity actor(net.minecraft.client.renderer.entity.state.LivingEntityRenderState state) {
     return ((EquipmentRenderData) state).mdk$getActor();
 }
}
