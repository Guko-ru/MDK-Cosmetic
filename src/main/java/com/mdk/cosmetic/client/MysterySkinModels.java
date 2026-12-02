package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.MysteryBlocks;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.model.data.ModelData;

@EventBusSubscriber(modid=MDKCosmetic.MOD_ID,value=Dist.CLIENT)
public final class MysterySkinModels {
    private MysterySkinModels() {}

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.BlockTintSources event) {
        var tints = new java.util.ArrayList<net.minecraft.client.color.block.BlockTintSource>(16);
        for (int index = 0; index < 16; index++) {
            int layer = index;
            tints.add(new net.minecraft.client.color.block.BlockTintSource() {
                @Override public int color(BlockState state) { return -1; }
                @Override public int colorInWorld(BlockState state, BlockAndTintGetter world, BlockPos pos) {
                    if (!(world.getBlockEntity(pos) instanceof MysteryBlocks.Skin skin) || skin.face() == null
                            || MysteryBlocks.isMystery(skin.face())) return -1;
                    var mirrored = mirror(state, skin.face());
                    return Minecraft.getInstance().getBlockColors().getTintSource(mirrored, layer).colorInWorld(mirrored, world, pos);
                }
            });
        }
        event.register(tints, MysteryBlocks.CREATIVE_ITEMS.stream().map(h -> h.get().getBlock()).toArray(Block[]::new));
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        for(var holder:MysteryBlocks.CREATIVE_ITEMS) {
            var item=holder.get();
            var block=item.getBlock();
            for(var state:block.getStateDefinition().getPossibleStates()) {
                event.getBakingResult().blockStateModels().computeIfPresent(state,(key,original)->new FaceModel(state, original));
            }
            event.getBakingResult().itemStackModels().computeIfPresent(BuiltInRegistries.ITEM.getKey(item),
                    (key,original) -> (state, stack, resolver, view, level, owner, seed) -> {
                        var face = MysteryBlocks.skin(stack);
                        if (face != null && !MysteryBlocks.isMystery(face) && MysteryBlocks.compatible(face, MysteryBlocks.shape(block))) {
                            ItemStack replacement = new ItemStack(face);
                            if (!replacement.isEmpty()) {
                                resolver.appendItemLayers(state, replacement, view, level, owner, seed);
                                return;
                            }
                        }
                        original.update(state, stack, resolver, view, level, owner, seed);
                    });
        }
    }

    private static BlockState mirror(BlockState state,BlockAndTintGetter world, BlockPos pos) {
        Block face=world.getBlockEntity(pos) instanceof MysteryBlocks.Skin skin ? skin.face() : null;
        return face==null || state==null ? null : mirror(state,face);
    }

    private static BlockState mirror(BlockState state,Block face) {
        BlockState target=face.defaultBlockState();
        for(var property:state.getProperties())target=copy(state,target,property);
        if(state.hasProperty(BlockStateProperties.POWERED) && target.hasProperty(BlockStateProperties.POWER))
            target=target.setValue(BlockStateProperties.POWER,state.getValue(BlockStateProperties.POWERED) ? 15 : 0);
        return target;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from,BlockState to,Property<T> property) {
        return to.hasProperty(property) ? to.setValue(property,from.getValue(property)) : to;
    }

    private record FaceModel(BlockState state, BlockStateModel original) implements BlockStateModel {
        @Override public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
            original.collectParts(random, output);
        }

        @Override public void collectParts(BlockAndTintGetter world, BlockPos pos, BlockState block, RandomSource random, List<BlockStateModelPart> output) {
            var target = mirror(state, world, pos);
            if (target == null || MysteryBlocks.isMystery(target.getBlock())) original.collectParts(world, pos, block, random, output);
            else Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(target).collectParts(random, output);
        }

        @Override public int materialFlags() {
            // Camouflage can choose a translucent or animated external block at runtime.
            return original.materialFlags() | net.minecraft.client.resources.model.geometry.BakedQuad.FLAG_TRANSLUCENT
                    | net.minecraft.client.resources.model.geometry.BakedQuad.FLAG_ANIMATED;
        }

        @Override public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial() { return original.particleMaterial(); }
        @Override public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial(BlockAndTintGetter world, BlockPos pos, BlockState blockState) {
            var block = world.getBlockEntity(pos) instanceof MysteryBlocks.Skin skin ? skin.face() : null;
            return block == null || MysteryBlocks.isMystery(block) ? original.particleMaterial(world, pos, blockState)
                    : Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(block.defaultBlockState()).particleMaterial();
        }
    }
}
