package com.mdk.cosmetic;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

public final class CollectorSwordProgress {
    private static final String TIER = "CollectorSwordTier";
    private static final String KILLS = "CollectorSwordKills";
    private CollectorSwordProgress() {}

    public static ItemStack create() {
        return create(1);
    }

    public static ItemStack create(int tier) {
        var sword = new ItemStack(MDKCosmetic.COLLECTOR_SWORD.get());
        CustomData.update(DataComponents.CUSTOM_DATA, sword, tag -> { tag.putInt(TIER, Math.clamp(tier, 1, 4)); PedestalSkills.markNewSword(tag); });
        return sword;
    }

    public static int tier(ItemStack sword) {
        var tag = sword.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
        return tag.contains(TIER) ? Math.clamp(tag.getIntOr(TIER, 0), 1, 4) : 2;
    }

    public static int kills(ItemStack sword) {
        return sword.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getIntOr(KILLS, 0);
    }

    public static int goal(int tier) {
        return switch (tier) { case 1 -> 2000; case 2 -> 5000; case 3 -> 10000; default -> 0; };
    }

    public static ItemStack held(ServerPlayer player) {
        if (player.getMainHandItem().is(MDKCosmetic.COLLECTOR_SWORD.get())) return player.getMainHandItem();
        if (player.getOffhandItem().is(MDKCosmetic.COLLECTOR_SWORD.get())) return player.getOffhandItem();
        return ItemStack.EMPTY;
    }

    public static void remember(ServerPlayer player, ItemStack sword) {
        int tier = tier(sword);
        if (CollectorEquipmentData.get(player, "SwordUnlocked") >= tier) return;
        CollectorEquipmentData.set(player, "SwordUnlocked", tier);
        for (int t = 1; t <= tier; t++) CollectorAdvancementEvents.award(player, "weapon/tier_" + t);
        CollectorStyleNetwork.sync(player);
    }

    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof CollectorEchoEntity || !(event.getSource().getEntity() instanceof ServerPlayer player)
                || event.getSource().getDirectEntity() != player
                || !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) return;
        ItemStack sword = player.getMainHandItem();
        if (!sword.is(MDKCosmetic.COLLECTOR_SWORD.get())) return;
        recordKill(player, sword);
    }

    static void recordKill(ServerPlayer player, ItemStack sword) {
        int tier = tier(sword);
        if (tier == 4) return;
        int kills = Math.clamp(kills(sword), 0, goal(tier)) + 1;
        boolean upgrade = kills >= goal(tier);
        CustomData.update(DataComponents.CUSTOM_DATA, sword, tag -> {
            tag.putInt(TIER, upgrade ? tier + 1 : tier);
            tag.putInt(KILLS, upgrade ? 0 : kills);
        });
        if (upgrade) {
            remember(player, sword);
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.style.weapon_tier", tier + 1), false);
        }
    }
}
