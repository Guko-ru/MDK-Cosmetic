package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;




/** Evaluates the installed ore's own block loot table. No temporary block is placed in the world. */

public final class OreCrushing {

    public static final TagKey<Block> EXTRA_ORES = TagKey.create(Registries.BLOCK,

            Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "crusher_ores"));



    private OreCrushing() {}



    private static boolean oreTag(Identifier id) {

        return (id.getNamespace().equals("c") || id.getNamespace().equals("forge"))

                && (id.getPath().equals("ores") || id.getPath().startsWith("ores/"));

    }



    public static boolean accepts(ItemStack stack) {

        if (!(stack.getItem() instanceof BlockItem item) || item.getBlock() instanceof EntityBlock

                || !stack.getComponentsPatch().isEmpty()) return false;

        var state = item.getBlock().defaultBlockState();

        return state.is(EXTRA_ORES) || state.typeHolder().tags().anyMatch(tag -> oreTag(tag.location()))

                || stack.typeHolder().tags().anyMatch(tag -> oreTag(tag.location()));

    }



    public static List<ItemStack> crush(ServerLevel world, BlockPos pos, ItemStack input) {

        if (!accepts(input)) return List.of();

        var block = ((BlockItem) input.getItem()).getBlock();

        var state = block.defaultBlockState();

        boolean collector = BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(MDKCosmetic.MOD_ID);

        var tool = new ItemStack(collector ? MDKCosmetic.COLLECTOR_PICKAXE.get() : Items.NETHERITE_PICKAXE);

        if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) {

            // Unsupported harvest levels keep the original ore intact.

            return List.of(input.copyWithCount(1));

        }

        tool.enchant(world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), 3);

        var products = new ArrayList<ItemStack>();

        boolean selfDrop = false;

        for (var drop : Block.getDrops(state, world, pos, null, null, tool)) {

            if (drop.isEmpty()) continue;

            if (drop.is(input.getItem())) selfDrop = true;

            else products.add(drop);

        }

        // A self-dropping ore can never be circulated for extra blocks or bonus products.

        if (products.isEmpty() && selfDrop) products.add(input.copyWithCount(1));

        return products;

    }

}

