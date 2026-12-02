package com.mdk.cosmetic.platform;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
public final class ForgeGameplayEvents {
 public static final class EntityInvulnerabilityCheckEvent extends MutableEvent {
        public static final EventBus<EntityInvulnerabilityCheckEvent> BUS = EventBus.create(EntityInvulnerabilityCheckEvent.class);
  private final Entity entity;private final DamageSource source;private boolean invulnerable;
  public EntityInvulnerabilityCheckEvent(Entity entity,DamageSource source,boolean original){this.entity=entity;this.source=source;invulnerable=original;}
  public Entity getEntity(){return entity;} public DamageSource getSource(){return source;}
  public void setPermanentlyInvulnerable(boolean value){invulnerable=value;} public boolean isInvulnerable(){return invulnerable;}
 }
 public static final class BlockDropsEvent extends MutableEvent {
        public static final EventBus<BlockDropsEvent> BUS = EventBus.create(BlockDropsEvent.class);
  private final ServerLevel level;private final BlockState state;private final BlockEntity blockEntity;private final Entity breaker;private final ItemStack tool;private final BlockPos pos;private final List<ItemEntity> drops;
  private int droppedExperience;
  public BlockDropsEvent(ServerLevel level,BlockState state,BlockEntity blockEntity,Entity breaker,ItemStack tool,BlockPos pos,List<ItemEntity> drops){this.level=level;this.state=state;this.blockEntity=blockEntity;this.breaker=breaker;this.tool=tool;this.pos=pos;this.drops=drops;}
  public BlockEntity getBlockEntity(){return blockEntity;}
  public ServerLevel getLevel(){return level;} public BlockState getState(){return state;} public Entity getBreaker(){return breaker;} public ItemStack getTool(){return tool;} public BlockPos getPos(){return pos;} public List<ItemEntity> getDrops(){return drops;}
  public void setDroppedExperience(int value){droppedExperience=value;} public int getDroppedExperience(){return droppedExperience;}
 }
 public static final class ItemAttributeModifierEvent extends MutableEvent {
        public static final EventBus<ItemAttributeModifierEvent> BUS = EventBus.create(ItemAttributeModifierEvent.class);
  private final ItemStack stack;private final List<ItemAttributeModifiers.Entry> entries;
  public ItemAttributeModifierEvent(ItemStack stack,ItemAttributeModifiers original){this.stack=stack;entries=new ArrayList<>(original.modifiers());}
  public ItemStack getItemStack(){return stack;}
  public void addModifier(Holder<Attribute> attribute,AttributeModifier modifier,EquipmentSlotGroup slot){entries.add(new ItemAttributeModifiers.Entry(attribute,modifier,slot));}
  public ItemAttributeModifiers result(boolean show){return new ItemAttributeModifiers(List.copyOf(entries));}
 }
}
