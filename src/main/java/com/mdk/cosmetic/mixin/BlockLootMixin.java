package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mdk.cosmetic.platform.Events;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Block.class)
public abstract class BlockLootMixin {
    private static final String DROP_WITH_TOOL = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V";

    @WrapOperation(method = DROP_WITH_TOOL, at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"))
    private static void mdk$loot(List<ItemStack> loot, Consumer<ItemStack> pop, Operation<Void> original,
                                 BlockState state, Level level, BlockPos pos, BlockEntity blockEntity, Entity breaker,
                                 ItemStack tool, @Share("dropEvent") LocalRef<Events.BlockDropsEvent> handled) {
        var entities = new ArrayList<ItemEntity>(loot.size());
        for (var stack : loot) {
            entities.add(new ItemEntity(level, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, stack));
        }
        var event = Events.dispatch(new Events.BlockDropsEvent((ServerLevel) level, state, blockEntity, breaker, tool, pos, entities, -1));
        handled.set(event);
        if (!event.isCanceled()) original.call(event.getDrops().stream().map(ItemEntity::getItem).toList(), pop);
    }

    @WrapOperation(method = DROP_WITH_TOOL, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;spawnAfterBreak(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;Z)V"))
    private static void mdk$experience(BlockState state, ServerLevel level, BlockPos pos, ItemStack tool, boolean dropXp,
                                       Operation<Void> original, @Share("dropEvent") LocalRef<Events.BlockDropsEvent> handled) {
        var event = handled.get();
        if (event == null || !event.isCanceled()) {
            int replacement = event == null ? -1 : event.getDroppedExperience();
            original.call(state, level, pos, tool, dropXp && replacement < 0);
            if (dropXp && replacement > 0 && level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) {
                ExperienceOrb.award(level, Vec3.atCenterOf(pos), replacement);
            }
        }
    }
}
