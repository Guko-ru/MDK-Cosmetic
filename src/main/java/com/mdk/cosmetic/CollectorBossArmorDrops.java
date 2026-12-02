package com.mdk.cosmetic;



import net.minecraft.util.RandomSource;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.entity.Entity;

import net.minecraft.world.entity.item.ItemEntity;

import net.minecraft.world.item.ItemStack;

import com.mdk.cosmetic.platform.Events.LivingDropsEvent;



/** One independent 5% roll for a single fresh T2 piece; copied boss equipment never participates. */

public final class CollectorBossArmorDrops {

    public static final int CHANCE_PERCENT = 5;

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private CollectorBossArmorDrops() {}

    public static boolean eligible(Entity entity) {

        return entity instanceof CollectorSoulEntity || entity instanceof CollectorHeartEntity || entity instanceof UnoEntity && !(entity instanceof com.mdk.cosmetic.progression.ArenaOpponent);

    }

    public static ItemStack roll(RandomSource random) {

        return random.nextInt(100) < CHANCE_PERCENT

                ? new ItemStack(CollectorArmorTiers.piece(2, SLOTS[random.nextInt(SLOTS.length)])) : ItemStack.EMPTY;

    }

    public static void onDrops(LivingDropsEvent event) {

        var boss = event.getEntity();

        if (event.isCanceled() || boss.level().isClientSide() || !eligible(boss)

                || !((net.minecraft.server.level.ServerLevel) boss.level()).getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_DROPS)) return;

        var prize = roll(boss.getRandom());

        if (!prize.isEmpty()) event.getDrops().add(new ItemEntity(boss.level(), boss.getX(), boss.getY() + .4, boss.getZ(), prize));

    }

}

