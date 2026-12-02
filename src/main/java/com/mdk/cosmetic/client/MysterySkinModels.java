package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.MysteryBlocks;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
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

        @Override public Object createGeometryKey(net.minecraft.world.level.BlockAndTintGetter view, net.minecraft.core.BlockPos pos, BlockState state, RandomSource random) {
            var target = target(view, pos);
            return target == null ? original.createGeometryKey(view, pos, state, random) : target;
        }

        @Override public void collectParts(net.minecraft.world.level.BlockAndTintGetter view, net.minecraft.core.BlockPos pos, BlockState state, RandomSource random, List<BlockModelPart> output) {
            var target = target(view, pos);
            if (target == null) {
                original.collectParts(view, pos, state, random, output);
                return;
            }
            for (var part : Minecraft.getInstance().getBlockRenderer().getBlockModel(target).collectParts(view, pos, target, random)) {
                output.add(new BlockModelPart() {
                    @Override public List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(Direction face) { return part.getQuads(face); }
                    @Override public boolean useAmbientOcclusion() { return part.useAmbientOcclusion(); }
                    @Override public net.minecraft.client.renderer.texture.TextureAtlasSprite particleIcon() { return part.particleIcon(); }
                    @Override public ChunkSectionLayer getRenderType(BlockState ignored) { return part.getRenderType(target); }
                });
            }
        }

        @Override public net.minecraft.client.renderer.texture.TextureAtlasSprite particleIcon() { return original.particleIcon(); }

        @Override public net.minecraft.client.renderer.texture.TextureAtlasSprite particleIcon(net.minecraft.world.level.BlockAndTintGetter view, net.minecraft.core.BlockPos pos, BlockState state) {
            var target = target(view, pos);
            return target == null ? original.particleIcon(view, pos, state)
                    : Minecraft.getInstance().getBlockRenderer().getBlockModel(target).particleIcon(view, pos, target);
        }

        private BlockState target(net.minecraft.world.level.BlockAndTintGetter level, net.minecraft.core.BlockPos pos) {
            if (!(level.getBlockEntity(pos) instanceof MysteryBlocks.Skin skin) || skin.face() == null || MysteryBlocks.isMystery(skin.face())) return null;
            return mirror(state, skin.face());
        }
    }
}
