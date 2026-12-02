package com.mdk.cosmetic.mixin.client;
import com.mdk.cosmetic.client.EquipmentRenderData;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
@Mixin(LivingEntityRenderState.class) public abstract class EquipmentRenderStateMixin implements EquipmentRenderData {
 @Unique private ItemStack mdk$helmet=ItemStack.EMPTY;
 @Unique private ItemStack mdk$backpack=ItemStack.EMPTY;
 @Unique private net.minecraft.world.entity.LivingEntity mdk$actor;
 @Unique private float mdk$partialTick;
 @Unique private boolean mdk$firstPerson;
 public boolean mdk$isFirstPerson() { return mdk$firstPerson; }
 public void mdk$setFirstPerson(boolean firstPerson) { mdk$firstPerson = firstPerson; }
 public float mdk$getPartialTick() { return mdk$partialTick; }
 public ItemStack mdk$getHelmet(){return mdk$helmet;}
 public ItemStack mdk$getBackpack(){return mdk$backpack;}
 public int mdk$getEntityId(){return mdk$actor == null ? 0 : mdk$actor.getId();}
 public net.minecraft.world.entity.LivingEntity mdk$getActor(){return mdk$actor;}
 public void mdk$setEquipment(ItemStack helmet,ItemStack backpack,net.minecraft.world.entity.LivingEntity actor, float partialTick){
     mdk$helmet=helmet;mdk$backpack=backpack;mdk$actor=actor;mdk$partialTick=partialTick;mdk$firstPerson=false;
 }
}
