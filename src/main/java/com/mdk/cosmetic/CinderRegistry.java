package com.mdk.cosmetic;

import net.neoforged.neoforge.common.NeoForge;

import com.mdk.cosmetic.platform.ArmorDefinition;
import com.mdk.cosmetic.platform.CosmeticArmorItem;
import net.minecraft.world.item.equipment.ArmorType;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import com.mdk.cosmetic.platform.RegistryBatch;
import com.mdk.cosmetic.platform.RegistryEntry;
public final class CinderRegistry {
    private static final RegistryBatch<Item> ITEMS=RegistryBatch.create(Registries.ITEM,MDKCosmetic.MOD_ID);
    private static final RegistryBatch<MobEffect> EFFECTS=RegistryBatch.create(Registries.MOB_EFFECT,MDKCosmetic.MOD_ID);
    public static final ArmorDefinition MATERIAL=new ArmorDefinition(
        net.minecraft.util.Util.make(new EnumMap<>(ArmorType.class),m->{m.put(ArmorType.HELMET,12);m.put(ArmorType.CHESTPLATE,20);m.put(ArmorType.LEGGINGS,16);m.put(ArmorType.BOOTS,12);m.put(ArmorType.BODY,0);}),20,SoundEvents.ARMOR_EQUIP_NETHERITE,net.minecraft.tags.ItemTags.REPAIRS_NETHERITE_ARMOR,List.of(new ArmorDefinition.Layer(Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_armor"))),12F,.15F);
    public static final RegistryEntry<Item,CosmeticArmorItem> HELMET=piece("helmet",ArmorType.HELMET),CHEST=piece("chestplate",ArmorType.CHESTPLATE),LEGS=piece("leggings",ArmorType.LEGGINGS),BOOTS=piece("boots",ArmorType.BOOTS);
    public static final RegistryEntry<MobEffect,Marker> LAVA_VISION=EFFECTS.register("cinder_lava_vision",Marker::new),LAVA_WALK=EFFECTS.register("cinder_lava_walk",Marker::new);
    private static RegistryEntry<Item,CosmeticArmorItem> piece(String name,ArmorType type){return ITEMS.register("cinder_"+name,()->new CosmeticArmorItem(MATERIAL,type,new Item.Properties().fireResistant().rarity(Rarity.EPIC).durability(type.getDurability(96)).component(DataComponents.ITEM_NAME,Component.translatable("item.mdkcosmetic.cinder_"+name).withStyle(s->s.withColor(0xFF6622)))));}
    public static Item item(net.minecraft.world.entity.EquipmentSlot slot){return switch(slot){case HEAD->HELMET.get();case CHEST->CHEST.get();case LEGS->LEGS.get();case FEET->BOOTS.get();default->throw new IllegalArgumentException();};}
    public static void register(IEventBus bus){ITEMS.register(bus);EFFECTS.register(bus);bus.addListener(CinderTeleportPayload::register);bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e)->e.enqueueWork(()->{
        var armor=net.minecraft.world.entity.ai.attributes.Attributes.ARMOR.value();var range=(net.minecraft.world.entity.ai.attributes.RangedAttribute)armor;
        int armorWithGuardianTraining = 60 + HelperGuardianTraining.PLAYER_BONUS_RANKS;
        ((com.mdk.cosmetic.mixin.CinderArmorRangeAccess)armor).mdk$setMax(Math.max(armorWithGuardianTraining,range.getMaxValue()));
    }));NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent.class, com.mdk.cosmetic.platform.CancellableListeners.listener((java.util.function.Predicate<net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent>)CinderEffects::onDamage));NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock.class, com.mdk.cosmetic.platform.CancellableListeners.listener((java.util.function.Predicate<net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock>)CollectorMeteorAssembly::onClick));}
    public static final class Marker extends MobEffect {public Marker(){super(MobEffectCategory.BENEFICIAL,0xFF6622);}}
}
