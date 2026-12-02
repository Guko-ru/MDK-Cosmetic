package com.mdk.cosmetic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class HelperGuardianTraining {
    public static final int FOLLOW = 60;
    public static final int HEALTH_START = 62;
    public static final int ARMOR_START = 82;
    public static final int PLAYER_BONUS_RANKS = 10;
    public static final int VIGILANCE = 102;
    public static final int STRIDE = 103;
    public static final int TEMPERING = 104;
    public static final int LUNGE = 105;
    private static final int BRANCH = 2;
    private static final String FOLLOW_KEY = "GuardFollow";
    private static final ResourceLocation HEALTH_MODIFIER = CollectorHelpers.id("guardian_training_health");
    private static final ResourceLocation ARMOR_MODIFIER = CollectorHelpers.id("guardian_training_armor");

    private HelperGuardianTraining() {}

    public static boolean canFollow(CompoundTag data) {
        return HelperSkills.has(data, BRANCH, FOLLOW);
    }

    static boolean trained(ServerPlayer player, int node) {
        return player != null && HelperSkills.has(CollectorHelpers.data(player), BRANCH, node);
    }

    public static boolean follow(CompoundTag data) {
        return canFollow(data) && data.getBooleanOr(FOLLOW_KEY, false);
    }

    static boolean toggleFollow(ServerPlayer player, CompoundTag data) {
        if (!canFollow(data)) return false;
        boolean follow = !follow(data);
        data.putBoolean(FOLLOW_KEY, follow);
        CollectorHelperEntities.setGuardFollowing(player, follow);
        return true;
    }

    public static int bonusHearts(CompoundTag data) {
        return ranks(data, HEALTH_START, PLAYER_BONUS_RANKS);
    }

    public static int bonusArmor(CompoundTag data) {
        return ranks(data, ARMOR_START, PLAYER_BONUS_RANKS);
    }

    private static int ranks(CompoundTag data, int start, int count) {
        int result = 0;
        for (int rank = 0; rank < count; rank++) {
            if (HelperSkills.has(data, BRANCH, start + 1 + rank * 2)) result++;
        }
        return result;
    }

    static void refresh(ServerPlayer player, CompoundTag data) {
        boolean changed = setBonus(player.getAttribute(Attributes.MAX_HEALTH), HEALTH_MODIFIER, bonusHearts(data) * 2);
        setBonus(player.getAttribute(Attributes.ARMOR), ARMOR_MODIFIER, bonusArmor(data));
        if (changed && player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    private static boolean setBonus(AttributeInstance attribute, ResourceLocation id, int amount) {
        if (attribute == null) return false;
        AttributeModifier previous = attribute.getModifier(id);
        if (previous == null && amount == 0 || previous != null && previous.amount() == amount) return false;
        attribute.removeModifier(id);
        if (amount > 0) attribute.addPermanentModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        return true;
    }
}
