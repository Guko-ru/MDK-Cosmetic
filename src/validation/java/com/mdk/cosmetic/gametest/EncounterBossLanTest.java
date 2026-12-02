package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.city.CityHumanoid;
import com.mdk.cosmetic.city.CityRegistry;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.progression.AshSoldier;
import com.mdk.cosmetic.progression.EncounterActors;
import com.mdk.cosmetic.progression.EncounterAttack;
import com.mdk.cosmetic.progression.EncounterBoss;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

final class EncounterBossLanTest {
    private static final String GUEST = "EncounterPeer";
    private static final BlockPos FLOOR = new BlockPos(0, 122, 0);
    private static final EncounterAttack[] OPENERS = {EncounterAttack.CROWN_VOLLEY, EncounterAttack.MARKET_SEAL};
    private static final UUID[] BOSSES = {new UUID(53700914, 2), new UUID(53647328, 3)};
    private static final UUID CITY_CHARGER = new UUID(53700914, 4);

    private EncounterBossLanTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_ENCOUNTER_BOSS_LAN"))) return false;
        return LanClientFixture.runIfRequested(context, "MDK_ENCOUNTER_BOSS_LAN", "shipLanClient", "encounter-boss-lan",
                GUEST, EncounterBossLanTest::initialize, EncounterBossLanTest::host, EncounterBossLanTest::guest);
    }

    private static void initialize(LegacyClientContext.Server server) {
        server.runOnServer(mc -> {
            var level = mc.overworld();
            mc.setDifficulty(Difficulty.NORMAL, true);
            for (int x = -34; x <= 34; x++) for (int z = -34; z <= 34; z++) {
                var state = x % 5 == 0 || z % 5 == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_DEEPSLATE;
                level.setBlockAndUpdate(FLOOR.offset(x, -1, z), state.defaultBlockState());
            }
            stage(mc.getPlayerList().getPlayers().getFirst(), .5);
        });
    }

    private static void stage(ServerPlayer player, double lane) {
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.setHealth(player.getMaxHealth());
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(lane, FLOOR.getY(), -9.5, (float) Math.toDegrees(Math.atan2(lane - .5, 10)), -9);
    }

    private static void host(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        fixture.await(context, "other Minecraft client joined and is visible", mc -> mc.getConnection().getPlayerInfo(GUEST) != null);
        server.runOnServer(mc -> stage(mc.getPlayerList().getPlayerByName(GUEST), 4.5));
        for (int site = 0; site < BOSSES.length; site++) {
            final int index = site;
            UUID identity = BOSSES[index];
            var attack = OPENERS[index];
            fixture.await(context, "guest reached the encounter floor", mc -> fixture.has("ready-" + index));
            server.runOnServer(mc -> {
                var level = mc.overworld();
                if (index == 0) {
                    var patrol = EncounterActors.ASH_PATROL.get().create(level);
                    patrol.configure(FLOOR);
                    patrol.setPos(Vec3.atBottomCenterOf(FLOOR.offset(5, 5, 4)));
                    patrol.setNoAi(true);
                    level.addFreshEntity(patrol);
                }
                var type = index == 0 ? EncounterActors.ASH_COLOSSUS : EncounterActors.RIFT_ARCHON;
                var boss = type.get().create(level);
                boss.setUUID(identity);
                boss.configure(FLOOR);
                boss.setPos(Vec3.atBottomCenterOf(FLOOR));
                if (!level.addFreshEntity(boss)) throw new AssertionError("Could not spawn boss " + index);
            });
            fixture.signal("summoned-" + index);
            proveAttack(context, fixture, index, "host");
            fixture.await(context, "guest confirmed damage from the same boss action", mc -> fixture.has("hurt-" + index));
            server.runOnServer(mc -> {
                var boss = (EncounterBoss) mc.overworld().getEntity(identity);
                var players = mc.getPlayerList().getPlayers();
                if (players.stream().anyMatch(p -> p.getHealth() >= p.getMaxHealth()))
                    throw new AssertionError(attack + " did not damage both real players on the server");
                for (var player : players) player.setHealth(player.getMaxHealth());
                boss.setHealth(boss.getMaxHealth() * .5f);
            });
            fixture.await(context, "host sees the half-health phase", mc -> phase(mc, identity, 2));
            fixture.await(context, "guest sees the half-health phase", mc -> fixture.has("phase-two-" + index));
            server.runOnServer(mc -> {
                var boss = (EncounterBoss) mc.overworld().getEntity(identity);
                boss.setHealth(boss.getMaxHealth() * .16f);
            });
            fixture.await(context, "host sees the endangered phase", mc -> phase(mc, identity, 3));
            fixture.await(context, "guest sees the endangered phase", mc -> fixture.has("phase-three-" + index));
            server.runOnServer(mc -> {
                for(var player:mc.getPlayerList().getPlayers()) {
                    player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(250);
                    player.setHealth(250);
                }
            });
            final long[] tick = {0,0,0};
            server.runOnServer(mc -> tick[1]=mc.overworld().getGameTime());
            String[] observed={""};
            long deadline=System.nanoTime()+java.time.Duration.ofMinutes(2).toNanos();
            while(tick[0]==0 && tick[2]<440 && System.nanoTime()<deadline) {
                context.waitTicks(5);
                server.runOnServer(mc -> {
                    var subject=(EncounterBoss)mc.overworld().getEntity(identity);
                    tick[0]=subject.lastCombatBlink();
                    tick[2]=mc.overworld().getGameTime()-tick[1];
                    observed[0]="ticks="+tick[2]+" boss="+subject.position()+" target="+subject.getTarget()+" players="+mc.getPlayerList().getPlayers().stream().map(p->p.position().toString()).toList();
                });
            }
            if (tick[0]==0) throw new AssertionError("Combat blink missing for "+identity+" "+observed[0]);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BOSS_BLINK_OK entity={} tick={}",identity,tick[0]);
            server.runOnServer(mc -> {
                var level = mc.overworld();
                level.getEntity(identity).discard();
                for (var player : mc.getPlayerList().getPlayers()) stage(player, player.getScoreboardName().equals(GUEST) ? 4.5 : .5);
            });
            fixture.signal("cleared-" + index);
        }
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ENCOUNTER_BOSS_LAN_OK both animated models, armed T2 patrol, both shared damage pulses and phases 1–3 at both clients; {}",
                fixture.log());
        cityCharge(context,server,fixture,"host");
    }

    private static void guest(LegacyClientContext context, LanClientFixture fixture) {
        for (int index = 0; index < BOSSES.length; index++) {
            final int site = index;
            fixture.await(context, "survival player at the combat floor", mc -> mc.level != null && mc.player != null
                    && mc.player.onGround() && Math.abs(mc.player.getY() - FLOOR.getY()) < .05
                    && Math.abs(mc.player.getZ() + 9.5) < .16 && !mc.player.getAbilities().instabuild);
            fixture.signal("ready-" + site);
            fixture.await(context, "host spawned the right encounter", mc -> fixture.has("summoned-" + site));
            proveAttack(context, fixture, site, "guest");
            fixture.signal("hurt-" + site);
            fixture.await(context, "other client sees the half-health phase", mc -> phase(mc, BOSSES[site], 2));
            fixture.signal("phase-two-" + site);
            fixture.await(context, "other client sees the endangered phase", mc -> phase(mc, BOSSES[site], 3));
            fixture.signal("phase-three-" + site);
            fixture.await(context, "boss removed before the next trial", 140, mc -> fixture.has("cleared-" + site)
                    && boss(mc, BOSSES[site]) == null);
        }
        cityCharge(context,null,fixture,"guest");
        fixture.await(context, "server verified the full test", mc -> fixture.has("finished"));
    }

    private static void cityCharge(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture, String role) {
        var footsteps = new AtomicInteger();
        var openCharge = new AtomicInteger();
        Consumer<PlaySoundSourceEvent> audio = event -> {
            SoundInstance sound = event.getSound();
            if (!sound.getLocation().getNamespace().equals("mdkcosmetic") || sound.getVolume() <= 0
                    || sound.getAttenuation() != SoundInstance.Attenuation.LINEAR || sound.isRelative()) return;
            if (sound.getLocation().getPath().equals("armored_step")) footsteps.incrementAndGet();
            if (sound.getLocation().getPath().equals("charge")) openCharge.incrementAndGet();
        };
        // Start in audible range of both real players. The default sound distance is 16 blocks.
        BlockPos start = FLOOR.south(2);
        context.runOnClient(mc -> {
            if (mc.getCameraEntity()!=mc.player) throw new AssertionError("Audio check needs the player's own ears");
            NeoForge.EVENT_BUS.addListener(audio);
        });
        try {
            fixture.signal(role + "-city-listening");
            if (server != null) {
                fixture.await(context,"other listener is ready",mc->fixture.has("guest-city-listening"));
                server.runOnServer(mc->{
                    var level=mc.overworld();
                    var target=mc.getPlayerList().getPlayerByName(fixture.read("host"));
                    var city=CityRegistry.BOSS.get().create(level);
                    city.setUUID(CITY_CHARGER);
                    city.assign(FLOOR,null);
                    city.setPos(Vec3.atBottomCenterOf(start));
                    level.addFreshEntity(city);
                    city.hear(target.position(),target);
                });
            }
            fixture.await(context,role + " sees a live T1 charge and moving model",mc->{
                for (var entity : mc.level.entitiesForRendering()) {
                    if (entity instanceof CityHumanoid city && entity.getUUID().equals(CITY_CHARGER)
                            && city.action()==CityHumanoid.CHARGE && city.getZ()<start.getZ()-1) return true;
                }
                return false;
            });
            fixture.await(context,role + " receives the charge and spatial footfalls on an audio channel",
                    mc -> footsteps.get()>=2 && openCharge.get()>=1);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_T1_CLIENT_SOUND role={} charge={} spatialFootfalls={}",role,openCharge,footsteps);
            context.takeScreenshot("shard-colossus-rush-" + role);
            fixture.signal(role+"-city-heard");
            if (server != null) {
                fixture.await(context,"both clients recorded the charge",mc->fixture.has("guest-city-heard"));
                server.runOnServer(mc->mc.overworld().getEntity(CITY_CHARGER).discard());
            }
        } finally {
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_T1_AUDIO_COUNTERS role={} charge={} spatialFootfalls={}",role,openCharge,footsteps);
            context.runOnClient(mc->NeoForge.EVENT_BUS.unregister(audio));
        }
    }

    private static void pointCamera(Entity marker,Vec3 eye,Vec3 focus) {
        Vec3 look=focus.subtract(eye);
        marker.setPos(eye.x,eye.y,eye.z);
        marker.setYRot((float)Math.toDegrees(Math.atan2(-look.x,look.z)));
        marker.setXRot((float)-Math.toDegrees(Math.atan2(look.y,look.horizontalDistance())));
        marker.setOldPosAndRot();
    }

    private static void proveAttack(LegacyClientContext context, LanClientFixture fixture, int index, String role) {
        var attack = OPENERS[index];
        var id = BOSSES[index];
        fixture.await(context, role + " renders the first deterministic attack " + attack, mc -> {
            var boss = boss(mc, id);
            if (boss == null || boss.phase() != 1 || boss.actionId() != attack.id() || boss.actionAge() < Math.max(3, attack.windup() - 7)
                    || mc.screen != null) return false;
            var renderer = mc.getEntityRenderDispatcher().getRenderer(boss);
            if (!renderer.getTextureLocation(boss).getPath().equals("textures/entity/" + (index == 0 ? "ash_colossus" : "rift_archon") + ".png"))
                return false;
            return index != 0 || mc.level.players().size() == 2 && patrolObserved(mc);
        });
        context.runOnClient(mc -> mc.getToasts().clear());
        encounterPortrait(context, id, "encounter-" + (index == 0 ? "colossus" : "archon") + "-" + role,
                role.equals("host") ? -1.16 : 1.54);
        fixture.await(context, role + " receives the real marked-area damage", mc -> mc.player.getHealth() < mc.player.getMaxHealth());
    }

    private static void encounterPortrait(LegacyClientContext context, UUID identity, String name, double side) {
        Entity[] camera = new Entity[1];
        boolean previousHud=context.computeOnClient(mc -> mc.options.hideGui);
        context.runOnClient(mc -> {
            var subject = boss(mc, identity);
            if (subject == null) throw new AssertionError("Boss disappeared during pose capture");
            camera[0] = mc.getCameraEntity();
            mc.options.hideGui=true;
            mc.gui.getChat().clearMessages(true);
            var marker = EntityType.MARKER.create(mc.level);
            if (marker == null) throw new AssertionError("Test camera could not be created");
            Vec3 forward = Vec3.directionFromRotation(0, subject.yBodyRot);
            Vec3 right = new Vec3(forward.z, 0, -forward.x);
            Vec3 eye = subject.position().add(0, 2.32, 0).add(forward.scale(8)).add(right.scale(side));
            pointCamera(marker,eye,subject.position().add(0,2.46,0));
            mc.setCameraEntity(marker);
        });
        try {
            context.waitTicks(2);
            context.takeScreenshot(name);
        } finally {
            context.runOnClient(mc -> {mc.setCameraEntity(camera[0]);mc.options.hideGui=previousHud;});
        }
    }

    private static boolean patrolObserved(Minecraft mc) {
        for (var entity : mc.level.entitiesForRendering()) {
            if (entity instanceof AshSoldier patrol && patrol.isPatrol() && patrol.isNoGravity()
                    && patrol.getItemBySlot(EquipmentSlot.CHEST).is(CollectorArmorTiers.piece(2, EquipmentSlot.CHEST))) return PatrolArmorProbe.verify(mc,patrol);
        }
        return false;
    }

    private static boolean phase(Minecraft mc, UUID identity, int expected) {
        var boss = boss(mc, identity);
        return boss != null && boss.phase() == expected && boss.actionId() == -1;
    }

    private static EncounterBoss boss(Minecraft mc, UUID identity) {
        if (mc.level != null) for (var entity : mc.level.entitiesForRendering()) {
            if (entity instanceof EncounterBoss boss && identity.equals(boss.getUUID())) return boss;
        }
        return null;
    }
}

