package com.mdk.cosmetic;

import com.mdk.cosmetic.platform.ArmorDefinition;
import com.mdk.cosmetic.platform.CosmeticArmorItem;
import net.minecraft.world.item.equipment.ArmorType;


import java.util.EnumMap;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.common.MinecraftForge;
import com.mdk.cosmetic.platform.RegistryEntry;
import com.mdk.cosmetic.platform.RegistryBatch;

/** MDK Cosmetic registry. New refinement GUI in v1.18.6 retains legacy registry IDs. */
@Mod(MDKCosmetic.MOD_ID)
public final class MDKCosmetic {
    public static final String MOD_ID = "mdkcosmetic";
    public static final ResourceLocation COLLECTOR_ENCHANTMENT_ID =
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "collector");
    public static final TagKey<Item> COLLECTOR_WEAPONS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "collector_weapons"));
    private static final RegistryBatch<MobEffect> MOB_EFFECTS =
            RegistryBatch.create(Registries.MOB_EFFECT, MOD_ID);
    public static final RegistryEntry<MobEffect, GreedAuraEffect> GREED_AURA =
            MOB_EFFECTS.register("greed_aura", GreedAuraEffect::new);
    public static final RegistryEntry<MobEffect, ProductivityAuraEffect> PRODUCTIVITY_AURA =
            MOB_EFFECTS.register("productivity_aura", ProductivityAuraEffect::new);
    private static final RegistryBatch<StructureType<?>> STRUCTURE_TYPES =
            RegistryBatch.create(Registries.STRUCTURE_TYPE, MOD_ID);
    private static final RegistryBatch<StructurePieceType> STRUCTURE_PIECES =
            RegistryBatch.create(Registries.STRUCTURE_PIECE, MOD_ID);
    public static final RegistryEntry<StructureType<?>, StructureType<CollectorOriginStructure>> COLLECTOR_ORIGIN_STRUCTURE_TYPE =
            STRUCTURE_TYPES.register("collector_origin", () -> () -> CollectorOriginStructure.CODEC);
    public static final RegistryEntry<StructurePieceType, StructurePieceType> COLLECTOR_ORIGIN_PIECE_TYPE =
            STRUCTURE_PIECES.register("collector_origin_piece", () -> (StructurePieceType.ContextlessType) CollectorOriginPiece::new);
    private static final RegistryBatch<Item> ITEMS = RegistryBatch.create(Registries.ITEM, MOD_ID);
    static final RegistryBatch<EntityType<?>> ENTITY_TYPES =
            RegistryBatch.create(Registries.ENTITY_TYPE, MOD_ID);
    public static final RegistryEntry<EntityType<?>, EntityType<CollectorSoulEntity>> COLLECTOR_SOUL_ENTITY =
            ENTITY_TYPES.register("collector_soul_entity", () -> EntityType.Builder.of(
                    CollectorSoulEntity::new, MobCategory.MONSTER)
                    .sized(0.95F,0.95F).clientTrackingRange(9).updateInterval(2)
                    .build(com.mdk.cosmetic.platform.RegistryContext.entityKey()));
    public static final RegistryEntry<EntityType<?>, EntityType<UnoEntity>> UNO_ENTITY =
            ENTITY_TYPES.register("uno", () -> EntityType.Builder.of(
                    UnoEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F).clientTrackingRange(9).updateInterval(2)
                    .build(com.mdk.cosmetic.platform.RegistryContext.entityKey()));

    public static final RegistryEntry<EntityType<?>, EntityType<CollectorHeartEntity>> COLLECTOR_HEART_ENTITY =
            ENTITY_TYPES.register("collector_heart", () -> EntityType.Builder.of(
                    CollectorHeartEntity::new, MobCategory.MONSTER)
                    .sized(1.25F, 1.25F).clientTrackingRange(10).updateInterval(2)
                    .build(com.mdk.cosmetic.platform.RegistryContext.entityKey()));
    public static final RegistryEntry<EntityType<?>, EntityType<CollectorEchoEntity>> COLLECTOR_ECHO =
            ENTITY_TYPES.register("collector_echo", () -> EntityType.Builder.of(CollectorEchoEntity::new, MobCategory.MISC)
                    .sized(.6F, 1.8F).noSave().clientTrackingRange(8).updateInterval(2).build(com.mdk.cosmetic.platform.RegistryContext.entityKey()));

    private static final RegistryBatch<Block> BLOCKS = RegistryBatch.create(Registries.BLOCK, MOD_ID);
    // All items from the mod appear in one dedicated creative inventory tab.
    private static final RegistryBatch<BlockEntityType<?>> BLOCK_ENTITIES =
            RegistryBatch.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    private static final RegistryBatch<MenuType<?>> MENUS =
            RegistryBatch.create(Registries.MENU, MOD_ID);
    private static final RegistryBatch<CreativeModeTab> CREATIVE_TABS =
            RegistryBatch.create(Registries.CREATIVE_MODE_TAB, MOD_ID);

    // Collector armor: +2 armor points over corresponding netherite piece.
    // Netherite: helmet 3, chestplate 8, leggings 6, boots 3.
    public static final ArmorDefinition COLLECTOR_ARMOR_MATERIAL =
            new ArmorDefinition(
                    Util.make(new EnumMap<>(ArmorType.class), map -> {
                        map.put(ArmorType.HELMET, 5);
                        map.put(ArmorType.CHESTPLATE, 10);
                        map.put(ArmorType.LEGGINGS, 8);
                        map.put(ArmorType.BOOTS, 5);
                        map.put(ArmorType.BODY, 0);
                    }), 18, SoundEvents.ARMOR_EQUIP_NETHERITE,
                    net.minecraft.tags.ItemTags.REPAIRS_NETHERITE_ARMOR,
                    List.of(
                            // Dark Collector armor plate, never recolored.
                            new ArmorDefinition.Layer(ResourceLocation.fromNamespaceAndPath(MOD_ID, "collector_armor")),
                            // Accent-only armor pixels: tinted according to the vanilla smithing trim component.
                            new ArmorDefinition.Layer(ResourceLocation.fromNamespaceAndPath(MOD_ID, "collector_armor"), "_accent", true)
                    ),
                    5.0F, 0.1F);
    // Equipped Collector helmet uses the actual imported geometry rather than the flat vanilla helmet shell.
    // Same attributes as the ordinary Collector armor. The separate material only changes 3D UV layers.
    public static final ArmorDefinition COLLECTOR_HELMET_GEO_MATERIAL =
            new ArmorDefinition(
                    Util.make(new EnumMap<>(ArmorType.class), map -> {
                        for (ArmorType type : ArmorType.values()) map.put(type, 0);
                        map.put(ArmorType.HELMET, 5);
                    }), 18, SoundEvents.ARMOR_EQUIP_NETHERITE,
                    net.minecraft.tags.ItemTags.REPAIRS_NETHERITE_ARMOR,
                    List.of(new ArmorDefinition.Layer(ResourceLocation.fromNamespaceAndPath(MOD_ID, "collector_helmet_geo")),
                            new ArmorDefinition.Layer(ResourceLocation.fromNamespaceAndPath(MOD_ID, "collector_helmet_geo"), "_accent", true)),
                    5.0F, 0.1F);


    public static final RegistryEntry<Item, SpawnEggItem> COLLECTOR_SOUL_SPAWN_EGG =
            ITEMS.register("collector_soul_spawn_egg", () -> new SpawnEggItem(new Item.Properties().spawnEgg(COLLECTOR_SOUL_ENTITY.get())));
    public static final RegistryEntry<Item, SpawnEggItem> UNO_SPAWN_EGG =
            ITEMS.register("uno_spawn_egg", () -> new SpawnEggItem(new Item.Properties().spawnEgg(UNO_ENTITY.get())));

    public static final RegistryEntry<Item, CosmeticArmorItem> COLLECTOR_HELMET =
            ITEMS.register("collector_helmet", () -> new CosmeticArmorItem(
                    COLLECTOR_HELMET_GEO_MATERIAL, ArmorType.HELMET,
                    new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).durability(ArmorType.HELMET.getDurability(40))));
    public static final RegistryEntry<Item, CosmeticArmorItem> COLLECTOR_CHESTPLATE =
            ITEMS.register("collector_chestplate", () -> new CosmeticArmorItem(
                    COLLECTOR_ARMOR_MATERIAL, ArmorType.CHESTPLATE,
                    new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).durability(ArmorType.CHESTPLATE.getDurability(40))));
    public static final RegistryEntry<Item, CosmeticArmorItem> COLLECTOR_LEGGINGS =
            ITEMS.register("collector_leggings", () -> new CosmeticArmorItem(
                    COLLECTOR_ARMOR_MATERIAL, ArmorType.LEGGINGS,
                    new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).durability(ArmorType.LEGGINGS.getDurability(40))));
    public static final RegistryEntry<Item, CosmeticArmorItem> COLLECTOR_BOOTS =
            ITEMS.register("collector_boots", () -> new CosmeticArmorItem(
                    COLLECTOR_ARMOR_MATERIAL, ArmorType.BOOTS,
                    new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).durability(ArmorType.BOOTS.getDurability(40))));


    public static final RegistryEntry<MobEffect, ShardGuardEffects.WaterWalking> SHARD_WATER_WALKING = MOB_EFFECTS.register("shard_guard_water_walking",ShardGuardEffects.WaterWalking::new);
    public static final RegistryEntry<MobEffect, ShardGuardEffects.Frozen> SHARD_FROZEN = MOB_EFFECTS.register("shard_guard_frozen",ShardGuardEffects.Frozen::new);

    public static final RegistryEntry<MobEffect, ArchonEffects.Unhindered> ARCHON_UNHINDERED = MOB_EFFECTS.register("archon_unhindered",ArchonEffects.Unhindered::new);

    // Shard Guard (T1): diamond-equivalent defense and its own ice/water abilities.
    public static final ArmorDefinition SHARD_GUARD_ARMOR_MATERIAL =
            new ArmorDefinition(
                    Util.make(new EnumMap<>(ArmorType.class), map -> {
                        map.put(ArmorType.HELMET, 3); map.put(ArmorType.CHESTPLATE, 8);
                        map.put(ArmorType.LEGGINGS, 6); map.put(ArmorType.BOOTS, 3); map.put(ArmorType.BODY, 0);
                    }), 10, SoundEvents.ARMOR_EQUIP_DIAMOND, net.minecraft.tags.ItemTags.REPAIRS_DIAMOND_ARMOR,
                    List.of(new ArmorDefinition.Layer(ResourceLocation.fromNamespaceAndPath(MOD_ID,"shard_guard_armor"))), 2.0F, 0.0F);
    public static final ArmorDefinition SHARD_GUARD_HELMET_MATERIAL =
            new ArmorDefinition(
                    Util.make(new EnumMap<>(ArmorType.class), map -> {
                        for (ArmorType type : ArmorType.values()) map.put(type, 0);
                        map.put(ArmorType.HELMET, 3);
                    }), 10, SoundEvents.ARMOR_EQUIP_DIAMOND, net.minecraft.tags.ItemTags.REPAIRS_DIAMOND_ARMOR,
                    List.of(new ArmorDefinition.Layer(ResourceLocation.fromNamespaceAndPath(MOD_ID,"shard_guard_helmet"))), 2.0F, 0.0F);
    private static Item.Properties shardGuardProperties(String name, ArmorType type) {
        return new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON).durability(type.getDurability(33))
                .component(DataComponents.ITEM_NAME, Component.translatable("item.mdkcosmetic."+name).withStyle(ChatFormatting.AQUA));
    }
    public static final RegistryEntry<Item, CosmeticArmorItem> SHARD_GUARD_HELMET = ITEMS.register("shard_guard_helmet",
            () -> new CosmeticArmorItem(SHARD_GUARD_HELMET_MATERIAL, ArmorType.HELMET, shardGuardProperties("shard_guard_helmet",ArmorType.HELMET)));
    public static final RegistryEntry<Item, CosmeticArmorItem> SHARD_GUARD_CHESTPLATE = ITEMS.register("shard_guard_chestplate",
            () -> new CosmeticArmorItem(SHARD_GUARD_ARMOR_MATERIAL, ArmorType.CHESTPLATE, shardGuardProperties("shard_guard_chestplate",ArmorType.CHESTPLATE)));
    public static final RegistryEntry<Item, CosmeticArmorItem> SHARD_GUARD_LEGGINGS = ITEMS.register("shard_guard_leggings",
            () -> new CosmeticArmorItem(SHARD_GUARD_ARMOR_MATERIAL, ArmorType.LEGGINGS, shardGuardProperties("shard_guard_leggings",ArmorType.LEGGINGS)));
    public static final RegistryEntry<Item, CosmeticArmorItem> SHARD_GUARD_BOOTS = ITEMS.register("shard_guard_boots",
            () -> new CosmeticArmorItem(SHARD_GUARD_ARMOR_MATERIAL, ArmorType.BOOTS, shardGuardProperties("shard_guard_boots",ArmorType.BOOTS)));

    // Archon T3: higher total defense, toughness, knockback resistance and durability than T2.
    public static final ArmorDefinition ARCHON_ARMOR_MATERIAL=new ArmorDefinition(
            Util.make(new EnumMap<>(ArmorType.class),map->{map.put(ArmorType.HELMET,6);map.put(ArmorType.CHESTPLATE,10);map.put(ArmorType.LEGGINGS,8);map.put(ArmorType.BOOTS,6);map.put(ArmorType.BODY,0);}),
            20,SoundEvents.ARMOR_EQUIP_NETHERITE,net.minecraft.tags.ItemTags.REPAIRS_NETHERITE_ARMOR,List.of(new ArmorDefinition.Layer(ResourceLocation.fromNamespaceAndPath(MOD_ID,"archon_armor"))),6F,.15F);
    private static Item.Properties archonProperties(String piece,ArmorType type){return new Item.Properties().fireResistant().rarity(net.minecraft.world.item.Rarity.EPIC).durability(type.getDurability(48))
            .component(DataComponents.ITEM_NAME,Component.translatable("item.mdkcosmetic.archon_"+piece).withStyle(ChatFormatting.GOLD));}
    public static final RegistryEntry<Item,CosmeticArmorItem> ARCHON_HELMET=ITEMS.register("archon_helmet",()->new CosmeticArmorItem(ARCHON_ARMOR_MATERIAL,ArmorType.HELMET,archonProperties("helmet",ArmorType.HELMET)));
    public static final RegistryEntry<Item,CosmeticArmorItem> ARCHON_CHESTPLATE=ITEMS.register("archon_chestplate",()->new CosmeticArmorItem(ARCHON_ARMOR_MATERIAL,ArmorType.CHESTPLATE,archonProperties("chestplate",ArmorType.CHESTPLATE)));
    public static final RegistryEntry<Item,CosmeticArmorItem> ARCHON_LEGGINGS=ITEMS.register("archon_leggings",()->new CosmeticArmorItem(ARCHON_ARMOR_MATERIAL,ArmorType.LEGGINGS,archonProperties("leggings",ArmorType.LEGGINGS)));
    public static final RegistryEntry<Item,CosmeticArmorItem> ARCHON_BOOTS=ITEMS.register("archon_boots",()->new CosmeticArmorItem(ARCHON_ARMOR_MATERIAL,ArmorType.BOOTS,archonProperties("boots",ArmorType.BOOTS)));

    /** Netherite mining speed = 9; collector multitool = 11 (+2). */
    // Minecraft 1.21.1: implement Tier directly rather than depending on SimpleTier.
    // The netherite incorrect-block tag retains full netherite mining capability.
    public static final ToolMaterial COLLECTOR_TOOL_TIER = new ToolMaterial(
            BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 2600, 13.5F, 6.0F, 20,
            net.minecraft.tags.ItemTags.REPAIRS_NETHERITE_ARMOR);
    public static final RegistryEntry<Item, CollectorSwordItem> COLLECTOR_SWORD =
            ITEMS.register("collector_sword", () -> new CollectorSwordItem(COLLECTOR_TOOL_TIER,
                    new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryEntry<Item, CollectorMultitoolItem> COLLECTOR_PICKAXE =
            ITEMS.register("collector_pickaxe", () -> new CollectorMultitoolItem(
                    new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)
                        .durability(COLLECTOR_TOOL_TIER.durability())
                        .component(net.minecraft.core.component.DataComponents.TOOL, CollectorMultitoolItem.createToolComponent())
                        .attributes(net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                            .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,
                                 new net.minecraft.world.entity.ai.attributes.AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 1 + COLLECTOR_TOOL_TIER.attackDamageBonus(), net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                                 net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND)
                            .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED,
                                 new net.minecraft.world.entity.ai.attributes.AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.8F, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                                 net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND).build())));
    public static final RegistryEntry<Item, ProductivityOrbItem> PRODUCTIVITY_ORB =
            ITEMS.register("productivity_orb", () -> new ProductivityOrbItem(new Item.Properties()
                    .stacksTo(16).rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryEntry<Block, Block> COLLECTOR_ORE_STONE =
            BLOCKS.register("collector_ore_stone", () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE).strength(7F,15F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryEntry<Block, Block> COLLECTOR_ORE_DEEPSLATE =
            BLOCKS.register("collector_ore_deepslate", () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DEEPSLATE).strength(9F,15F).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE)));
    public static final RegistryEntry<Block, Block> COLLECTOR_ORE_NETHERRACK =
            BLOCKS.register("collector_ore_netherrack", () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NETHER).strength(7F,15F).requiresCorrectToolForDrops().sound(SoundType.NETHER_ORE)));
    public static final RegistryEntry<Block, Block> COLLECTOR_ORE_END_STONE =
            BLOCKS.register("collector_ore_end_stone", () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SAND).strength(8F,15F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryEntry<Item, BlockItem> COLLECTOR_ORE_STONE_ITEM = ITEMS.register("collector_ore_stone",
            () -> new BlockItem(COLLECTOR_ORE_STONE.get(),new Item.Properties()));
    public static final RegistryEntry<Item, BlockItem> COLLECTOR_ORE_DEEPSLATE_ITEM = ITEMS.register("collector_ore_deepslate",
            () -> new BlockItem(COLLECTOR_ORE_DEEPSLATE.get(),new Item.Properties()));
    public static final RegistryEntry<Item, BlockItem> COLLECTOR_ORE_NETHERRACK_ITEM = ITEMS.register("collector_ore_netherrack",
            () -> new BlockItem(COLLECTOR_ORE_NETHERRACK.get(),new Item.Properties()));
    public static final RegistryEntry<Item, BlockItem> COLLECTOR_ORE_END_STONE_ITEM = ITEMS.register("collector_ore_end_stone",
            () -> new BlockItem(COLLECTOR_ORE_END_STONE.get(),new Item.Properties()));

    public static final RegistryEntry<Item, GreedOrbItem> GREED_ORB =
            ITEMS.register("greed_orb", () -> new GreedOrbItem(new Item.Properties()
                    .stacksTo(16).rarity(net.minecraft.world.item.Rarity.EPIC)));

    public static final RegistryEntry<Item, Item> POWER_ESSENCE =
            ITEMS.register("power_essence", () -> new Item(new Item.Properties().stacksTo(64)
                    .component(DataComponents.ITEM_NAME, Component.translatable("item.mdkcosmetic.power_essence")
                            .withStyle(ChatFormatting.AQUA))));
    public static final RegistryEntry<Item, Item> RUNE_T1 = ITEMS.register("rune_t1", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryEntry<Item, Item> RUNE_T2 = ITEMS.register("rune_t2", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryEntry<Item, Item> RUNE_T3 = ITEMS.register("rune_t3", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryEntry<Item, Item> RUNE_T4 = ITEMS.register("rune_t4", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryEntry<Item, Item> POWER_CONCENTRATE =
            ITEMS.register("power_concentrate", () -> new Item(new Item.Properties().stacksTo(64)));
    public static final RegistryEntry<Item, Item> CHARGED_POWER_ESSENCE =
            ITEMS.register("charged_power_essence", () -> new Item(new Item.Properties().stacksTo(64)
                    .rarity(net.minecraft.world.item.Rarity.UNCOMMON)
                    .component(DataComponents.ITEM_NAME, Component.translatable("item.mdkcosmetic.charged_power_essence")
                            .withStyle(ChatFormatting.LIGHT_PURPLE))));
    public static final RegistryEntry<Item, Item> PURIFIED_COLLECTOR_COIN =
            ITEMS.register("purified_collector_coin", () -> new Item(new Item.Properties().stacksTo(64)
                    .rarity(net.minecraft.world.item.Rarity.RARE)
                    .component(DataComponents.ITEM_NAME, Component.translatable("item.mdkcosmetic.purified_collector_coin")
                            .withStyle(ChatFormatting.GOLD))));
    public static final RegistryEntry<Block, EssenceWorktableBlock> ESSENCE_WORKTABLE =
            BLOCKS.register("essence_worktable", () -> new EssenceWorktableBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(3.0F)
                            .requiresCorrectToolForDrops().lightLevel(state -> 8).noOcclusion()));
    public static final RegistryEntry<BlockEntityType<?>, BlockEntityType<EssenceWorktableBlockEntity>> ESSENCE_WORKTABLE_BE =
            BLOCK_ENTITIES.register("essence_worktable", () ->
                    new BlockEntityType<>(EssenceWorktableBlockEntity::new, java.util.Set.of(ESSENCE_WORKTABLE.get())));
    public static final RegistryEntry<MenuType<?>, MenuType<EssenceWorktableMenu>> ESSENCE_WORKTABLE_MENU =
            MENUS.register("essence_worktable", () -> new MenuType<>(EssenceWorktableMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final RegistryEntry<Item, BlockItem> ESSENCE_WORKTABLE_ITEM =
            ITEMS.register("essence_worktable", () -> new BlockItem(ESSENCE_WORKTABLE.get(), new Item.Properties()));


    // Collection of Mysteries multiblock (3x3x3)
    public static final RegistryEntry<Item, Item> COLLECTOR_SOUL =
            ITEMS.register("collector_soul", () -> new Item(new Item.Properties().stacksTo(64)
                    .rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryEntry<Block, CollectorCasingBlock> COLLECTOR_CASING =
            BLOCKS.register("collector_casing", () -> new CollectorCasingBlock(
                    BlockBehaviour.Properties.of().noOcclusion().isViewBlocking((s,l,p)->false).isSuffocating((s,l,p)->false).mapColor(MapColor.COLOR_PURPLE)
                            .strength(3.5F, 8F).requiresCorrectToolForDrops()
                            .sound(net.minecraft.world.level.block.SoundType.METAL)));
    public static final RegistryEntry<Item, BlockItem> COLLECTOR_CASING_ITEM =
            ITEMS.register("collector_casing", () -> new BlockItem(COLLECTOR_CASING.get(), new Item.Properties()));
    public static final RegistryEntry<Block, CollectorSoulStorageBlock> COLLECTOR_SOUL_STORAGE =
            BLOCKS.register("collector_soul_storage", () -> new CollectorSoulStorageBlock(
                    BlockBehaviour.Properties.of().noOcclusion().isViewBlocking((s,l,p)->false).isSuffocating((s,l,p)->false).mapColor(MapColor.COLOR_PURPLE)
                            .strength(3.5F, 8F).requiresCorrectToolForDrops()
                            .sound(net.minecraft.world.level.block.SoundType.AMETHYST)
                            .lightLevel(state -> 6)));
    public static final RegistryEntry<Item, CollectorStorageItem> COLLECTOR_SOUL_STORAGE_ITEM =
            ITEMS.register("collector_soul_storage", () -> new CollectorStorageItem(COLLECTOR_SOUL_STORAGE.get(), new Item.Properties().stacksTo(1)));
    public static final RegistryEntry<Block, CollectorLinkBlock> COLLECTOR_LINK =
            BLOCKS.register("collector_link", () -> new CollectorLinkBlock(
                    BlockBehaviour.Properties.of().noOcclusion().isViewBlocking((s,l,p)->false).isSuffocating((s,l,p)->false).mapColor(MapColor.COLOR_PURPLE)
                            .strength(4.0F, 9F).requiresCorrectToolForDrops()
                            .sound(net.minecraft.world.level.block.SoundType.METAL)
                            .lightLevel(state -> state.getValue(CollectorLinkBlock.ACTIVE) ? 10 : 2)));
    public static final RegistryEntry<Item, BlockItem> COLLECTOR_LINK_ITEM =
            ITEMS.register("collector_link", () -> new BlockItem(COLLECTOR_LINK.get(), new Item.Properties()));
    public static final RegistryEntry<BlockEntityType<?>, BlockEntityType<CollectorLinkBlockEntity>> COLLECTOR_LINK_BE =
            BLOCK_ENTITIES.register("collector_link", () -> new BlockEntityType<>(CollectorLinkBlockEntity::new, java.util.Set.of(COLLECTOR_LINK.get())));

    public static final RegistryEntry<BlockEntityType<?>, BlockEntityType<CollectorSoulStorageBlockEntity>> COLLECTOR_SOUL_STORAGE_BE =
            BLOCK_ENTITIES.register("collector_soul_storage", () -> new BlockEntityType<>(CollectorSoulStorageBlockEntity::new, java.util.Set.of(COLLECTOR_SOUL_STORAGE.get())));

    public static final RegistryEntry<MenuType<?>, MenuType<CollectorLinkMenu>> COLLECTOR_LINK_MENU =
            MENUS.register("collector_link_menu", () -> new MenuType<>(CollectorLinkMenu::new, FeatureFlags.DEFAULT_FLAGS));

    // Second-stage Collector Memory, built around the original 3x3x3 multiblock.
    // Portable Collector backpacks: 27 / 45 slots, configurable filters, magnet and memory binding.
    public static final RegistryEntry<Item, CollectorBackpackItem> COLLECTOR_BACKPACK_BASIC =
            ITEMS.register("collector_backpack_basic", () -> new CollectorBackpackItem(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final RegistryEntry<Item, CollectorBackpackItem> COLLECTOR_BACKPACK_REINFORCED =
            ITEMS.register("collector_backpack_reinforced", () -> new CollectorBackpackItem(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryEntry<Item, Item> COLLECTOR_BACKPACK_FILTER =
            ITEMS.register("collector_backpack_filter", () -> new Item(new Item.Properties()));
    public static final RegistryEntry<Item, Item> COLLECTOR_BACKPACK_MAGNET =
            ITEMS.register("collector_backpack_magnet", () -> new StyledNameItem(new Item.Properties().stacksTo(1), ChatFormatting.AQUA));
    public static final RegistryEntry<Item, Item> COLLECTOR_BACKPACK_CRAFTING =
            ITEMS.register("collector_backpack_crafting", () -> new StyledNameItem(new Item.Properties().stacksTo(1), ChatFormatting.GREEN));
    public static final RegistryEntry<Item, Item> COLLECTOR_BACKPACK_FURNACE =
            ITEMS.register("collector_backpack_furnace", () -> new StyledNameItem(new Item.Properties().stacksTo(1), ChatFormatting.GREEN));
    public static final RegistryEntry<Item, Item> COLLECTOR_BACKPACK_TOTEM =
            ITEMS.register("collector_backpack_totem", () -> new StyledNameItem(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE), ChatFormatting.AQUA));
    public static final RegistryEntry<Item, Item> COLLECTOR_BACKPACK_DEATH_VAULT =
            ITEMS.register("collector_backpack_death_vault", () -> new StyledNameItem(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC), ChatFormatting.LIGHT_PURPLE));
    public static final RegistryEntry<Item, SpawnEggItem> COLLECTOR_HEART_SPAWN_EGG =
            ITEMS.register("collector_heart_spawn_egg", () -> new SpawnEggItem(new Item.Properties().spawnEgg(COLLECTOR_HEART_ENTITY.get())));
    public static final RegistryEntry<Item, Item> COLLECTOR_BACKPACK_LINK_KEY =
            ITEMS.register("collector_backpack_link_key", () -> new Item(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryEntry<MenuType<?>, MenuType<CollectorBackpackMenu>> COLLECTOR_BACKPACK_MENU =
            MENUS.register("collector_backpack", () -> new MenuType<>(CollectorBackpackMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final RegistryEntry<MenuType<?>, MenuType<CollectorBackpackMenu>> COLLECTOR_EQUIPPED_BACKPACK_MENU =
            MENUS.register("collector_equipped_backpack", () -> new MenuType<>((id, inv) ->
                    new CollectorBackpackMenu(id, inv, true), FeatureFlags.DEFAULT_FLAGS));
    public static final RegistryEntry<MenuType<?>, MenuType<CollectorEquipmentMenu>> COLLECTOR_EQUIPMENT_MENU =
            MENUS.register("collector_equipment", () -> new MenuType<>(CollectorEquipmentMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final RegistryEntry<Item, Item> COLLECTOR_MEMORY =
            ITEMS.register("collector_memory", () -> new Item(new Item.Properties().stacksTo(1)
                    .rarity(net.minecraft.world.item.Rarity.EPIC)));
    // Final tier: meteor material from the Collector's origin, only the Collector pickaxe can mine it.
    public static final RegistryEntry<Block, CollectorMeteorBlock> COLLECTOR_METEOR_BLOCK =
            BLOCKS.register("collector_meteor_block", () -> new CollectorMeteorBlock(
                    BlockBehaviour.Properties.of().noOcclusion().isViewBlocking((s,l,p)->false).isSuffocating((s,l,p)->false).mapColor(MapColor.COLOR_BLACK)
                            .strength(12.0F, 1200.0F).requiresCorrectToolForDrops()
                            .sound(SoundType.NETHERITE_BLOCK).lightLevel(state -> 8)));
    public static final RegistryEntry<Item, BlockItem> COLLECTOR_METEOR_BLOCK_ITEM =
            ITEMS.register("collector_meteor_block", () -> new BlockItem(COLLECTOR_METEOR_BLOCK.get(), new Item.Properties()));
    public static final RegistryEntry<Block, CollectorAutocraftSpire> COLLECTOR_AUTOCRAFT_SPIRE =
            BLOCKS.register("collector_autocraft_spire", () -> new CollectorAutocraftSpire(
                    BlockBehaviour.Properties.of().noOcclusion().mapColor(MapColor.COLOR_PURPLE)
                            .strength(6.0F, 15.0F).requiresCorrectToolForDrops().sound(SoundType.AMETHYST)
                            .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)
                            .lightLevel(state -> state.getValue(CollectorAutocraftSpire.ACTIVE)
                                    ? (state.getValue(CollectorAutocraftSpire.PART) == CollectorAutocraftSpire.Part.CROWN ? 12 : 6) : 0)));
    public static final RegistryEntry<Item, BlockItem> COLLECTOR_AUTOCRAFT_SPIRE_ITEM =
            ITEMS.register("collector_autocraft_spire", () -> new BlockItem(COLLECTOR_AUTOCRAFT_SPIRE.get(), new Item.Properties()));
    public static final RegistryEntry<BlockEntityType<?>, BlockEntityType<CollectorAutocraftSpireBlockEntity>> COLLECTOR_AUTOCRAFT_SPIRE_BE =
            BLOCK_ENTITIES.register("collector_autocraft_spire", () -> new BlockEntityType<>(CollectorAutocraftSpireBlockEntity::new, java.util.Set.of(COLLECTOR_AUTOCRAFT_SPIRE.get())));
    public static final RegistryEntry<Block, CollectorVoidPortalBlock> COLLECTOR_VOID_PORTAL =
            BLOCKS.register("collector_void_portal", () -> new CollectorVoidPortalBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE)
                            .noCollision().noOcclusion().strength(-1.0F, 3600000.0F)
                            .lightLevel(state -> 12)));
    public static final RegistryEntry<Block, CollectorVoidReturnBlock> COLLECTOR_VOID_RETURN =
            BLOCKS.register("collector_void_return", () -> new CollectorVoidReturnBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE)
                            .noCollision().noOcclusion().strength(-1.0F, 3600000.0F)
                            .lightLevel(state -> 15)));

    public static final RegistryEntry<Block, CollectorMemoryCasingBlock> COLLECTOR_MEMORY_CASING =
            BLOCKS.register("collector_memory_casing", () -> new CollectorMemoryCasingBlock(
                    BlockBehaviour.Properties.of().noOcclusion().isViewBlocking((s,l,p)->false).isSuffocating((s,l,p)->false).mapColor(MapColor.COLOR_PURPLE)
                            .strength(5.0F, 1200.0F).requiresCorrectToolForDrops()
                            .sound(SoundType.METAL)));
    public static final RegistryEntry<Item, BlockItem> COLLECTOR_MEMORY_CASING_ITEM =
            ITEMS.register("collector_memory_casing", () -> new BlockItem(COLLECTOR_MEMORY_CASING.get(),
                    new Item.Properties()));
    public static final RegistryEntry<Block, CollectorMemoryCoreBlock> COLLECTOR_MEMORY_CORE =
            BLOCKS.register("collector_memory_core", () -> new CollectorMemoryCoreBlock(
                    BlockBehaviour.Properties.of().noOcclusion().isViewBlocking((s,l,p)->false).isSuffocating((s,l,p)->false).mapColor(MapColor.COLOR_PURPLE)
                            .strength(6.0F, 1200.0F).requiresCorrectToolForDrops()
                            .sound(SoundType.AMETHYST).lightLevel(state -> 9)));
    public static final RegistryEntry<Item, CollectorMemoryCoreItem> COLLECTOR_MEMORY_CORE_ITEM =
            ITEMS.register("collector_memory_core", () -> new CollectorMemoryCoreItem(COLLECTOR_MEMORY_CORE.get(),
                    new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryEntry<BlockEntityType<?>, BlockEntityType<CollectorMemoryCoreBlockEntity>> COLLECTOR_MEMORY_CORE_BE =
            BLOCK_ENTITIES.register("collector_memory_core", () -> new BlockEntityType<>(CollectorMemoryCoreBlockEntity::new, java.util.Set.of(COLLECTOR_MEMORY_CORE.get())));
    public static final RegistryEntry<MenuType<?>, MenuType<CollectorMemoryMenu>> COLLECTOR_MEMORY_MENU =
            MENUS.register("collector_memory", () -> new MenuType<>(CollectorMemoryMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final RegistryEntry<MenuType<?>, MenuType<CollectorSmelterMenu>> COLLECTOR_SMELTER_MENU =
            MENUS.register("collector_smelter", () -> new MenuType<>(CollectorSmelterMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final RegistryEntry<CreativeModeTab, CreativeModeTab> COSMETIC_TAB =
            CREATIVE_TABS.register("mdk_cosmetic", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.mdkcosmetic.mdk_cosmetic"))
                    .withTabsBefore(CreativeModeTabs.COMBAT)
                    .icon(() -> new ItemStack(ESSENCE_WORKTABLE_ITEM.get()))
                    .displayItems((parameters, output) -> {
                        // 3. Collector equipment
                        output.accept(COLLECTOR_HELMET.get());
                        output.accept(COLLECTOR_CHESTPLATE.get());
                        output.accept(COLLECTOR_LEGGINGS.get());
                        output.accept(COLLECTOR_BOOTS.get());
                        output.accept(SHARD_GUARD_HELMET.get());
                        output.accept(SHARD_GUARD_CHESTPLATE.get());
                        output.accept(SHARD_GUARD_LEGGINGS.get());
                        output.accept(SHARD_GUARD_BOOTS.get());
                        output.accept(CinderRegistry.HELMET.get());output.accept(CinderRegistry.CHEST.get());output.accept(CinderRegistry.LEGS.get());output.accept(CinderRegistry.BOOTS.get());
                        output.accept(ARCHON_HELMET.get());output.accept(ARCHON_CHESTPLATE.get());output.accept(ARCHON_LEGGINGS.get());output.accept(ARCHON_BOOTS.get());
                        output.accept(GREED_ORB.get());
                        output.accept(PRODUCTIVITY_ORB.get());
                        for (int tier = 1; tier <= 4; tier++) output.accept(CollectorSwordProgress.create(tier));
                        output.accept(COLLECTOR_PICKAXE.get());
                        // Enchanted book.
                        parameters.holders().lookup(Registries.ENCHANTMENT).ifPresent(registry ->
                                registry.get(ResourceKey.create(Registries.ENCHANTMENT,
                                        ResourceLocation.fromNamespaceAndPath(MOD_ID, "collector")))
                                        .ifPresent(holder -> output.accept(
                                                com.mdk.cosmetic.platform.EnchantedBooks.createForEnchantment(
                                                        new EnchantmentInstance(holder, 1)))));

                        // 1. Decorative worktables
                        output.accept(ESSENCE_WORKTABLE_ITEM.get());

                        // 2. Flat materials and processed resources
                        output.accept(POWER_ESSENCE.get());
                        // Legacy concentrate remains registered to preserve old saves, but is no longer produced.
                        output.accept(CHARGED_POWER_ESSENCE.get());
                        for (int tier=1;tier<=4;tier++) output.accept(RunicProgression.rune(tier));
                        output.accept(PURIFIED_COLLECTOR_COIN.get());
                        output.accept(COLLECTOR_SOUL.get());
                        output.accept(COLLECTOR_MEMORY.get());
                        output.accept(COLLECTOR_BACKPACK_LINK_KEY.get());
                        output.accept(COLLECTOR_SOUL_SPAWN_EGG.get());
                        output.accept(COLLECTOR_HEART_SPAWN_EGG.get());
                        output.accept(UNO_SPAWN_EGG.get());
                        output.accept(com.mdk.cosmetic.city.CityRegistry.GUARD_EGG.get());
                        output.accept(com.mdk.cosmetic.city.CityRegistry.BOSS_EGG.get());
                        com.mdk.cosmetic.progression.EncounterActors.addCreativeItems(output);
                        output.accept(com.mdk.cosmetic.progression.VoidIslands.TRADER_EGG.get());
                        output.accept(com.mdk.cosmetic.endcity.EndCityRegistry.CITIZEN_EGG.get());
                        output.accept(COLLECTOR_CASING_ITEM.get());
                        output.accept(COLLECTOR_SOUL_STORAGE_ITEM.get());
                        output.accept(COLLECTOR_LINK_ITEM.get());
                        output.accept(COLLECTOR_MEMORY_CASING_ITEM.get());
                        output.accept(COLLECTOR_METEOR_BLOCK_ITEM.get());
                        output.accept(COLLECTOR_AUTOCRAFT_SPIRE_ITEM.get());
                        output.accept(COLLECTOR_MEMORY_CORE_ITEM.get());
                        output.accept(CollectorAutomationRegistry.RECYCLER.get());output.accept(CollectorAutomationRegistry.IMPORT.get());output.accept(CollectorAutomationRegistry.EXPORT.get());
                        output.accept(CollectorSpawnerRegistry.ITEM.get());
                        output.accept(CollectorSacrificialFrame.ITEM.get());
                        CollectorEssenceIndustry.creativeMachines(output::accept);
                        CollectorGeology.creativeMachines(output::accept);
                        output.accept(CollectorWeaponPedestal.ITEM.get());
                        output.accept(CollectorFarm.CASING_ITEM.get());
                        output.accept(CollectorFarm.CROP_ITEM.get());
                        output.accept(CollectorFarm.TREE_ITEM.get());
                        output.accept(CollectorMonitorRegistry.ITEM.get());
                        output.accept(CollectorShip.CONTROL_ITEM.get());
                        output.accept(CollectorShip.HELM_ITEM.get());
                        output.accept(CollectorShipLadder.ITEM.get());
                        output.accept(CollectorShipCannon.ITEM.get());
                        output.accept(CollectorShipHarpoon.ITEM.get());
                        output.accept(CollectorShipView.ITEM.get());
                        output.accept(CollectorDevices.X.get());output.accept(CollectorDevices.Y.get());output.accept(CollectorDevices.Z.get());output.accept(CollectorDevices.STABLE.get());
                        output.accept(COLLECTOR_BACKPACK_BASIC.get());
                        output.accept(COLLECTOR_BACKPACK_REINFORCED.get());
                        // Legacy filter remains registered for save compatibility, not offered to new players.
                        output.accept(COLLECTOR_BACKPACK_CRAFTING.get());
                        output.accept(COLLECTOR_BACKPACK_FURNACE.get());
                        output.accept(COLLECTOR_BACKPACK_MAGNET.get());
                        output.accept(COLLECTOR_BACKPACK_TOTEM.get());
                        output.accept(COLLECTOR_BACKPACK_DEATH_VAULT.get());

                        CollectorGeology.creativeMinerals(output::accept);
                        CollectorEssenceIndustry.creativeElements(output::accept);
                        CollectorBotany.addFlowers(output::accept);
                        CollectorEssenceIndustry.creativeBuckets(output::accept);
                        CollectorBotany.addWoods(output::accept);
                        output.accept(COLLECTOR_ORE_STONE_ITEM.get());
                        output.accept(COLLECTOR_ORE_DEEPSLATE_ITEM.get());
                        output.accept(COLLECTOR_ORE_NETHERRACK_ITEM.get());
                        output.accept(COLLECTOR_ORE_END_STONE_ITEM.get());
                        CollectorGeology.creativeOres(output::accept);
                    })
                    .build());

    public static final RegistryEntry<CreativeModeTab, CreativeModeTab> MYSTERY_BLOCKS_TAB =
            CREATIVE_TABS.register("mdk_mystery_blocks", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.mdkcosmetic.mdk_mystery_blocks"))
                    .withTabsBefore(CreativeModeTabs.COMBAT)
                    .icon(() -> new ItemStack(MysteryBlocks.whiteBlockItem()))
                    .displayItems((parameters, output) ->
                            MysteryBlocks.CREATIVE_ITEMS.forEach(item -> output.accept(item.get())))
                    .build());

    private static void registerEggDispensers() {
        var behaviors = net.minecraft.world.level.block.DispenserBlock.DISPENSER_REGISTRY;
        var spawn = behaviors.get(net.minecraft.world.item.Items.PIG_SPAWN_EGG);
        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (item instanceof SpawnEggItem && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(MOD_ID)) {
                behaviors.putIfAbsent(item, spawn);
            }
        }
    }

    public MDKCosmetic(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext context) {
        BusGroup modBus = context.getModBusGroup();
        com.mdk.cosmetic.platform.ForgeChestLootModifier.register(modBus);
        com.mdk.cosmetic.platform.ForgeInventory.register();
        net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.BUS.addListener(MultitoolExcavation::begin);
        net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent.getBus(modBus).addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent event) -> event.enqueueWork(
                () -> {
                    com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).post(new com.mdk.cosmetic.platform.ForgePayloads.Registration());
                    com.mdk.cosmetic.platform.ForgeInventory.RegisterCapabilitiesEvent.getBus(modBus).post(new com.mdk.cosmetic.platform.ForgeInventory.RegisterCapabilitiesEvent());
                    registerEggDispensers();
                }));
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            new com.mdk.cosmetic.client.CollectorClient(modBus);
        }
        com.mdk.cosmetic.city.CityRegistry.register(modBus);
        com.mdk.cosmetic.progression.NetherLabyrinthWorldgen.register(modBus);
        com.mdk.cosmetic.endcity.EndCityRegistry.register(modBus);
        com.mdk.cosmetic.progression.EncounterActors.register(modBus);
        com.mdk.cosmetic.progression.VoidIslands.register(modBus);
        com.mdk.cosmetic.progression.ProgressionMist.register(modBus);
        com.mdk.cosmetic.progression.ProgressionMilestones.register();
        CinderRegistry.register(modBus);
        CollectorDevices.register(modBus);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(MultitoolGeology::register);
        CollectorAutomationRegistry.register(modBus);
        CollectorSpawnerRegistry.register(modBus);
        CollectorMonitorRegistry.register();
        MysteryBlocks.register(BLOCKS, ITEMS, BLOCK_ENTITIES);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(MysterySkins::register);
        CollectorShip.register(BLOCKS,ITEMS,BLOCK_ENTITIES);
        CollectorSacrificialFrame.register(BLOCKS, ITEMS, BLOCK_ENTITIES);
        CollectorBotany.register(modBus);
        CollectorEssenceIndustry.register(modBus);
        CollectorWeaponPedestal.register(modBus);
        CollectorGeology.register(modBus);
        CollectorFarm.register(modBus);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorShip::registerNetwork);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorDialoguePayload::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorMemoryQueryPayload::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorMemoryAccessPayload::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorRouletteActionPayload::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorMarket::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorAdmin::register);
        net.minecraftforge.event.RegisterCommandsEvent.BUS.addListener(CollectorAdminCommands::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorMonitor::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorAutocraft::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorRouletteStatePayload::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorBackpackQueryPayload::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorEquipmentActionPayload::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(CollectorEquipmentVisualPayload::register);
        com.mdk.cosmetic.eyes.EyeNetwork.register(modBus);
        CollectorStyleNetwork.register(modBus);
        CollectorHelpers.register(modBus);
        CollectorHelperEntities.register(modBus);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(ArchonRayPayload::register);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(modBus).addListener(UnoEncounterPayload::register);
        STRUCTURE_TYPES.register(modBus);
        STRUCTURE_PIECES.register(modBus);
        ENTITY_TYPES.register(modBus);
        net.minecraftforge.event.entity.EntityAttributeCreationEvent.getBus(modBus).addListener((EntityAttributeCreationEvent event) -> {
                event.put(COLLECTOR_SOUL_ENTITY.get(), CollectorSoulEntity.attributes().build());
                event.put(UNO_ENTITY.get(), UnoEntity.attributes().build());
                event.put(COLLECTOR_HEART_ENTITY.get(), CollectorHeartEntity.attributes().build());
                event.put(COLLECTOR_ECHO.get(), net.minecraft.world.entity.Mob.createMobAttributes().build());
        });
        
        MOB_EFFECTS.register(modBus);
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        ITEMS.addAlias(CollectorHelpers.id("purified_shard"),CollectorHelpers.id("power_essence"));
        ITEMS.register(modBus);
        CREATIVE_TABS.register(modBus);
        net.minecraftforge.event.entity.EntityJoinLevelEvent.BUS.addListener(CollectorProtection::onItemSpawn);
        com.mdk.cosmetic.platform.ForgeGameplayEvents.EntityInvulnerabilityCheckEvent.BUS.addListener(CollectorProtection::onInvulnerabilityCheck);
        net.minecraftforge.event.level.ExplosionEvent.Detonate.BUS.addListener(CollectorProtection::onExplosion);
        net.minecraftforge.event.level.BlockEvent.BreakEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.level.BlockEvent.BreakEvent>)CollectorMeteorBlock::onBreak);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(CollectorEquipmentEffects::onTick);
        net.minecraftforge.event.entity.living.LivingFallEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingFallEvent>)CollectorEquipmentEffects::onFall);
        net.minecraftforge.event.entity.player.PlayerEvent.Clone.BUS.addListener(CollectorEquipmentEffects::onClone);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.BUS.addListener(CollectorEquipmentEffects::onLogin);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent.BUS.addListener(CollectorEquipmentEffects::onRespawn);
        net.minecraftforge.event.entity.living.LivingDropsEvent.BUS.addListener(CollectorEquipmentEffects::onDrops);
        net.minecraftforge.event.entity.living.LivingDropsEvent.BUS.addListener(CollectorBossArmorDrops::onDrops);
        net.minecraftforge.event.entity.living.LivingDamageEvent.BUS.addListener(ShardGuardEffects::onHit);
        net.minecraftforge.event.entity.living.LivingKnockBackEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingKnockBackEvent>)ShardGuardEffects::onKnockback);
        net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract.BUS.addListener(ShardGuardWanderingTrades::onInteract);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(CollectorBackpackMagnet::onTick);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(CollectorBackpackFurnace::onTick);
        net.minecraftforge.event.entity.living.LivingDeathEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingDeathEvent>)CollectorBackpackTotem::onDeath);
        net.minecraftforge.event.entity.living.LivingDropsEvent.BUS.addListener(CollectorBackpackDeathVault::onDrops);
        com.mdk.cosmetic.platform.ForgeEntityTicks.EntityTickEvent.Post.BUS.addListener(CollectorHeartWorldEvents::onEntityTick);
        net.minecraftforge.event.entity.living.LivingDamageEvent.BUS.addListener(CollectorHeartWorldEvents::onHurt);
        net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock.BUS.addListener(net.minecraftforge.eventbus.api.listener.Priority.LOWEST,(java.util.function.Predicate<net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock>)CollectorMonitor::heart);
        net.minecraftforge.event.level.BlockEvent.BreakEvent.BUS.addListener(CollectorVoidAchievements::onBlockBreak);
        net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(CollectorSoulWorldEvents::onServerTick);
        com.mdk.cosmetic.platform.ForgeEntityTicks.EntityTickEvent.Post.BUS.addListener(UnoDragonEncounter::onEntityTick);
        net.minecraftforge.event.entity.living.LivingChangeTargetEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingChangeTargetEvent>)CollectorSoulWorldEvents::onWardenChangeTarget);
        com.mdk.cosmetic.platform.ForgeEntityTicks.EntityTickEvent.Post.BUS.addListener(CollectorSoulWorldEvents::onWardenTick);
        net.minecraftforge.event.entity.EntityJoinLevelEvent.BUS.addListener(CollectorArmorFear::onMobJoin);
        net.minecraftforge.event.entity.living.LivingDamageEvent.BUS.addListener(CollectorArmorFear::onHurt);
        net.minecraftforge.event.entity.living.LivingChangeTargetEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingChangeTargetEvent>)CollectorArmorFear::onTargetChange);
        com.mdk.cosmetic.platform.ForgeEntityTicks.EntityTickEvent.Post.BUS.addListener(CollectorArmorFear::onMobTick);
        // Per-player advancement counters, rare challenges and collection checks.
        net.minecraftforge.event.entity.player.PlayerEvent.ItemPickupEvent.BUS.addListener(CollectorAdvancementEvents::onPickup);
        net.minecraftforge.event.entity.living.LivingDeathEvent.BUS.addListener(CollectorAdvancementEvents::onKill);
        net.minecraftforge.event.entity.player.PlayerEvent.ItemCraftedEvent.BUS.addListener(CollectorAdvancementEvents::onCraft);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(CollectorAdvancementEvents::onTick);
        net.minecraftforge.event.entity.living.LivingDropsEvent.BUS.addListener(CollectorEssenceDrops::onDrops);
        net.minecraftforge.event.entity.living.LivingDropsEvent.BUS.addListener(net.minecraftforge.eventbus.api.listener.Priority.LOWEST, CollectorSacrificialFrameBlockEntity::collectDrops);
        net.minecraftforge.event.entity.living.LivingDropsEvent.BUS.addListener(UnoMemoryDrops::onDrops);
        net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract.BUS.addListener(CollectorWanderingTrader::onInteract);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(CollectorSwordWave::onPlayerTick);
        net.minecraftforge.event.entity.living.LivingDeathEvent.BUS.addListener(CollectorSwordProgress::onDeath);
        com.mdk.cosmetic.platform.ForgeGameplayEvents.ItemAttributeModifierEvent.BUS.addListener(CollectorWeaponUpgrades::onModifiers);
        net.minecraftforge.event.entity.living.LivingDamageEvent.BUS.addListener(CollectorWeaponUpgrades::onDamage);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(CollectorSwordAbilities::tick);
        net.minecraftforge.event.entity.living.LivingDamageEvent.BUS.addListener(CollectorSwordAbilities::onMeleeHit);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(CollectorSwordAbilities::logout);
        net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed.BUS.addListener(CollectorOres::onBreakSpeed);
        net.minecraftforge.event.level.BlockEvent.BreakEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.level.BlockEvent.BreakEvent>)CollectorOres::onBreak);
        com.mdk.cosmetic.platform.ForgeGameplayEvents.BlockDropsEvent.BUS.addListener(CollectorOres::onDrops);
        com.mdk.cosmetic.platform.ForgeGameplayEvents.BlockDropsEvent.BUS.addListener(CollectorBotany::wildSeedDrops);
    }

}
