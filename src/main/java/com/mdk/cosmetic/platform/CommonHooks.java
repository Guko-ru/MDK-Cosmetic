package com.mdk.cosmetic.platform;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class CommonHooks {
    private CommonHooks() {}

    public static InteractionResult onInteractEntityAt(Player player, Entity target, Vec3 relativePos,
                                                       InteractionHand hand) {
        var hit = new EntityHitResult(target, target.position().add(relativePos));
        var result = UseEntityCallback.EVENT.invoker().interact(player, player.level(), hand, target, hit);
        return result == InteractionResult.PASS ? null : result;
    }

    public static boolean onPlayerAttackTarget(Player player, Entity target) {
        return AttackEntityCallback.EVENT.invoker().interact(
                player, player.level(), InteractionHand.MAIN_HAND, target, null) == InteractionResult.PASS;
    }

    public static Events.PlayerInteractEvent.RightClickBlock onRightClickBlock(Player player, InteractionHand hand,
                                                                                 BlockPos pos, BlockHitResult hit) {
        var event = new Events.PlayerInteractEvent.RightClickBlock(player, hand, hit);
        var result = UseBlockCallback.EVENT.invoker().interact(player, player.level(), hand, hit);
        if (result != InteractionResult.PASS) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
        return Events.dispatch(event);
    }
}
