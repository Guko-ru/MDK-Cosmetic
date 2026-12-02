package com.mdk.cosmetic.progression;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

public final class ProgressionMilestones {
    private static final String PARTY = "ExpeditionCombatants";

    private ProgressionMilestones() {}

    public static void register() {
        net.minecraftforge.event.entity.living.LivingDamageEvent.BUS.addListener(ProgressionMilestones::damage);
        net.minecraftforge.event.entity.living.LivingDeathEvent.BUS.addListener(ProgressionMilestones::death);
    }

    public static void award(ServerPlayer player, String path) {
        var advancement = player.level().getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "expeditions/" + path));
        if (advancement != null && !player.getAdvancements().getOrStartProgress(advancement).isDone())
            player.getAdvancements().award(advancement, "done");
    }

    static void visit(ServerPlayer player, ProgressionMist.Zone zone, int tier) {
        if (player.isCreative() || player.tickCount % 20 != 0) return;
        switch (zone) {
            case ASH -> { if (tier >= 2) award(player, "ash_entry"); }
            case ARCHON -> { if (tier >= 3) award(player, "archon_entry"); }
            case VOID -> { if (tier >= 4) award(player, "void_sight"); }
            default -> {}
        }
    }

    private static String bossAchievement(Entity entity) {
        if (entity.getType() == EncounterActors.ASH_COLOSSUS.get()) return "ash_colossus";
        if (entity.getType() == EncounterActors.RIFT_ARCHON.get()) return "rift_archon";
        return null;
    }

    private static void damage(LivingDamageEvent event) {
        var boss = event.getEntity();
        if (event.getAmount() <= 0 || bossAchievement(boss) == null
                || !(event.getSource().getEntity() instanceof ServerPlayer player) || player.isCreative()) return;
        var data = boss.getPersistentData();
        var combatants = data.getCompoundOrEmpty(PARTY);
        if (combatants.size() >= 64) {
            long cutoff = boss.level().getGameTime() - 12_000;
            combatants.keySet().stream().filter(key -> combatants.getLongOr(key, 0L) < cutoff).toList().forEach(combatants::remove);
        }
        String key = player.getUUID().toString();
        if (combatants.size() < 64 || combatants.contains(key)) {
            combatants.putLong(key, boss.level().getGameTime());
            data.put(PARTY, combatants);
        }
    }

    private static void death(LivingDeathEvent event) {
        var boss = event.getEntity();
        String achievement = bossAchievement(boss);
        if (achievement == null || !(boss.level() instanceof ServerLevel level)) return;
        var combatants = boss.getPersistentData().getCompoundOrEmpty(PARTY);
        long cutoff = level.getGameTime() - 12_000;
        for (var player : level.getPlayers(p -> !p.isCreative() && !p.isSpectator() && p.distanceToSqr(boss) <= 96 * 96)) {
            String key = player.getUUID().toString();
            if (event.getSource().getEntity() == player || combatants.contains(key) && combatants.getLongOr(key, 0L) >= cutoff)
                award(player, achievement);
        }
    }
}
