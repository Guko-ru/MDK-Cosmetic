package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.city.CityHumanoid;
import com.mdk.cosmetic.city.CityPayload;
import com.mdk.cosmetic.city.CityRegistry;
import com.mdk.cosmetic.client.CityClient;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;

public final class CityClientTest implements LegacyClientContext.Fixture {
    private static void emitPlayerTick(net.minecraft.server.level.ServerPlayer p) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
    }

    private static net.minecraft.world.phys.Vec3 colossusPosition(net.minecraft.client.Minecraft client) {
        for (var entity : client.level.entitiesForRendering()) {
            if (entity instanceof CityHumanoid boss && boss.isCityBoss()) return boss.position();
        }
        return null;
    }

    @Override public void runTest(LegacyClientContext c) {
        var center = new BlockPos(8, -56, 8);
        c.runOnClient(mc -> mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE));
        try (var world = c.worldBuilder().create()) {
            world.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                var level = p.serverLevel();
                level.setDayTime(1230);
                level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
                var piece = CityTestWorld.createCity(level, center);
                for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++)
                    CityTestWorld.buildChunk(level, piece, new ChunkPos(x, z));
                var entrances = piece.houseEntrances();
                if (entrances.size() != 100 || entrances.stream().distinct().count() != 100
                        || entrances.stream().anyMatch(door -> !level.getBlockState(door).is(net.minecraft.tags.BlockTags.DOORS))) {
                    throw new AssertionError("Expected 100 complete and distinct house entrances");
                }
                for (int dx = -3; dx <= 3; dx++) for (int dy = 0; dy <= 4; dy++) {
                    var opening = center.offset(dx, dy, -com.mdk.cosmetic.city.ShardCityPiece.RADIUS);
                    if (!level.getBlockState(opening).getCollisionShape(level, opening).isEmpty())
                        throw new AssertionError("Main city gate must be open");
                }
                var furnishings = java.util.Set.of(net.minecraft.world.level.block.Blocks.CRAFTING_TABLE,
                        net.minecraft.world.level.block.Blocks.FURNACE, net.minecraft.world.level.block.Blocks.BLAST_FURNACE,
                        net.minecraft.world.level.block.Blocks.SMITHING_TABLE, net.minecraft.world.level.block.Blocks.CHIPPED_ANVIL);
                long interiorKinds = BlockPos.betweenClosedStream(center.offset(-70, 0, -70), center.offset(70, 5, 70))
                        .map(pos -> level.getBlockState(pos).getBlock()).filter(furnishings::contains).distinct().count();
                if (interiorKinds < 4) throw new AssertionError("The city should contain varied functional interiors");
                p.connection.teleport(14.5, -56, 1.5, 32, 0);
                var guard = CityRegistry.GUARD.get().create(level);
                guard.equip();
                guard.setNoAi(true);
                guard.moveTo(12.5, -56, 4.5, -146, 0);
                guard.setYBodyRot(-146);
                guard.setYHeadRot(-146);
                level.addFreshEntity(guard);
            });
            c.waitFor(mc -> CityClient.mapsObscured() && mc.level.entitiesForRendering().iterator().hasNext());
            c.waitTicks(30);
            c.runOnClient(mc -> mc.getToasts().clear());
            c.waitTick();
            c.takeScreenshot("city-red-fog");
            var initialPatrolPosition = c.computeOnClient(CityClientTest::colossusPosition);
            if (initialPatrolPosition == null) throw new AssertionError("The central colossus must spawn");
            c.waitTicks(55);
            var laterPatrolPosition = c.computeOnClient(CityClientTest::colossusPosition);
            if (laterPatrolPosition == null || initialPatrolPosition.distanceToSqr(laterPatrolPosition) < 1)
                throw new AssertionError("The unprovoked colossus must continue its patrol");

            c.runOnClient(mc -> CityClient.receive(new CityPayload(0, center, true, true, 1)));
            c.waitTick();
            c.takeScreenshot("city-memory-frame");
            world.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
                    p.setItemSlot(slot, new ItemStack(CollectorArmorTiers.piece(1, slot)));
                p.inventoryMenu.broadcastFullState();
            });
            c.waitFor(mc -> !CityClient.mapsObscured());
            c.waitTicks(30);
            c.runOnClient(mc -> {
                boolean seenGuard = false, seenBoss = false;
                for (var entity : mc.level.entitiesForRendering()) {
                    if (entity instanceof CityHumanoid city) {
                        if (city.isCityBoss()) seenBoss = true; else seenGuard = true;
                    }
                }
                if (!seenGuard || !seenBoss) throw new AssertionError("Client must see both city enemies");
            });
            c.takeScreenshot("city-blue-fog-and-mobs");
            world.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
                    p.setItemSlot(slot, new ItemStack(CollectorArmorTiers.piece(2, slot)));
                p.inventoryMenu.broadcastFullState();
            });
            c.waitTicks(25);
            c.takeScreenshot("city-t2-visibility");
            world.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                p.getInventory().clearContent();
                p.inventoryMenu.broadcastFullState();
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.connection.teleport(8.5, -35, -125.5, 0, 11);
            });
            c.waitTicks(44);

            c.runOnClient(mc -> {
                mc.getToasts().clear();
                mc.gui.getChat().clearMessages(true);
                mc.options.hideGui = true;
            });
            c.waitTick();
            c.takeScreenshot("city-distant-mist");
            c.runOnClient(mc -> mc.options.hideGui = false);
            world.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.connection.teleport(8.5, -56, -98.5, 0, 0);
                p.setHealth(20);
                p.invulnerableTime = 0;
                int previous = p.tickCount;
                p.tickCount = 1000;
                try {
                    for (int i = 0; i < 59; i++) emitPlayerTick(p);
                    if (p.getHealth() != 20) throw new AssertionError("Fog must wait thirty seconds before damage");
                    emitPlayerTick(p);
                    if (p.getHealth() != 16) throw new AssertionError("Red fog should deal four damage outside the city wall");
                } finally {
                    p.tickCount = previous;
                }
            });
            c.waitFor(mc -> CityClient.mapsObscured());
            c.waitTicks(6);
        }
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHARD_CITY_CLIENT_OK: city blocks, two native renderers, red/blue/clear fog, open gate and memory frame");
    }
}
