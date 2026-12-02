package com.mdk.cosmetic.client;
import net.minecraft.world.item.ItemStack;
public interface EquipmentRenderData {
 ItemStack mdk$getHelmet();
 ItemStack mdk$getBackpack();
 int mdk$getEntityId();
 net.minecraft.world.entity.LivingEntity mdk$getActor();
 float mdk$getPartialTick();
 boolean mdk$isFirstPerson();
 void mdk$setFirstPerson(boolean firstPerson);
 void mdk$setEquipment(ItemStack helmet, ItemStack backpack, net.minecraft.world.entity.LivingEntity actor, float partialTick);

 static net.minecraft.world.entity.LivingEntity actor(net.minecraft.client.renderer.entity.state.EntityRenderState state) {
     return state instanceof EquipmentRenderData equipment ? equipment.mdk$getActor() : null;
 }
}
