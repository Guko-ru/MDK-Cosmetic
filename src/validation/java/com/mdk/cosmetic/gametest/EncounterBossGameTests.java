package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.progression.AshSoldier;
import com.mdk.cosmetic.progression.EncounterActors;
import com.mdk.cosmetic.progression.EncounterAttack;
import com.mdk.cosmetic.progression.EncounterBoss;
import com.mdk.cosmetic.progression.ExpeditionAdmin;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class EncounterBossGameTests {
    @GameTest(template = "empty")
    public static void colossusAttacksResolveAcrossAllThreePhases(GameTestHelper h) { checkArsenal(h, 2, 5); }

    @GameTest(template = "empty")
    public static void archonAttacksResolveAcrossAllThreePhases(GameTestHelper h) { checkArsenal(h, 3, 7); }

    @GameTest(template = "empty")
    public static void administratorCanExerciseEveryRegisteredEncounterOperation(GameTestHelper helper) {
        var level = helper.getLevel();
        var anchor = helper.absolutePos(new BlockPos(2, 195, 2));
        var colossus = EncounterActors.ASH_COLOSSUS.get().create(level);
        var archon = EncounterActors.RIFT_ARCHON.get().create(level);
        var selected = CombatPlayerFactory.create(level, UUID.randomUUID(), "AdminSubject");
        selected.setPos(Vec3.atBottomCenterOf(anchor.south(5)));
        for (var boss : List.of(colossus, archon)) {
            boss.configure(anchor);
            boss.setPos(Vec3.atBottomCenterOf(anchor));
            helper.assertTrue(level.addFreshEntity(boss), "The test boss must exist before an operation can use it");
        }
        int tested = 0;
        try {
            for (var operation : ExpeditionAdmin.operations()) {
                var expected = operation.tier() == 2 ? colossus : archon;
                var other = operation.tier() == 2 ? archon : colossus;
                int previousAction = other.actionId(), previousPhase = other.phase();
                var response = ExpeditionAdmin.invoke(selected, operation);
                helper.assertTrue(response.success(), "The recognized operation starts on its existing boss: " + operation.id());
                switch (operation.action()) {
                    case STATE -> helper.assertTrue(response.message() != null, "A state operation has readback");
                    case PHASE -> helper.assertTrue(expected.phase() == operation.phase(), "The phase operation sets the exact phase");
                    case ATTACK -> {
                        helper.assertTrue(expected.actionId() == operation.attack().id(), "The exact attack is active: " + operation.id());
                        tested++;
                    }
                }
                helper.assertTrue(other.actionId() == previousAction && other.phase() == previousPhase,
                        "The other boss is unaffected by the operation");
            }
            helper.assertTrue(tested == 36, "Every existing Colossus and Archon attack is available");
            var firstPhaseAttack = ExpeditionAdmin.operation("ash_colossus/attack/iron_cleave");
            int action = colossus.actionId();
            helper.assertTrue(!ExpeditionAdmin.invoke(selected, firstPhaseAttack).success() && colossus.actionId() == action,
                    "An attack from an inactive phase does not alter combat");
            var colossusState = ExpeditionAdmin.operation("ash_colossus/state");
            selected.setPos(Vec3.atBottomCenterOf(anchor.south(40)));
            helper.assertTrue(!ExpeditionAdmin.invoke(selected, colossusState).success(), "A boss beyond the distance bound is not selected");
            selected.setPos(Vec3.atBottomCenterOf(anchor.south(5)));
            colossus.setNoAi(true);
            helper.assertTrue(!ExpeditionAdmin.invoke(selected, ExpeditionAdmin.operation("ash_colossus/phase/1")).success(),
                    "Inactive boss AI prevents a diagnostic combat mutation");
        } finally {
            colossus.discard();
            archon.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bossPhaseGatesAndReload(GameTestHelper h) {
        var level = h.getLevel();
        var first = EncounterActors.ASH_COLOSSUS.get().create(level);
        var second = EncounterActors.RIFT_ARCHON.get().create(level);
        var home = h.absolutePos(new BlockPos(2, 94, 2));
        for (var boss : List.of(first, second)) {
            boss.configure(home);
            boss.setPos(Vec3.atBottomCenterOf(home));
            h.assertTrue(boss.hurt(level.damageSources().generic(), 10000), "Oversized hits must still enter phase two");
            h.assertTrue(boss.isAlive() && boss.getHealth() == boss.getMaxHealth() * .5f, "Half-health gate must not skip the rally");
            var copy = (EncounterBoss) boss.getType().create(level);
            copy.load(boss.saveWithoutId(new CompoundTag()));
            h.assertTrue(copy.phase() == 2 && home.equals(copy.encounterHome()),
                    "Reload must restore phase and encounter arena from the saved attributes and health");
            copy.invulnerableTime = 0;
            h.assertTrue(copy.hurt(level.damageSources().generic(), 10000), "Another oversized hit can start the last phase");
            h.assertTrue(copy.isAlive() && copy.getHealth() == copy.getMaxHealth() * .16f, "Last-phase gate must still leave the boss alive");
        }
        h.assertTrue(first.fireImmune(), "Nether colossus must be fireproof");
        h.assertTrue(!second.causeFallDamage(30, 1, level.damageSources().fall()), "Archon boots protect against falling");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void netherSoldiersEquipAndPatrolSavesWaypoints(GameTestHelper h) {
        var level = h.getLevel();
        var home = h.absolutePos(new BlockPos(2, 92, 2));
        var patrol = EncounterActors.ASH_PATROL.get().create(level);
        var ground = EncounterActors.ASH_SENTRY.get().create(level);
        patrol.configure(home);
        patrol.setPos(Vec3.atBottomCenterOf(home.above(12)));
        ground.configure(home);
        ground.setPos(Vec3.atBottomCenterOf(home));
        var route = List.of(home.above(12).east(12), home.above(12).south(12));
        patrol.setPatrolRoute(route);
        var nbt = patrol.saveWithoutId(new CompoundTag());
        h.assertTrue(nbt.getLongArray("PatrolRoute").length == 2 && patrol.isNoGravity(),
                "The airborne guard must retain its route and flight state");
        ground.setNoAi(true);
        h.assertTrue(level.addFreshEntity(ground) && level.addFreshEntity(patrol), "Both equipped guards must enter the server world");
        h.runAfterDelay(14, () -> {
            h.assertTrue(patrol.getX() > home.getX() + 1.25 && patrol.getY() >= home.getY() + 11.9,
                    "Patrol flies towards its first waypoint instead of falling or idling");
            for (var unit : List.of(patrol, ground)) {
                for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET))
                    h.assertTrue(unit.getItemBySlot(slot).is(CollectorArmorTiers.piece(2, slot)), "Guard armor must be real tier-two equipment");
                unit.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void ashRewardsStayAtExactCountsAndCutoff(GameTestHelper h) {
        var level = h.getLevel();
        var at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 141, 2)));
        var ash = EncounterActors.ASH_COLOSSUS.get().create(level);
        ash.setPos(at);
        var source = level.damageSources().generic();
        try {
            var loot = method(EncounterBoss.class, "dropCustomDeathLoot", ServerLevel.class, DamageSource.class, boolean.class);
            loot.invoke(ash, level, source, false);
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(3)).isEmpty(),
                    "Environmental death does not grant the player-specific boss reward");
            for (boolean lucky : new boolean[]{false, true}) {
                long seed = nearRewardCutoff(lucky);
                ash.getRandom().setSeed(seed);
                ash.getPersistentData().putBoolean("CityRuneVictory", true);
                loot.invoke(ash, level, source, true);
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(3));
                h.assertTrue(drops.stream().filter(drop -> drop.getItem().is(MDKCosmetic.RUNE_T2.get()))
                                .mapToInt(drop -> drop.getItem().getCount()).sum() == 5, "Defeating the city's colossus must give five tier-two runes");
                h.assertTrue(drops.stream().filter(drop -> drop.getItem().is(MDKCosmetic.CHARGED_POWER_ESSENCE.get()))
                                .mapToInt(drop -> drop.getItem().getCount()).sum() == 1, "Exactly one coin must drop");
                h.assertTrue(drops.stream().anyMatch(drop -> drop.getItem().is(MDKCosmetic.COLLECTOR_PICKAXE.get())) == lucky,
                        "Multitool reward must switch precisely at the two percent boundary");
                drops.forEach(ItemEntity::discard);
            }
            var guardLoot = method(AshSoldier.class, "dropCustomDeathLoot", ServerLevel.class, DamageSource.class, boolean.class);
            for (var type : List.of(EncounterActors.ASH_SENTRY, EncounterActors.ASH_PATROL)) {
                var guard = type.get().create(level);
                guard.setPos(at);
                guard.getRandom().setSeed(5781L);
                guardLoot.invoke(guard, level, source, true);
                h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(3)).isEmpty(),
                        "Ash soldiers spawned outside a city must not drop progression runes");
                guard.configure(BlockPos.containing(at));
                for (long seed : new long[]{5781L, 7847L}) {
                    int roll = RandomSource.create(seed).nextInt(10_000);
                    h.assertTrue(roll == (seed == 5781L ? 0 : 1), "Fixture must straddle the rare rune roll");
                    guard.getRandom().setSeed(seed);
                    guardLoot.invoke(guard, level, source, true);
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(3));
                    h.assertTrue(drops.stream().allMatch(drop -> drop.getItem().is(MDKCosmetic.RUNE_T2.get()))
                                    && drops.stream().mapToInt(drop -> drop.getItem().getCount()).sum() == (roll == 0 ? 1 : 0),
                            "Both city soldier types must give exactly one tier-two rune on roll zero out of 10000");
                    drops.forEach(ItemEntity::discard);
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
        h.succeed();
    }

    private static long nearRewardCutoff(boolean fromBelow) {
        for (long seed = 0; seed < 100000; seed++) {
            float roll = RandomSource.create(seed).nextFloat();
            if (fromBelow ? roll >= .0198f && roll < .02f : roll >= .02f && roll < .0202f) return seed;
        }
        throw new AssertionError("Expected a deterministic loot seed next to the two percent cutoff");
    }

    private static void checkArsenal(GameTestHelper h, int tier, int perPhase) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(3, 145, 3));
        var origin = Vec3.atBottomCenterOf(center);
        var boss = (tier == 2 ? EncounterActors.ASH_COLOSSUS : EncounterActors.RIFT_ARCHON).get().create(level);
        boss.configure(center);
        boss.setPos(origin);
        ServerPlayer first = CombatPlayerFactory.create(level, UUID.randomUUID(), "encounter-one");
        ServerPlayer second = CombatPlayerFactory.create(level, UUID.randomUUID(), "encounter-two");
        ServerPlayer dodge = CombatPlayerFactory.create(level, UUID.randomUUID(), "encounter-dodge");
        ServerPlayer creative = CombatPlayerFactory.create(level, UUID.randomUUID(), "encounter-creative");
        first.setGameMode(GameType.SURVIVAL);
        second.setGameMode(GameType.SURVIVAL);
        dodge.setGameMode(GameType.SURVIVAL);
        creative.setGameMode(GameType.CREATIVE);
        var difficulty = level.getDifficulty();
        HashSet<Integer> moves = new HashSet<>();
        try {
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            var begin = method(EncounterBoss.class, "begin", ServerLevel.class, EncounterAttack.class, ServerPlayer.class);
            var hazards = method(EncounterBoss.class, "hazards", EncounterAttack.class, int.class);
            var hit = method(EncounterBoss.class, "hit", ServerLevel.class, EncounterAttack.class, List.class);
            var nearby = EncounterBoss.class.getDeclaredField("nearby");
            nearby.setAccessible(true);
            nearby.set(boss, List.of(first, second, dodge, creative));
            var grace = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            grace.setAccessible(true);
            for (var player : List.of(first, second, dodge, creative)) grace.setInt(player, 0);
            for (int phase = 1; phase <= 3; phase++) {
                var list = EncounterAttack.forPhase(tier, phase);
                h.assertTrue(list.size() == perPhase, "Every phase must contain " + perPhase + " attacks");
                for (var move : list) {
                    h.assertTrue(moves.add(move.id()) && EncounterAttack.byId(move.id()) == move, "Every move must have its own synchronized clip ID");
                    first.setPos(origin.add(0, 0, 6));
                    second.setPos(origin.add(.25, 0, 6));
                    dodge.setPos(origin.add(0, 13, 12));
                    creative.setPos(first.position());
                    begin.invoke(boss, level, move, first);
                    // This participant was marked too and deliberately steps outside the warned location before the hit.
                    dodge.setPos(origin.add(0, -8, 12));
                    h.assertTrue(boss.actionId() == move.id() && boss.actionAge() == 0, "The server starts the synchronized telegraph");
                    for (int tick = 0; tick < move.duration(); tick++) {
                        int pulse = move.pulse(tick);
                        if (tick < move.windup()) h.assertTrue(pulse == -1, "A telegraph may not deal early damage");
                        if (pulse < 0) continue;
                        List<?> shapes = (List<?>) hazards.invoke(boss, move, pulse);
                        Vec3 inside = insideFirstShape(shapes.getFirst());
                        for (var player : List.of(first, second, dodge, creative)) {
                            player.setHealth(player.getMaxHealth());
                            player.invulnerableTime = 0;
                        }
                        first.setPos(inside);
                        second.setPos(inside.add(.06, 0, .06));
                        creative.setPos(inside);
                        hit.invoke(boss, level, move, shapes);
                        h.assertTrue(first.getHealth() < first.getMaxHealth() && second.getHealth() < second.getMaxHealth(),
                                move + " pulse " + pulse + " must apply damage to both players inside its warning");
                        h.assertTrue(dodge.getHealth() == dodge.getMaxHealth() && creative.getHealth() == creative.getMaxHealth(),
                                move + " must spare the safe player and creative observer");
                    }
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        } finally {
            level.getServer().setDifficulty(difficulty, true);
        }
        h.assertTrue(moves.size() == perPhase * 3, "Distinct move count changed");
        h.succeed();
    }

    private static Vec3 insideFirstShape(Object shape) throws ReflectiveOperationException {
        var type = shape.getClass();
        Vec3 origin = (Vec3) method(type, "origin").invoke(shape);
        Vec3 facing = (Vec3) method(type, "facing").invoke(shape);
        double range = (Double) method(type, "reach").invoke(shape);
        double width = (Double) method(type, "width").invoke(shape);
        var pattern = (EncounterAttack.Pattern) method(type, "pattern").invoke(shape);
        return origin.add(facing.scale(pattern == EncounterAttack.Pattern.RING ? range - width * .5 : range * .35));
    }

    private static Method method(Class<?> owner, String name, Class<?>... args) throws NoSuchMethodException {
        var target = owner.getDeclaredMethod(name, args);
        target.setAccessible(true);
        return target;
    }
}

