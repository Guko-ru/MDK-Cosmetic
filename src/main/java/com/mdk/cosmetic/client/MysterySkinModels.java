package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.MysteryBlocks;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.model.data.ModelData;

@EventBusSubscriber(modid=MDKCosmetic.MOD_ID,value=Dist.CLIENT)
public final class MysterySkinModels {
    private MysterySkinModels() {}

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state,world,pos,tint)->{
            if(world==null || pos==null || !(world.getBlockEntity(pos) instanceof MysteryBlocks.Skin skin)
                    || skin.face()==null)return -1;
            return Minecraft.getInstance().getBlockColors().getColor(mirror(state,skin.face()),world,pos,tint);
        },MysteryBlocks.CREATIVE_ITEMS.stream().map(h -> h.get().getBlock()).toArray(Block[]::new));
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        for(var holder:MysteryBlocks.CREATIVE_ITEMS) {
            var item=holder.get();
            var block=item.getBlock();
            for(var state:block.getStateDefinition().getPossibleStates()) {
                event.getResults().blockStateModels().computeIfPresent(state,(key,original)->new FaceModel(state, original));
            }
            event.getResults().itemStackModels().computeIfPresent(BuiltInRegistries.ITEM.getKey(item),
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

    private static BlockState mirror(BlockState state,ModelData data) {
        Block face=data.get(MysteryBlocks.Skin.MODEL);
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
        @Override public void collectParts(RandomSource random, List<BlockModelPart> output) {
            original.collectParts(random, output);
        }

        @Override public void collectParts(RandomSource random, List<BlockModelPart> output, ModelData data, RenderType type) {
            var target = mirror(state, data);
            if (target == null || MysteryBlocks.isMystery(target.getBlock())) original.collectParts(random, output, data, type);
            else Minecraft.getInstance().getBlockRenderer().getBlockModel(target).collectParts(random, output, ModelData.EMPTY, type);
        }

        @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
            var target = mirror(state, data);
            return target == null || MysteryBlocks.isMystery(target.getBlock()) ? original.getRenderTypes(state, random, data)
                    : Minecraft.getInstance().getBlockRenderer().getBlockModel(target).getRenderTypes(target, random, ModelData.EMPTY);
        }

        @Override public net.minecraft.client.renderer.texture.TextureAtlasSprite particleIcon() { return original.particleIcon(); }
        @Override public net.minecraft.client.renderer.texture.TextureAtlasSprite particleIcon(ModelData data) {
            var block = data.get(MysteryBlocks.Skin.MODEL);
            return block == null || MysteryBlocks.isMystery(block) ? original.particleIcon(data)
                    : Minecraft.getInstance().getBlockRenderer().getBlockModel(block.defaultBlockState()).particleIcon();
        }
    }
}
