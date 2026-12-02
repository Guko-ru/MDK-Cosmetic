package com.mdk.cosmetic;

import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

final class CollectorIndustryAchievements {
    private static final String PENDING_MINT = "IndustrialMintPending";
    private static final String MINT = "mystery_coin_mint";

    private CollectorIndustryAchievements() {}

    static boolean canAward(ServerPlayer player, String name) {
        var criterion = advancement(player, name);
        return criterion != null && !player.getAdvancements().getOrStartProgress(criterion).isDone();
    }

    static void award(ServerPlayer player, String name) {
        var criterion = advancement(player, name);
        if (criterion != null) player.getAdvancements().award(criterion, "done");
    }

    private static net.minecraft.advancements.AdvancementHolder advancement(ServerPlayer player, String name) {
        return player.level().getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "industry/" + name));
    }

    static void minted(CollectorMemoryCoreBlockEntity core, String recipe, UUID operator) {
        if (!(recipe.equals(MINT) || recipe.equals("meteor/" + MINT)) || !(core.getLevel() instanceof ServerLevel level)) return;
        var recipient = operator == null ? core.resonance().owner() : operator;
        if (recipient == null) return;
        var online = level.getServer().getPlayerList().getPlayer(recipient);
        if (online != null) {
            award(online, "first_mint");
        } else {
            var data = com.mdk.cosmetic.platform.PersistentData.of(core);
            var pending = data.getCompoundOrEmpty(PENDING_MINT);
            pending.putBoolean(recipient.toString(), true);
            data.put(PENDING_MINT, pending);
            core.setChanged();
        }
    }

    static void memoryOpened(CollectorMemoryCoreBlockEntity core, ServerPlayer player) {
        var pending = com.mdk.cosmetic.platform.PersistentData.of(core).getCompoundOrEmpty(PENDING_MINT);
        String key = player.getUUID().toString();
        if (!pending.getBooleanOr(key, false)) return;
        pending.remove(key);
        core.setChanged();
        award(player, "first_mint");
    }
}
