package com.mdk.cosmetic;

import net.minecraft.world.entity.EntityTypes;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

public final class CollectorSpawnerCatalog {
    public record Entry(Identifier id, EntityType<?> type, SpawnEggItem icon, Item drop) {
        public Item currency() {
            return type == EntityTypes.WARDEN ? MDKCosmetic.PURIFIED_COLLECTOR_COIN.get() : MDKCosmetic.CHARGED_POWER_ESSENCE.get();
        }
        public int price() {
            if (type == EntityTypes.WARDEN) return 1;
            if (type == EntityTypes.WITHER_SKELETON) return 32;
            return type == EntityTypes.SHULKER || drop == null ? 15 : 10;
        }
        public int offeringCount() {
            return drop == null ? 0 : drop.getDefaultMaxStackSize();
        }
    }
    public record Price(int shards, int coins) {
        public Item currency() { return coins > 0 ? MDKCosmetic.CHARGED_POWER_ESSENCE.get() : MDKCosmetic.POWER_ESSENCE.get(); }
        public int amount() { return coins > 0 ? coins : shards; }
    }
    public static final int[] SECONDS = {30, 25, 20, 15, 10, 7, 5};
    public static final String[] UPGRADES = {"count", "speed", "radius", "ai", "silent", "loader", "light"};
    private CollectorSpawnerCatalog() {}

    public static List<Entry> entries() { return Entries.ALL; }

    public static int max(int upgrade) {
        return switch (upgrade) { case 0 -> 8; case 1 -> SECONDS.length - 1; case 2 -> 2; default -> 1; };
    }

    public static Price price(int upgrade, int bought) {
        if (upgrade == 2) return new Price(2, 0);
        if (upgrade == 3) return new Price(0, 1);
        if (upgrade == 4) return new Price(16, 0);
        if (upgrade == 5) return new Price(0, 2);
        if (upgrade == 6) return new Price(32, 0);
        int cost = 12;
        for (int i = 0; i < bought; i++) cost += (cost + 1) / 2;
        return cost <= 64 ? new Price(cost, 0) : new Price(0, (cost + 63) / 64);
    }

    private static final class Entries {
        private static final List<Entry> ALL = build();
        private static List<Entry> build() {
            var result = new TreeMap<Identifier, Entry>();
            for (var item : BuiltInRegistries.ITEM) {
                if (!(item instanceof SpawnEggItem egg)) continue;
                var type = egg.getType(egg.getDefaultInstance());
                var id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                if (!id.getNamespace().equals("minecraft") || type == EntityTypes.ENDER_DRAGON || type == EntityTypes.WITHER) continue;
                var drop = drop(id.getPath());
                result.put(id, new Entry(id, type, egg, drop));
            }
            return List.copyOf(result.values());
        }

        private static Item drop(String mob) {
            return switch (mob) {
                case "zombie", "husk", "drowned", "zombie_villager", "zombified_piglin", "zoglin" -> Items.ROTTEN_FLESH;
                case "skeleton", "stray", "bogged", "skeleton_horse", "wither_skeleton" -> Items.BONE;
                case "spider", "cave_spider", "strider", "cat" -> Items.STRING;
                case "creeper", "ghast", "witch" -> mob.equals("ghast") ? Items.GHAST_TEAR : Items.GUNPOWDER;
                case "slime" -> Items.SLIME_BALL;
                case "magma_cube" -> Items.MAGMA_CREAM;
                case "enderman" -> Items.ENDER_PEARL;
                case "blaze" -> Items.BLAZE_ROD;
                case "breeze" -> Items.BREEZE_ROD;
                case "shulker" -> Items.SHULKER_SHELL;
                case "phantom" -> Items.PHANTOM_MEMBRANE;
                case "cow", "mooshroom", "horse", "donkey", "mule", "llama", "trader_llama" -> Items.LEATHER;
                case "pig", "hoglin" -> Items.PORKCHOP;
                case "chicken", "parrot" -> Items.FEATHER;
                case "sheep" -> net.minecraft.world.level.block.Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE).asItem();
                case "rabbit" -> Items.RABBIT_HIDE;
                case "squid" -> Items.INK_SAC;
                case "glow_squid" -> Items.GLOW_INK_SAC;
                case "cod", "dolphin", "polar_bear" -> Items.COD;
                case "salmon" -> Items.SALMON;
                case "tropical_fish" -> Items.TROPICAL_FISH;
                case "pufferfish" -> Items.PUFFERFISH;
                case "guardian", "elder_guardian" -> Items.PRISMARINE_SHARD;
                case "evoker" -> Items.TOTEM_OF_UNDYING;
                case "pillager" -> Items.CROSSBOW;
                case "illusioner", "giant", "zombie_horse" -> null;
                case "silverfish", "endermite", "vex" -> null;
                case "ravager" -> Items.SADDLE;
                case "vindicator" -> Items.EMERALD;
                case "snow_golem" -> Items.SNOWBALL;
                case "iron_golem" -> Items.IRON_INGOT;
                case "turtle" -> Items.SEAGRASS;
                default -> null;
            };
        }
    }
}
