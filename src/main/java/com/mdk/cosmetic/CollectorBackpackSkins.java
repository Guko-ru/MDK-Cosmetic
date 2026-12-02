package com.mdk.cosmetic;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Player-owned selections. IDs 0–3 from older worlds resolve to the unified tactical shell. */
public final class CollectorBackpackSkins {
    public static final int ROCKET_COST = 64;
    public static final int RETRO_COST = 32;
    public static final List<Integer> STYLES = List.of(1, 4, 5, 6, 7, 8);
    private CollectorBackpackSkins() {}

    public static int selected(Player player) {
        return resolve(player, CollectorEquipmentData.get(player, "BackpackSkin"));
    }

    public static boolean rocketUnlocked(Player player) {
        return CollectorEquipmentData.flag(player, "RocketSkinUnlocked");
    }

    public static int resolve(LivingEntity wearer, int id) {
        return id >= 4 && id <= 8 ? id : 1;
    }

    public static String advancement(int id) {
        return switch (id) {
            case 6 -> "heart/defeat_heart";
            case 7 -> "challenge/portable_collection";
            case 8 -> "void/collector_legacy";
            default -> "";
        };
    }

    public static boolean unlocked(ServerPlayer player, int id) {
        if (id <= 3) return id >= 0;
        if (id == 4) return rocketUnlocked(player);
        if (id == 5) return CollectorEquipmentData.flag(player, "RetroSkinUnlocked");
        String path = advancement(id);
        if (path.isEmpty()) return false;
        var achievement = player.level().getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, path));
        return achievement != null && player.getAdvancements().getOrStartProgress(achievement).isDone();
    }

    public static int unlockedMask(Player player) {
        int mask = 0;
        if (player instanceof ServerPlayer server) {
            for (int id : STYLES) if (unlocked(server, id)) mask |= 1 << id;
        }
        return mask;
    }

    public static boolean select(ServerPlayer player, int choice) {
        if (choice < 0 || choice > 8 || player.isSpectator() || !player.containerMenu.stillValid(player)) return false;
        ItemStack bag;
        if (player.containerMenu instanceof CollectorEquipmentMenu menu) bag = menu.equipped();
        else if (player.containerMenu instanceof CollectorBackpackMenu menu) bag = menu.backingItem();
        else return false;
        if (!(bag.getItem() instanceof CollectorBackpackItem)) return false;
        int id = resolve(player, choice);
        CollectorEquipmentData.set(player, "BackpackSkinError", 0);
        if (!unlocked(player, id)) {
            if (id >= 6) return false;
            var core = CollectorBackpackData.accessibleCore(bag, player);
            if (core == null) core = ArchonEffects.foodMemory(player);
            boolean rocket = id == 4;
            var currency = rocket ? MDKCosmetic.POWER_ESSENCE.get() : MDKCosmetic.CHARGED_POWER_ESSENCE.get();
            if (core == null || !core.consumeStored(currency, rocket ? ROCKET_COST : RETRO_COST)) {
                CollectorEquipmentData.set(player, "BackpackSkinError", 1);
                player.containerMenu.broadcastChanges();
                return false;
            }
            CollectorEquipmentData.flag(player, rocket ? "RocketSkinUnlocked" : "RetroSkinUnlocked", true);
        }
        CollectorEquipmentData.set(player, "BackpackSkin", id);
        CollectorEquipmentData.syncVisual(player);
        player.containerMenu.broadcastChanges();
        return true;
    }
}
