package com.mdk.cosmetic;
import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.*;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;
import com.mdk.cosmetic.platform.RegistryBatch;
import com.mdk.cosmetic.platform.RegistryEntry;
public final class CinderRegistry {
    private static final RegistryBatch<ArmorMaterial> MATERIALS=RegistryBatch.create(Registries.ARMOR_MATERIAL,MDKCosmetic.MOD_ID);
    private static final RegistryBatch<Item> ITEMS=RegistryBatch.create(Registries.ITEM,MDKCosmetic.MOD_ID);
    private static final RegistryBatch<MobEffect> EFFECTS=RegistryBatch.create(Registries.MOB_EFFECT,MDKCosmetic.MOD_ID);
    public static final RegistryEntry<ArmorMaterial,ArmorMaterial> MATERIAL=MATERIALS.register("cinder_armor",()->new ArmorMaterial(
        net.minecraft.Util.make(new EnumMap<>(ArmorItem.Type.class),m->{m.put(ArmorItem.Type.HELMET,12);m.put(ArmorItem.Type.CHESTPLATE,20);m.put(ArmorItem.Type.LEGGINGS,16);m.put(ArmorItem.Type.BOOTS,12);m.put(ArmorItem.Type.BODY,0);}),20,SoundEvents.ARMOR_EQUIP_NETHERITE,()->Ingredient.of(Items.NETHERITE_INGOT),List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_armor"))),12F,.15F));
    public static final RegistryEntry<Item,ArmorItem> HELMET=piece("helmet",ArmorItem.Type.HELMET),CHEST=piece("chestplate",ArmorItem.Type.CHESTPLATE),LEGS=piece("leggings",ArmorItem.Type.LEGGINGS),BOOTS=piece("boots",ArmorItem.Type.BOOTS);
    public static final RegistryEntry<MobEffect,Marker> LAVA_VISION=EFFECTS.register("cinder_lava_vision",Marker::new),LAVA_WALK=EFFECTS.register("cinder_lava_walk",Marker::new);
    private static RegistryEntry<Item,ArmorItem> piece(String name,ArmorItem.Type type){return ITEMS.register("cinder_"+name,()->new ArmorItem(MATERIAL,type,new Item.Properties().fireResistant().rarity(Rarity.EPIC).durability(type.getDurability(96)).component(DataComponents.ITEM_NAME,Component.translatable("item.mdkcosmetic.cinder_"+name).withStyle(s->s.withColor(0xFF6622)))));}
    public static Item item(net.minecraft.world.entity.EquipmentSlot slot){return switch(slot){case HEAD->HELMET.get();case CHEST->CHEST.get();case LEGS->LEGS.get();case FEET->BOOTS.get();default->throw new IllegalArgumentException();};}
    public static void register(IEventBus bus){MATERIALS.register(bus);ITEMS.register(bus);EFFECTS.register(bus);bus.addListener(CinderTeleportPayload::register);bus.addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent e)->e.enqueueWork(()->{
        var armor=net.minecraft.world.entity.ai.attributes.Attributes.ARMOR.value();var range=(net.minecraft.world.entity.ai.attributes.RangedAttribute)armor;
        int armorWithGuardianTraining = 60 + HelperGuardianTraining.PLAYER_BONUS_RANKS;
        ((com.mdk.cosmetic.mixin.CinderArmorRangeAccess)armor).mdk$setMax(Math.max(armorWithGuardianTraining,range.getMaxValue()));
    }));net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(CinderEffects::onDamage);net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(CollectorMeteorAssembly::onClick);}
    public static final class Marker extends MobEffect {public Marker(){super(MobEffectCategory.BENEFICIAL,0xFF6622);}}
}
