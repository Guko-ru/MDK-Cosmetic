package com.mdk.cosmetic;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;




public final class CollectorSpawnerBlock extends Block implements EntityBlock, com.mdk.cosmetic.platform.ForgeLegacyRemoval {

    CollectorSpawnerBlock(Properties properties) { super(properties); }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new CollectorSpawnerBlockEntity(pos, state); }



    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {

        if (type != CollectorSpawnerRegistry.ENTITY.get()) return null;

        return (world, pos, block, entity) -> ((CollectorSpawnerBlockEntity) entity).tick();

    }



    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {

        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof CollectorSpawnerBlockEntity spawner) player.openMenu(spawner);

        return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

    }



    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,

            Player player, InteractionHand hand, BlockHitResult hit) {

        useWithoutItem(state, level, pos, player, hit);

        return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

    }



    @Override public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {

        var result = new ItemStack(CollectorSpawnerRegistry.ITEM.get());

        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof CollectorSpawnerBlockEntity spawner) {

            result.set(DataComponents.CUSTOM_DATA, CustomData.of(spawner.settings()));

        }

        return List.of(result);

    }



    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {

        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof CollectorSpawnerBlockEntity spawner) {

            spawner.restore(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag());

            spawner.setChanged();

            if (placer instanceof net.minecraft.server.level.ServerPlayer player && !player.isShiftKeyDown()) player.openMenu(spawner);

        }

    }



    @Override public void mdk$onRemoval(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {

        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof CollectorSpawnerBlockEntity spawner) spawner.removeTicket();

        

    }



    @Override public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int value) {

        return level.getBlockEntity(pos) instanceof CollectorSpawnerBlockEntity spawner && spawner.triggerEvent(id, value);

    }

}

