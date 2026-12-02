package com.mdk.cosmetic;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;

/** The same descriptions feed JEI and the reference guide. */
public final class CollectorMechanismInfo {
    private static final String PREFIX = "jei.mdkcosmetic.guide.";

    private CollectorMechanismInfo() {}

    public static Map<Item, List<Component>> entries() {
        Map<Item, List<Component>> cards = new LinkedHashMap<>();
        add(cards, MDKCosmetic.COLLECTOR_CASING_ITEM.get(), "source.crafting", "memory.small_layout", "risk.soul");
        add(cards, MDKCosmetic.COLLECTOR_SOUL_STORAGE_ITEM.get(), "source.crafting", "memory.soul", "risk.soul");
        add(cards, MDKCosmetic.COLLECTOR_LINK_ITEM.get(), "source.crafting", "memory.small_layout", "memory.link", "memory.stabilize", "risk.soul");
        add(cards, MDKCosmetic.COLLECTOR_MEMORY_CORE_ITEM.get(), "source.crafting", "memory.large_layout", "memory.core", "memory.control");
        add(cards, MDKCosmetic.COLLECTOR_MEMORY_CASING_ITEM.get(), "source.crafting", "memory.large_layout", "memory.ports");
        add(cards, MDKCosmetic.COLLECTOR_METEOR_BLOCK_ITEM.get(), "source.meteorite_craft", "source.meteorite", "memory.meteor_layout",
                "memory.meteor_assembly", "memory.void");
        add(cards, MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE_ITEM.get(), "source.crafting", "spire.placement", "spire.automation");

        add(cards, MDKCosmetic.ESSENCE_WORKTABLE_ITEM.get(), "source.crafting", "exchange.use", "exchange.fuel");
        add(cards, CollectorAutomationRegistry.RECYCLER_ITEM.get(), "source.crafting", "recycler.use", "recycler.fuel");
        add(cards, CollectorAutomationRegistry.IMPORT.get(), "source.meteor", "bus.import", "bus.placement", "bus.filters", "bus.loaded");
        add(cards, CollectorAutomationRegistry.EXPORT.get(), "source.meteor", "bus.export", "bus.placement", "bus.filters", "bus.loaded");
        for (var block : List.of(CollectorDevices.X.get(),CollectorDevices.Y.get(),CollectorDevices.Z.get()))
            add(cards,block,"wayfinder.place","wayfinder.axis");
        add(cards,CollectorDevices.STABLE.get(),"source.meteor","wayfinder.place","wayfinder.stable");

        add(cards, CollectorMonitorRegistry.ITEM.get(), "source.meteor", "monitor.placement", "monitor.binding", "monitor.editor");

        add(cards, CollectorSpawnerRegistry.ITEM.get(), "source.crafting", "spawner.unlock", "spawner.upgrades",
                "spawner.preserve", "risk.spawner");
        add(cards, Blocks.SPAWNER, "spawner.vanilla");
        add(cards, CollectorWeaponPedestal.ITEM.get(), "source.meteor", "pedestal.place", "pedestal.train",
                "pedestal.tiers", "pedestal.effects", "pedestal.cost", "pedestal.dual", "pedestal.wheel");
        add(cards, MDKCosmetic.COLLECTOR_SWORD.get(), "pedestal.tiers", "pedestal.echo", "pedestal.push",
                "pedestal.storm", "pedestal.waves", "pedestal.wheel");
        add(cards, MDKCosmetic.COLLECTOR_PICKAXE.get(), "pedestal.mining", "pedestal.scan", "pedestal.calibration");
        for (int tier = 1; tier <= 4; tier++) {
            add(cards,RunicProgression.rune(tier),"pedestal.rune"+tier,"pedestal.tiers");
            for (var slot : List.of(net.minecraft.world.entity.EquipmentSlot.HEAD,net.minecraft.world.entity.EquipmentSlot.CHEST,
                    net.minecraft.world.entity.EquipmentSlot.LEGS,net.minecraft.world.entity.EquipmentSlot.FEET)) {
                var armor=CollectorArmorTiers.piece(tier,slot);
                var lines=new java.util.ArrayList<Component>();
                lines.add(Component.translatable(PREFIX+"pedestal.train"));
                for(var skill:PedestalSkills.branches(new net.minecraft.world.item.ItemStack(armor)))
                    lines.add(Component.translatable(PREFIX+"pedestal.ability_line",skill.minTier(),skill.title(),Component.translatable("skill.mdkcosmetic."+skill.key()+".tip")));
                cards.put(armor,List.copyOf(lines));
            }
        }
        add(cards, CollectorSacrificialFrame.ITEM.get(), "source.meteor", "sacrifice.layout", "sacrifice.binding",
                "sacrifice.loot", "risk.sacrifice");

        add(cards, CollectorShip.CONTROL_ITEM.get(), "source.meteor", "ship.control", "ship.fuel", "ship.dock", "risk.ship");
        add(cards, CollectorShip.HELM_ITEM.get(), "source.meteor", "ship.helm", "ship.mechanisms", "risk.helm");
        add(cards, CollectorShipLadder.ITEM.get(), "source.meteor", "ship.ladder", "ship.repair", "risk.ladder");
        add(cards, CollectorShipCannon.ITEM.get(), "source.meteor", "ship.cannon", "ship.manual", "ship.salvo", "ship.repair", "risk.cannon");
        add(cards, CollectorShipHarpoon.ITEM.get(), "source.meteor", "ship.harpoon", "ship.manual", "ship.repair", "risk.harpoon");
        add(cards, CollectorShipView.ITEM.get(), "source.meteor", "ship.view", "ship.repair");

        add(cards, CollectorEssenceIndustry.EXTRACTOR_ITEM.get(), "source.crafting", "industry.layout", "industry.work", "industry.binding");
        add(cards, CollectorEssenceIndustry.PLANT_PRESS_ITEM.get(), "source.crafting", "press.plant", "press.output", "press.power");
        add(cards, CollectorEssenceIndustry.PLANT_PRESS_CASING_ITEM.get(), "source.crafting", "press.plant");
        add(cards, CollectorEssenceIndustry.WOOD_PRESS_ITEM.get(), "source.crafting", "press.wood", "press.output", "press.power");
        add(cards, CollectorEssenceIndustry.WOOD_PRESS_CASING_ITEM.get(), "source.crafting", "press.wood");
        add(cards, CollectorEssenceIndustry.CASING_ITEM.get(), "source.crafting", "industry.layout");
        add(cards, CollectorEssenceIndustry.TANK_ITEM.get(), "source.crafting", "tank.layout", "tank.use", "tank.sealed");
        add(cards, CollectorEssenceIndustry.PIPE_ITEM.get(), "source.pipe", "industry.pipes");
        add(cards, CollectorEssenceIndustry.VESSEL.get(), "tank.sealed", "tank.vessel");
        add(cards, CollectorFarm.CROP_ITEM.get(), "source.crafting", "farm.layout", "farm.crops", "farm.binding");
        add(cards, CollectorFarm.TREE_ITEM.get(), "source.crafting", "farm.layout", "farm.trees", "farm.binding", "risk.trees");
        add(cards, CollectorFarm.CASING_ITEM.get(), "source.crafting", "farm.layout");

        for (var holder : MysteryBlocks.CREATIVE_ITEMS) {
            var item = holder.get();
            int shape = MysteryBlocks.shape(item.getBlock());
            String source = switch (shape) {
                case 0 -> item == MysteryBlocks.whiteBlockItem() ? "source.mystery_white" : "source.mystery_dyed";
                case 4 -> "source.mystery_fence";
                case 5 -> "source.mystery_carpet";
                default -> "source.mystery_shape";
            };
            add(cards, item, source, "ship.mystery_skin", "ship.mystery_glue", "risk.glue");
        }
        return Collections.unmodifiableMap(cards);
    }

    private static void add(Map<Item, List<Component>> cards, ItemLike item, String... keys) {
        cards.put(item.asItem(), Arrays.stream(keys).<Component>map(key -> {
            var line = Component.translatable(PREFIX + key);
            return key.startsWith("risk.") ? line.withStyle(ChatFormatting.GOLD) : line;
        }).toList());
    }
}
