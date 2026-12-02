package com.mdk.cosmetic;



import net.minecraft.world.InteractionHand;

import net.minecraft.world.InteractionResult;

import net.minecraft.world.effect.MobEffectInstance;

import net.minecraft.world.effect.MobEffects;

import net.minecraft.world.entity.LivingEntity;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.Item;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.ItemUseAnimation;

import net.minecraft.world.level.Level;

import net.minecraft.sounds.SoundEvents;

import net.minecraft.sounds.SoundSource;



/** One-use Collector's Greed Sphere. Effects last five minutes (6000 ticks). */

public final class GreedOrbItem extends Item {

    public static final int DURATION = 20 * 60 * 5;

    public GreedOrbItem(Properties properties) { super(properties); }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context,

            net.minecraft.world.item.component.TooltipDisplay display,
            java.util.function.Consumer<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {

        super.appendHoverText(stack, context, display, tooltip, flag);

        tooltip.accept(net.minecraft.network.chat.Component.translatable("tooltip.mdkcosmetic.eat_me")

                .withStyle(net.minecraft.ChatFormatting.RED));

    }

    @Override public ItemUseAnimation getUseAnimation(ItemStack stack) { return ItemUseAnimation.EAT; }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 32; }

    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {

        player.startUsingItem(hand);

        return InteractionResult.CONSUME;

    }

    static void applyGreed(LivingEntity consumer,int duration) {

            consumer.addEffect(new MobEffectInstance(MobEffects.REGENERATION, duration, 1));

            consumer.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, duration, 1));

            consumer.addEffect(new MobEffectInstance(MobEffects.STRENGTH, duration, 1));

            consumer.addEffect(new MobEffectInstance(MobEffects.SPEED, duration, 1));

            consumer.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, duration, 1));

            consumer.addEffect(new MobEffectInstance(MDKCosmetic.GREED_AURA.holder(), duration, 0, false, false, true));

    }

    @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity consumer) {

        if (!level.isClientSide()) {

            applyGreed(consumer,DURATION);

            level.playSound(null,consumer.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,1F,0.75F);

            if (!(consumer instanceof Player player) || !player.getAbilities().instabuild) stack.shrink(1);

        }

        return stack;

    }

}

