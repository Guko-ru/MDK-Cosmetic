package com.mdk.cosmetic;



import net.minecraft.core.Holder;

import net.minecraft.core.registries.Registries;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.entity.Entity;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Item;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.item.ToolMaterial;

import net.minecraft.world.item.enchantment.Enchantment;

import net.minecraft.world.item.enchantment.EnchantmentHelper;

import net.minecraft.world.level.Level;

import net.minecraft.network.chat.Component;

import net.minecraft.world.item.TooltipFlag;

import java.util.List;



/** Collector's enchantment is intrinsic and restored if the sword is disenchanted. */

public final class CollectorSwordItem extends Item {

    public CollectorSwordItem(ToolMaterial tier, Properties properties) {super(properties.sword(tier, 3, -2.4F));}

    // Each blade has its own animated inlay. A second purple foil pass would tint every tier.

    @Override public boolean isFoil(ItemStack stack) {return false;}

    @Override public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {

        super.inventoryTick(stack, level, entity, slot);

        if (level.isClientSide() || !(entity instanceof Player)) return;

        PedestalSkills.initializeSword(stack);

        Holder<Enchantment> collector=level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)

                .getOrThrow(CollectorEssenceDrops.COLLECTOR);

        if (EnchantmentHelper.getItemEnchantmentLevel(collector,stack)==0) stack.enchant(collector,1);

        if (entity instanceof ServerPlayer player) CollectorSwordProgress.remember(player, stack);

    }

    @Override public Component getName(ItemStack stack) {

        return Component.translatable("item.mdkcosmetic.collector_sword_tier", super.getName(stack), CollectorSwordProgress.tier(stack))

                .withStyle(switch (CollectorSwordProgress.tier(stack)) {

                    case 1 -> net.minecraft.ChatFormatting.AQUA;

                    case 3 -> net.minecraft.ChatFormatting.GOLD;

                    case 4 -> net.minecraft.ChatFormatting.DARK_GRAY;

                    default -> net.minecraft.ChatFormatting.LIGHT_PURPLE;

                });

    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<Component> lines, TooltipFlag flag) {

        int tier = CollectorSwordProgress.tier(stack);

        lines.accept(Component.translatable(tier == 4 ? "item.mdkcosmetic.collector_sword_max" : "item.mdkcosmetic.collector_sword_kills",

                CollectorSwordProgress.kills(stack), CollectorSwordProgress.goal(tier)).withStyle(net.minecraft.ChatFormatting.GRAY));

        lines.accept(Component.translatable("pedestal.mdkcosmetic.sword_tip",

                Component.keybind("key.mdkcosmetic.sword_wheel")).withStyle(net.minecraft.ChatFormatting.AQUA));

    }



}

