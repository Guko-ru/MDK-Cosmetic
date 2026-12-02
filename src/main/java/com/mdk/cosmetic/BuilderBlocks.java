package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

public final class BuilderBlocks {
    private BuilderBlocks() {}

    public static BlockState parse(HolderLookup<Block> registry, String id) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var state = BlockStateParser.parseForBlock(registry,id,false).blockState();
        if(state.getBlock() instanceof AbstractFurnaceBlock && state.hasProperty(BlockStateProperties.LIT))
            state=state.setValue(BlockStateProperties.LIT,false);
        if(state.getBlock() instanceof BarrelBlock)state=state.setValue(BarrelBlock.OPEN,false);
        if(state.getBlock() instanceof JukeboxBlock)state=state.setValue(JukeboxBlock.HAS_RECORD,false);
        if(state.hasProperty(BlockStateProperties.OCCUPIED))state=state.setValue(BlockStateProperties.OCCUPIED,false);
        return state;
    }

    public static boolean allowed(BlockState state) {
        if(state.isAir() || !state.getFluidState().isEmpty())return false;
        var block=state.getBlock();
        if(!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft"))
            return !(block instanceof EntityBlock) && block.asItem() instanceof BlockItem
                    && !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !state.hasProperty(BlockStateProperties.BED_PART)
                    && (!state.hasProperty(BlockStateProperties.SLAB_TYPE) || state.getValue(BlockStateProperties.SLAB_TYPE)!=SlabType.DOUBLE);
        if(state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !(block instanceof DoorBlock || block instanceof DoublePlantBlock))return false;
        if(!(block.asItem() instanceof BlockItem) && !(block instanceof FlowerPotBlock || state.is(Blocks.DIRT_PATH)))return false;
        return !(block instanceof EntityBlock) || block instanceof ChestBlock && !state.is(Blocks.TRAPPED_CHEST)
                || block instanceof BarrelBlock || block instanceof AbstractFurnaceBlock || block instanceof DecoratedPotBlock
                || block instanceof SignBlock || block instanceof AbstractBannerBlock || block instanceof BedBlock || block instanceof JukeboxBlock;
    }

    public static List<ItemStack> materials(BlockState state) {
        var block=state.getBlock();
        if(block instanceof FlowerPotBlock pot && !state.is(Blocks.FLOWER_POT))
            return List.of(new ItemStack(Blocks.FLOWER_POT),new ItemStack(pot.getPotted()));
        if(state.is(Blocks.DIRT_PATH))return List.of(new ItemStack(Blocks.DIRT));
        int count=1;
        if(state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE)==SlabType.DOUBLE)count=2;
        if(state.is(Blocks.SEA_PICKLE))count=state.getValue(BlockStateProperties.PICKLES);
        if(block instanceof CandleBlock)count=state.getValue(BlockStateProperties.CANDLES);
        if(state.is(Blocks.SNOW))count=state.getValue(BlockStateProperties.LAYERS);
        return List.of(new ItemStack(block, count));
    }

    public static boolean isSecondary(BlockState state) {
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER
                || state.hasProperty(BlockStateProperties.BED_PART) && state.getValue(BlockStateProperties.BED_PART)==BedPart.HEAD;
    }

    static BlockPos otherHalf(BlockPos pos,BlockState state) {
        if(state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF))return isSecondary(state)?pos.below():pos.above();
        if(state.hasProperty(BlockStateProperties.BED_PART))return pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING),isSecondary(state)?-1:1);
        return null;
    }

    static boolean matchingHalf(BlockState first,BlockState second) {
        if(first.getBlock()!=second.getBlock() || isSecondary(first)==isSecondary(second))return false;
        if(first.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                && first.getValue(BlockStateProperties.HORIZONTAL_FACING)!=second.getValue(BlockStateProperties.HORIZONTAL_FACING))return false;
        return !(first.getBlock() instanceof DoorBlock) || first.getValue(BlockStateProperties.DOOR_HINGE)==second.getValue(BlockStateProperties.DOOR_HINGE);
    }

    public static String olderEquivalent(String raw,HolderLookup<Block> registry) {
        int bracket=raw.indexOf('[');
        String id=bracket<0?raw:raw.substring(0,bracket);
        var name=ResourceLocation.tryParse(id);
        if(name==null || !name.getNamespace().equals("minecraft")
                || registry.get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK,name)).isPresent())return raw;
        String path=name.getPath();
        String properties=bracket<0?"":raw.substring(bracket);
        if(path.endsWith("copper_chest"))return "minecraft:chest"+properties;
        if(path.endsWith("_shelf")) {
            String wood=path.substring(0,path.length()-6);
            if(wood.equals("pale_oak"))wood="birch";
            var facing=java.util.regex.Pattern.compile("facing=(north|south|east|west)").matcher(properties);
            return "minecraft:"+wood+"_stairs[facing="+(facing.find()?facing.group(1):"north")+",half=bottom,shape=straight,waterlogged=false]";
        }
        if(path.startsWith("pale_oak_") || path.startsWith("stripped_pale_oak_"))return raw.replace("pale_oak_","birch_");
        return raw;
    }
}
