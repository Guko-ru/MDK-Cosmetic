package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.city.CityHumanoid;
import com.mdk.cosmetic.city.CityRegistry;
import com.mdk.cosmetic.progression.ActorSounds;
import com.mdk.cosmetic.progression.EncounterActors;
import com.mdk.cosmetic.progression.EncounterBoss;
import com.mdk.cosmetic.progression.ExpeditionAdmin;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.LoggerFactory;

@GameTestHolder("mdkcosmetic_combat_validation")
@PrefixGameTestTemplate(false)
public final class EncounterPressureTests {
    @GameTest(template="automation_empty")
    public static void frontalDefenseHasAnOpeningBehindEachBoss(GameTestHelper test) {
        var level=test.getLevel();
        var at=test.absolutePos(new BlockPos(2,275,2));
        var player=opponent(test,at.south(3));
        for (boolean winged : new boolean[]{false,true}) {
            var boss=(winged ? EncounterActors.RIFT_ARCHON : EncounterActors.ASH_COLOSSUS).get().create(level);
            player.setPos(Vec3.atBottomCenterOf(at.south(3)));
            boss.configure(at);
            boss.setPos(Vec3.atBottomCenterOf(at));
            level.addFreshEntity(boss);
            var cast=winged ? "rift_archon/attack/wing_pass" : "ash_colossus/attack/iron_cleave";
            test.assertTrue(ExpeditionAdmin.invoke(player,ExpeditionAdmin.operation(cast)).success(),"Begin the specified windup");
            var blow=level.damageSources().playerAttack(player);
            boss.hurt(blow,10);
            float front=boss.getMaxHealth()-boss.getHealth();
            double step=boss.getDeltaMovement().horizontalDistance();
            boss.setHealth(boss.getMaxHealth());
            boss.invulnerableTime=0;
            player.setPos(Vec3.atBottomCenterOf(at.north(3)));
            boss.hurt(blow,10);
            float rear=boss.getMaxHealth()-boss.getHealth();
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BOSS_DEFENSE winged={} frontalDamage={} rearDamage={} impulse={}",winged,front,rear,step);
            test.assertTrue(front>0 && rear>front*1.4 && (!winged || step>.75),
                    "Early frontal damage is reduced with a visible archon sidestep; the rear remains vulnerable");
            boss.discard();
        }
        player.discard();
        test.succeed();
    }
    @GameTest(template="automation_empty",timeoutTicks=120)
    public static void shardColossusChargesAndBroadcastsFootfalls(GameTestHelper test) { cityCharge(test,true); }
    @GameTest(template="automation_empty",timeoutTicks=120)
    public static void shardGuardLungesAndBroadcastsFootfalls(GameTestHelper test) { cityCharge(test,false); }

    private static void cityCharge(GameTestHelper test, boolean heavy) {
        var level = test.getLevel();
        var at = test.absolutePos(new BlockPos(2,heavy ? 82 : 112,2));
        for (var tile : BlockPos.betweenClosed(at.offset(-3,-1,-3),at.offset(25,-1,3)))
            level.setBlockAndUpdate(tile,Blocks.BEDROCK.defaultBlockState());
        var target = opponent(test,at.east(heavy ? 18 : 11));
        var actor = (heavy ? CityRegistry.BOSS : CityRegistry.GUARD).get().create(level);
        actor.setPos(Vec3.atBottomCenterOf(at));
        actor.assign(at,target);
        if (heavy) actor.hear(target.position(),target);
        level.addFreshEntity(actor);
        int[] phases = {0,0};
        double[] motion = {0,0,actor.getX()};
        Consumer<PlayLevelSoundEvent.AtPosition> record = sound -> {
            if (sound.getSound() != null && sound.getSound().value() == ActorSounds.STEP.get()
                    && sound.getPosition().distanceToSqr(actor.position()) < 4) {
                phases[1]++;
            }
        };
        NeoForge.EVENT_BUS.addListener(record);
        test.onEachTick(() -> {
            double speed = Math.abs(actor.getX() - motion[2]);
            if (actor.action() == CityHumanoid.CHARGE) {
                phases[0]++;
                motion[0] += speed;
                motion[1] = Math.max(motion[1],speed);
            }
            motion[2] = actor.getX();
        });
        test.runAfterDelay(70,()->{
            NeoForge.EVENT_BUS.unregister(record);
            boolean hit = target.getHealth() < target.getMaxHealth();
            actor.discard();
            target.discard();
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_T1_PRESSURE heavy={} chargeTicks={} chargeTravel={} topSpeed={} footfalls={} hit={}",
                    heavy,phases[0],motion[0],motion[1],phases[1],hit);
            test.assertTrue(phases[0]>5 && motion[0]>(heavy ? 10 : 4) && motion[1]>(heavy ? .95 : .57), "Real charge must close distance during the visible action");
            test.assertTrue(hit && phases[1]>=2,"A charge actually hits the survival player and sends spatial mod footfalls");
            test.succeed();
        });
    }

    @GameTest(template="automation_empty",timeoutTicks=1450)
    public static void ashColossusPursuesAroundAWallAndChainsAllPhases(GameTestHelper test) { expedition(test,false); }
    @GameTest(template="automation_empty",timeoutTicks=1450)
    public static void archonCrossesTheBarricadeAndChainsAllPhases(GameTestHelper test) { expedition(test,true); }

    @GameTest(template="automation_empty",timeoutTicks=190)
    public static void archonFindsSidePassageUnderCeiling(GameTestHelper test) {
        var level=test.getLevel();
        var at=test.absolutePos(new BlockPos(3,250,3));
        for (var tile : BlockPos.betweenClosed(at.offset(-4,-1,-11),at.offset(22,-1,11))) {
            level.setBlockAndUpdate(tile,Blocks.BEDROCK.defaultBlockState());
            level.setBlockAndUpdate(tile.above(8),Blocks.BEDROCK.defaultBlockState());
        }
        for (var wall : BlockPos.betweenClosed(at.offset(5,0,-3),at.offset(6,6,3)))
            level.setBlockAndUpdate(wall,Blocks.BEDROCK.defaultBlockState());
        var target=opponent(test,at.east(15));
        var boss=EncounterActors.RIFT_ARCHON.get().create(level);
        boss.configure(at);
        boss.setPos(Vec3.atBottomCenterOf(at));
        level.addFreshEntity(boss);
        double[] reached={Double.POSITIVE_INFINITY,0};
        test.onEachTick(()->{
            reached[0]=Math.min(reached[0],boss.distanceTo(target));
            reached[1]=Math.max(reached[1],Math.abs(boss.getZ()-at.getZ()-.5));
        });
        test.runAfterDelay(175,()->{
            target.discard();
            boss.discard();
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARCHON_ROOF gap={} lateral={} blink={}",reached[0],reached[1],boss.lastCombatBlink());
            test.assertTrue(boss.lastCombatBlink()==0 && reached[0]<6 && reached[1]>3.5,
                    "A low ceiling must lead the winged fighter to the side passage before teleport is available");
            test.succeed();
        });
    }

    private static void expedition(GameTestHelper test, boolean winged) {
        var level = test.getLevel();
        var at = test.absolutePos(new BlockPos(2,winged ? 200 : 155,2));
        for (var tile : BlockPos.betweenClosed(at.offset(-8,-1,-11),at.offset(28,-1,11)))
            level.setBlockAndUpdate(tile,Blocks.BEDROCK.defaultBlockState());
        for (var wall : BlockPos.betweenClosed(at.offset(5,0,-3),at.offset(6,4,3)))
            level.setBlockAndUpdate(wall,Blocks.BEDROCK.defaultBlockState());
        var target = opponent(test,at.east(14));
        var boss = (winged ? EncounterActors.RIFT_ARCHON : EncounterActors.ASH_COLOSSUS).get().create(level);
        boss.setPos(Vec3.atBottomCenterOf(at));
        boss.configure(at);
        level.addFreshEntity(boss);
        @SuppressWarnings("unchecked")
        Set<Integer>[] moves = new Set[]{new HashSet<>(),new HashSet<>(),new HashSet<>()};
        int[] rallies = new int[4];
        int[] counts = new int[4];
        int[] longest = new int[4];
        int[] time = {0,0,0};
        double[] tracking = {Double.POSITIVE_INFINITY,0,0};
        test.onEachTick(()->{
            int tick=++time[0], phase=boss.phase(), action=boss.actionId();
            if (tick <= 135) {
                tracking[0]=Math.min(tracking[0],boss.distanceTo(target));
                tracking[1]=Math.max(tracking[1],Math.abs(boss.getZ()-at.getZ()-.5));
                tracking[2]=Math.max(tracking[2],boss.getY()-at.getY());
            }
            if (action < 0) rallies[phase]++;
            if (action>0 && time[1]!=action) {
                moves[phase-1].add(action);
                if (counts[phase]++>0) longest[phase]=Math.max(longest[phase],tick-time[2]);
                time[2]=tick;
            }
            time[1]=action;
            if (tick==480 || tick==930) {
                boss.invulnerableTime=0;
                boss.hurt(level.damageSources().generic(),10000);
            }
            if (tick % 30 == 0) target.setHealth(target.getMaxHealth());
            if (tick==1380) {
                var gap = boss.distanceTo(target);
                boss.discard();
                target.discard();
                LoggerFactory.getLogger("mdkcosmetic-test").info(
                        "MDK_PHASE_PRESSURE winged={} gapBeforeBlink={} lateral={} height={} finalGap={} rallies={} seen={} longestStartGap={}",
                        winged,tracking[0],tracking[1],tracking[2],gap,rallies,moves,longest);
                test.assertTrue(tracking[0]<7.5 && (winged ? tracking[2]>4 : tracking[1]>3.4),
                        "Boss must pursue around or over the five-block barricade before its first blink");
                for (int phaseNumber=1;phaseNumber<=3;phaseNumber++)
                    test.assertTrue(moves[phaseNumber-1].size()==(winged ? 7 : 5) && longest[phaseNumber]<95,
                            "The boss naturally uses its complete phase arsenal at a responsive cadence in phase " + phaseNumber);
                test.assertTrue(rallies[2]>=12 && rallies[3]>=12 && !level.getBlockState(at.offset(5,2,0)).isAir(),
                        "Actual damage plays both transitions and pursuit preserves the barricade");
                test.succeed();
            }
        });
    }

    private static ServerPlayer opponent(GameTestHelper test, BlockPos at) {
        var player=CombatPlayerFactory.create(test.getLevel(),UUID.randomUUID(),"ArenaTarget");
        player.setGameMode(GameType.SURVIVAL);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(600);
        player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        player.setHealth(player.getMaxHealth());
        player.setPos(Vec3.atBottomCenterOf(at));
        test.getLevel().addNewPlayer(player);
        return player;
    }
}
