package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.endcity.EndCityRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import com.mdk.cosmetic.platform.EventHooks;

public final class ExpeditionAdmin {
    public static final int DIAGNOSTIC_RANGE = 32;
    public enum Action { STATE, PHASE, ATTACK }

    public record Operation(String id, int tier, Action action, int phase, EncounterAttack attack) {
        public String bossId() { return tier == 2 ? "ash_colossus" : "rift_archon"; }
        public String icon() { return "mdkcosmetic:" + bossId() + "_spawn_egg"; }

        public Component label() {
            var boss = Component.translatable("entity.mdkcosmetic." + bossId());
            return switch (action) {
                case STATE -> text("state", boss);
                case PHASE -> text("phase", boss, phase);
                case ATTACK -> text("attack", boss, attackName(attack), phase);
            };
        }
    }

    public record Outcome(boolean success, Component message) {}

    private ExpeditionAdmin() {}

    public static List<EntityType<?>> actors() {
        return List.of(EncounterActors.ASH_SENTRY.get(), EncounterActors.ASH_PATROL.get(),
                EncounterActors.ASH_COLOSSUS.get(), EndCityRegistry.CITIZEN.get(), EncounterActors.RIFT_ARCHON.get(),
                VoidIslands.TRADER.get());
    }

    public static String locateCommand(String id) {
        String dimension = locateDimension(id);
        return dimension == null ? "/locate structure " + id : "/execute in " + dimension + " run locate structure " + id;
    }

    public static String locateDimension(String id) {
        return switch (id) {
            case "mdkcosmetic:collector_origin", "mdkcosmetic:shard_city" -> Level.OVERWORLD.location().toString();
            case "mdkcosmetic:nether_labyrinth" -> Level.NETHER.location().toString();
            case "mdkcosmetic:archon_city" -> Level.END.location().toString();
            case "mdkcosmetic:void_island" -> "mdkcosmetic:void";
            default -> null;
        };
    }

    public static List<Operation> operations() { return Diagnostics.OPERATIONS; }

    public static Operation operation(String id) {
        return operations().stream().filter(operation -> operation.id().equals(id)).findFirst().orElse(null);
    }

    private static final class Diagnostics {
        private static final List<Operation> OPERATIONS = build();

        private static List<Operation> build() {
            var rows = new ArrayList<Operation>();
            for (int tier : new int[]{2, 3}) {
                String boss = tier == 2 ? "ash_colossus" : "rift_archon";
                rows.add(new Operation(boss + "/state", tier, Action.STATE, 0, null));
                for (int phase = 1; phase <= 3; phase++) {
                    rows.add(new Operation(boss + "/phase/" + phase, tier, Action.PHASE, phase, null));
                    for (var attack : EncounterAttack.forPhase(tier, phase))
                        rows.add(new Operation(boss + "/attack/" + attack.clip(), tier, Action.ATTACK, phase, attack));
                }
            }
            return List.copyOf(rows);
        }
    }

    private static EncounterBoss closest(ServerPlayer player, Operation operation) {
        return player.serverLevel().getEntitiesOfClass(EncounterBoss.class, player.getBoundingBox().inflate(DIAGNOSTIC_RANGE),
                        boss -> boss.isAlive() && boss.encounterTier() == operation.tier()
                                && boss.distanceToSqr(player) <= DIAGNOSTIC_RANGE * DIAGNOSTIC_RANGE)
                .stream().min(Comparator.comparingDouble((EncounterBoss boss) -> boss.distanceToSqr(player))
                        .thenComparing(EncounterBoss::getUUID)).orElse(null);
    }

    public static Component read(ServerPlayer player, Operation operation) {
        var boss = closest(player, operation);
        return boss == null ? noBoss(player, operation) : reading(player, boss);
    }

    public static Outcome invoke(ServerPlayer player, Operation operation) {
        var boss = closest(player, operation);
        if (boss == null) return new Outcome(false, noBoss(player, operation));
        if (operation.action() == Action.STATE) return new Outcome(true, reading(player, boss));
        if (!boss.diagnosticsActive()) return denied(player, boss, text("inactive"));
        if (!boss.diagnosticsInArena(player)) return denied(player, boss, text("arena"));
        if (operation.action() == Action.PHASE) {
            boss.diagnosePhase(player.serverLevel(), operation.phase());
        } else {
            if (boss.phase() != operation.phase()) return denied(player, boss, text("wrong_phase", operation.phase(), boss.phase()));
            boss.diagnoseAttack(player.serverLevel(), operation.attack(), player);
        }
        return new Outcome(true, reading(player, boss));
    }

    private static Outcome denied(ServerPlayer player, EncounterBoss boss, Component explanation) {
        return new Outcome(false, explanation.copy().append("\n").append(reading(player, boss)));
    }

    private static Component noBoss(ServerPlayer player, Operation operation) {
        return text("missing", Component.translatable("entity.mdkcosmetic." + operation.bossId()), DIAGNOSTIC_RANGE,
                player.level().dimension().location().toString());
    }

    private static Component reading(ServerPlayer player, EncounterBoss boss) {
        var attack = EncounterAttack.byId(boss.actionId());
        var action = attack != null ? attackName(attack) : text(boss.actionId() == 0 ? "idle" : "rally");
        var line = text("reading", boss.phase(), Math.round(boss.getHealth()), Math.round(boss.getMaxHealth()), action);
        var coordinates = text("position", Math.round(boss.distanceTo(player)), boss.level().dimension().location().toString(),
                boss.blockPosition().toShortString());
        var participant = !boss.diagnosticsActive() ? text("inactive") : !boss.diagnosticsInArena(player) ? text("arena")
                : text(boss.combatParticipant(player) ? "participant" : "observer");
        return line.copy().append("\n").append(coordinates).append("\n").append(participant);
    }

    private static Component attackName(EncounterAttack attack) {
        return Component.translatable("screen.mdkcosmetic.admin.encounter.move." + attack.clip());
    }

    private static Component text(String key, Object... values) {
        return Component.translatable("screen.mdkcosmetic.admin.encounter." + key, values);
    }

    public static boolean spawn(ServerPlayer recipient, ResourceLocation id) {
        var level = recipient.serverLevel();
        var type = actors().stream().filter(actor -> EntityType.getKey(actor).equals(id)).findFirst().orElse(null);
        if (type == null || !(type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND) instanceof Mob actor)) return false;
        var facing = recipient.getDirection();
        var border = level.getWorldBorder();
        for (int distance : new int[]{5, 8, 11}) for (int height : new int[]{0, 1, -1}) {
            var pos = recipient.blockPosition().relative(facing, distance).above(height);
            var support = pos.below();
            if (!level.hasChunkAt(pos) || !border.isWithinBounds(pos)) continue;
            var floor = level.getBlockState(support);
            if (!floor.isFaceSturdy(level, support, Direction.UP) || type.isBlockDangerous(floor)) continue;
            actor.snapTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, recipient.getYRot() + 180, 0);
            var bounds = actor.getBoundingBox();
            var min = BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ);
            var max = BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ);
            if (level.isOutsideBuildHeight(min) || level.isOutsideBuildHeight(max) || !level.hasChunksAt(min, max)
                    || bounds.minX < border.getMinX() || bounds.maxX > border.getMaxX()
                    || bounds.minZ < border.getMinZ() || bounds.maxZ > border.getMaxZ()
                    || level.containsAnyLiquid(bounds) || !level.noCollision(actor)
                    || !level.getEntitiesOfClass(LivingEntity.class, bounds).isEmpty()) continue;
            EventHooks.finalizeMobSpawn(actor, level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.COMMAND, null);
            return !com.mdk.cosmetic.platform.EventHooks.isSpawnCancelled(actor) && level.addFreshEntity(actor);
        }
        return false;
    }
}
