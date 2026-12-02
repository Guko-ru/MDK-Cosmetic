package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.endcity.ArchonCitizen;
import com.mdk.cosmetic.endcity.ArchonCityPiece;
import com.mdk.cosmetic.endcity.EndCityRegistry;
import com.mdk.cosmetic.progression.EncounterActors;
import com.mojang.authlib.GameProfile;
import java.util.LinkedHashSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_end_city_validation")
@PrefixGameTestTemplate(false)
public final class EndCityGameTests {
    public record Stage(BlockPos center, ArchonCitizen merchant, ArchonCitizen guard) {}

    public static Stage stage(ServerLevel level, BlockPos center) {
        var piece = EndCityRegistry.pieceForAdmin(center);
        placeChunk(level,piece,center);
        placeChunk(level,piece,center.offset(-5,0,3));
        placeChunk(level,piece,center.offset(5,0,3));
        EndCityRegistry.registerAdminCity(level,center);
        var merchant = spawn(level,center,center.offset(-5,0,3),5);
        var guard = spawn(level,center,center.offset(5,0,3),16);
        return new Stage(center,merchant,guard);
    }

    private static ArchonCitizen spawn(ServerLevel level, BlockPos center, BlockPos spot, int post) {
        var citizen = EndCityRegistry.CITIZEN.get().create(level);
        if (citizen == null) throw new IllegalStateException("Could not create citizen");
        call(ArchonCitizen.class,"assign",new Class<?>[]{BlockPos.class,int.class},citizen,center,post);
        citizen.moveTo(spot.getX()+.5,spot.getY(),spot.getZ()+.5,180,0);
        citizen.setNoAi(true);
        if (!level.addFreshEntity(citizen)) throw new IllegalStateException("Could not add citizen");
        return citizen;
    }

    private static void placeChunk(ServerLevel level, ArchonCityPiece piece, BlockPos point) {
        var pos = new ChunkPos(point);
        level.getChunk(pos.x,pos.z);
        var clip = new BoundingBox(pos.getMinBlockX(),level.getMinBuildHeight(),pos.getMinBlockZ(),
                pos.getMaxBlockX(),level.getMaxBuildHeight()-1,pos.getMaxBlockZ());
        piece.postProcess(level,level.structureManager(),level.getChunkSource().getGenerator(),level.random,clip,pos,piece.center());
    }

    @GameTest(templateNamespace = "mdkcosmetic_end_city_validation", template = "empty")
    public static void archonMarketUsesPurifiedCoins(GameTestHelper test) {
        for (var role : ArchonCitizen.Role.values()) {
            var citizen = EndCityRegistry.CITIZEN.get().create(test.getLevel());
            test.assertTrue(citizen != null,"Citizen type creates");
            citizen.setRole(role);
            call(ArchonCitizen.class,"equip",new Class<?>[0],citizen);
            test.assertTrue(CollectorArmorTiers.fullSet(citizen,3),"Every role wears the full Archon set");
            test.assertFalse(citizen.getOffers().isEmpty(),"Each local offers useful goods");
            for (var offer : citizen.getOffers()) {
                var coins = new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),offer.getBaseCostA().getCount());
                var emeralds = new ItemStack(Items.EMERALD,coins.getCount());
                test.assertFalse(offer.take(emeralds,ItemStack.EMPTY),"Emeralds cannot pay a market offer");
                test.assertTrue(!offer.getResult().isEmpty() && offer.take(coins,ItemStack.EMPTY) && coins.isEmpty(),
                        "Exact purified coin price buys the displayed good");
            }
        }
        test.succeed();
    }


    @GameTest(templateNamespace = "mdkcosmetic_end_city_validation", template = "empty")
    public static void archonCityWritesOnlyInItsCurrentChunk(GameTestHelper test) {
        var level = test.getLevel();
        var original = test.absolutePos(BlockPos.ZERO);
        var center = new BlockPos((original.getX() >> 4)*16+8,112,(original.getZ() >> 4)*16+8);
        var piece = EndCityRegistry.pieceForAdmin(center);
        var marker = center.offset(9,-1,0);
        level.setBlockAndUpdate(marker,Blocks.GOLD_BLOCK.defaultBlockState());
        placeChunk(level,piece,center);
        test.assertTrue(level.getBlockState(center.below()).is(Blocks.AMETHYST_BLOCK),"Meet in the central arena");
        test.assertTrue(level.getBlockState(marker).is(Blocks.GOLD_BLOCK),"No writes in a neighbouring chunk");
        placeChunk(level,piece,marker);
        test.assertFalse(level.getBlockState(marker).is(Blocks.GOLD_BLOCK),"The next chunk places its own plaza");
        var orchard = center.offset(31+7,0,-73-4);
        placeChunk(level,piece,orchard);
        test.assertTrue(level.getBlockState(orchard).is(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(EndCityRegistry.id("paperbark_log"))),
                "A real registered mod tree appears in the orchard");
        test.succeed();
    }

    @GameTest(templateNamespace = "mdkcosmetic_end_city_validation", template = "empty", timeoutTicks = 220)
    public static void archonCivicDistrictsHaveConnectedArchitecture(GameTestHelper test) {
        var level = test.getLevel();
        var anchor = test.absolutePos(BlockPos.ZERO);
        var center = new BlockPos((anchor.getX() >> 4) * 16 + 8, 120, (anchor.getZ() >> 4) * 16 + 8);
        var piece = EndCityRegistry.pieceForAdmin(center);
        var tower = center.offset(73, 0, 73);
        var stairs = center.offset(40, 0, 61);
        var market = center.offset(-31, 0, -31);
        var loaded = new LinkedHashSet<ChunkPos>();
        for (var area : java.util.List.of(tower, stairs, market)) for (int dx = -7; dx <= 7; dx++)
            for (int dz = -7; dz <= 12; dz++) {
                var position = area.offset(dx, 0, dz);
                if (loaded.add(new ChunkPos(position))) placeChunk(level, piece, position);
            }
        int blocks = 0;
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++)
            if (level.getBlockState(tower.offset(dx, 40, dz)).is(Blocks.PURPUR_BLOCK)) blocks++;
        test.assertTrue(blocks > 100, "Real End tower crown has a continuous terrace slab");

        for (int climb = 1; climb <= 40; climb++) {
            var rung = tower.offset(0, climb, 1);
            test.assertTrue(level.getBlockState(rung).is(Blocks.LADDER) &&
                    level.getBlockState(rung.north()).is(Blocks.PURPUR_PILLAR), "Rungs are continuous and backed by a pillar");
        }
        test.assertTrue(level.getBlockState(tower.offset(0, 41, 1)).isAir(),
                "Roof leaves headroom at the top of the ladder");
        for (int step = 0; step < 12; step++) {
            var at = stairs.offset(0, step, step);
            var tread = level.getBlockState(at);
            test.assertTrue(tread.is(Blocks.PURPUR_STAIRS) && tread.getValue(
                    net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)
                    == net.minecraft.core.Direction.SOUTH, "The arcade has a full run of facing stairs");
            test.assertTrue(level.getBlockState(at.above()).isAir() && level.getBlockState(at.above(2)).isAir(),
                    "The stair clearance is large enough to walk underneath");
        }
        var deck = level.getBlockState(center.offset(40, 12, 73));
        test.assertTrue(deck.is(Blocks.PURPUR_BLOCK) || deck.is(Blocks.END_STONE_BRICKS),
                "The stairs lead onto the bridge deck");
        for (int x = 65; x <= 69; x++)
            test.assertTrue(level.getBlockState(center.offset(x, 13, 73)).isAir()
                    && level.getBlockState(center.offset(x, 14, 73)).isAir(),
                    "The bridge actually passes through an open doorway in the tower wall");
        test.assertTrue(level.getBlockState(market.offset(2, 4, 3)).is(Blocks.PURPLE_WOOL)
                && level.getBlockState(market.offset(2, 0, 3)).is(Blocks.PURPUR_SLAB)
                && level.getBlockState(market.offset(0, 0, 3)).isAir(), "Canopies shade counters with an open trading aisle");
        test.succeed();
    }

    @GameTest(templateNamespace = "mdkcosmetic_end_city_validation", template = "empty", timeoutTicks = 220)
    public static void archonWorkersAndGuardsFollowTheirRoutes(GameTestHelper test) {
        var level = test.getLevel();
        var center = test.absolutePos(new BlockPos(0,118,0));
        var piece = EndCityRegistry.pieceForAdmin(center);
        var forge = center.offset(-31,0,-73);
        var gate = center.offset(0,0,-92);
        var workerStart = forge.offset(5,0,2);
        var forced = new LinkedHashSet<ChunkPos>();
        for (var point : new BlockPos[]{workerStart, forge.offset(-5,0,2), forge.south(6), gate,
                gate.south(6), gate.south(4).east(8), gate.south(4).west(8)}) {
            var chunk = new ChunkPos(point);
            if (forced.add(chunk)) {
                level.setChunkForced(chunk.x,chunk.z,true);
                placeChunk(level,piece,point);
            }
        }
        var worker = spawn(level,center,workerStart,1);
        var guard = spawn(level,center,gate,16);
        worker.setNoAi(false);
        guard.setNoAi(false);
        var seen = new boolean[3];
        test.succeedWhen(() -> {
            seen[0] |= worker.swinging;
            seen[1] |= worker.position().distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(workerStart)) > 1.2;
            seen[2] |= guard.position().distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(gate)) > 1.2;
            test.assertTrue(worker.isAlive() && guard.isAlive(),"Worker " + worker.position() + " " + worker.getRemovalReason()
                    + " and guard " + guard.position() + " " + guard.getRemovalReason() + " must stay in the loaded city");
            test.assertTrue(seen[0] && seen[1] && seen[2],"Observe both paths and a visible artisan work swing");
            worker.discard();
            guard.discard();
            for (var chunk : forced) level.setChunkForced(chunk.x,chunk.z,false);
        });
    }

    @GameTest(templateNamespace = "mdkcosmetic_end_city_validation", template = "empty", timeoutTicks = 55)
    public static void archonSiegeIsSharedAndPersistent(GameTestHelper test) {
        var level = test.getLevel();
        var center = test.absolutePos(new BlockPos(0,72,0));
        var stage = stage(level,center);
        var attacker = FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"archon_qa"));
        attacker.setPos(center.getX()+.5,center.getY(),center.getZ()+.5);
        var loadedLater = stage.guard().saveWithoutId(new CompoundTag());
        test.succeedWhen(() -> {
            update(level,center);
            var defenders = level.getEntities(EncounterActors.RIFT_ARCHON.get(),
                    AABB.of(EndCityRegistry.pieceForAdmin(center).getBoundingBox()),e -> e.isAlive());
            test.assertTrue(defenders.size() == 1,"Exactly one living ruler resides in the city");
            var boss=defenders.getFirst();
            test.assertTrue(EndCityRegistry.peaceful(boss,level),"The ruling Archon is neutral");
            stage.merchant().hurt(level.damageSources().playerAttack(attacker),3);
            test.assertTrue(stage.merchant().isAlive() && stage.guard().isAlive() && boss.getTarget()==attacker,
                    "Citizens survive the assault and the ruler joins their defence");
            var before=savedCity(level,center);
            test.assertTrue(before.getUUID("Boss").equals(boss.getUUID()) && !before.getBoolean("Defeated"),"The same ruler remains");
            boss.kill();
            test.assertTrue(savedCity(level,center).getBoolean("Defeated"),"Victory retires the city");
            stage.guard().discard();
            var later=EndCityRegistry.CITIZEN.get().create(level);
            later.load(loadedLater);
            test.assertFalse(level.addFreshEntity(later),"A defeated city cannot reload a resident");
        });
    }

    private static void update(ServerLevel level, BlockPos center) {
        call(EndCityRegistry.class,"update",new Class<?>[]{ServerLevel.class,BlockPos.class},null,level,center);
    }

    private static CompoundTag savedCity(ServerLevel level, BlockPos center) {
        try {
            Class<?> dataClass = Class.forName("com.mdk.cosmetic.endcity.EndCityData");
            var data = (SavedData) call(dataClass,"get",new Class<?>[]{ServerLevel.class},null,level);
            return data.save(new CompoundTag(),level.registryAccess()).getList("Cities",10).stream()
                    .map(CompoundTag.class::cast).filter(c -> c.getLong("Center") == center.asLong()).findFirst().orElseThrow();
        } catch (ClassNotFoundException error) {
            throw new AssertionError(error);
        }
    }

    private static Object call(Class<?> owner, String name, Class<?>[] signature, Object target, Object... args) {
        try {
            var method = owner.getDeclaredMethod(name,signature);
            method.setAccessible(true);
            return method.invoke(target,args);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }
}
