package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.MysteryBlocks;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import com.mdk.cosmetic.platform.Dist;
import com.mdk.cosmetic.platform.SubscribeEvent;
import com.mdk.cosmetic.platform.EventBusSubscriber;
import com.mdk.cosmetic.platform.client.ClientEvents.ModelEvent;
import com.mdk.cosmetic.platform.client.ClientEvents.RegisterColorHandlersEvent;
import com.mdk.cosmetic.platform.client.ContextualModel;
import com.mdk.cosmetic.platform.ModelData;

@EventBusSubscriber(modid=MDKCosmetic.MOD_ID,value=Dist.CLIENT)
public final class MysterySkinModels {
    private MysterySkinModels() {}

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state,world,pos,tint)->{
            if(world==null || pos==null || !(world.getBlockEntity(pos) instanceof MysteryBlocks.Skin skin)
                    || skin.face()==null)return -1;
            return tint(mirror(state,skin.face()), world, pos, tint);
        },MysteryBlocks.CREATIVE_ITEMS.stream().map(h -> h.get().getBlock()).toArray(Block[]::new));
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack,tint)->{
            var face=MysteryBlocks.skin(stack);
            return face==null || MysteryBlocks.isMystery(face) ? -1
                    : tint(face.defaultBlockState(), null, null, tint);
        },MysteryBlocks.CREATIVE_ITEMS.stream().map(h -> h.get()).toArray(BlockItem[]::new));
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        if (MysteryBlocks.isMystery(event.state().getBlock())) event.replace(new FaceModel(event.model()));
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

    private static int tint(BlockState state, net.minecraft.client.renderer.block.BlockAndTintGetter world,
            BlockPos pos, int index) {
        var source = Minecraft.getInstance().getBlockColors().getTintSource(state, index);
        if (source == null) return -1;
        return world == null || pos == null ? source.color(state) : source.colorInWorld(state, world, pos);
    }

    private static final class FaceModel extends ContextualModel {
        FaceModel(BlockStateModel original){super(original);}
        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type) {
            var target=mirror(state,data);
            return target==null ? super.getQuads(state,side,random,data,type)
                    : ContextualModel.quads(Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(target), target, side, random, ModelData.EMPTY, type);
        }
        @Override public Iterable<RenderType> getRenderTypes(BlockState state,RandomSource random,ModelData data) {
            var target=mirror(state,data);
            return target==null ? super.getRenderTypes(state,random,data)
                    : ContextualModel.layers(Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(target), target, random, ModelData.EMPTY);
        }
        public net.minecraft.client.renderer.texture.TextureAtlasSprite getParticleIcon(ModelData data) {
            var block=data.get(MysteryBlocks.Skin.MODEL);
            return block==null || MysteryBlocks.isMystery(block) ? super.particleMaterial().sprite()
                    : Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(block.defaultBlockState()).particleMaterial().sprite();
        }
    }

    public static net.minecraft.resources.Identifier stackModel(ItemStack stack) {
        var face = MysteryBlocks.skin(stack);
        if (face == null || !(stack.getItem() instanceof BlockItem item)
                || !MysteryBlocks.compatible(face, MysteryBlocks.shape(item.getBlock()))) return null;
        return face.asItem().getDefaultInstance().get(net.minecraft.core.component.DataComponents.ITEM_MODEL);
    }
}
