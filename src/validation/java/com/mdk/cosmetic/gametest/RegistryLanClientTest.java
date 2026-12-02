package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAdmin;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorMemoryAccess;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorSoulStorageBlockEntity;
import com.mdk.cosmetic.CollectorVoidInstances;
import com.mdk.cosmetic.CollectorVoidPortalController;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.core.BlockPos;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.mdk.cosmetic.gametest.RegistryBlockClientTest.TARGET;

/** Multiplayer registry inventory and block placement matrix with a server and both client observers. */
final class RegistryLanClientTest {
    private static final Logger LOG = LoggerFactory.getLogger("mdkcosmetic-test");
    private static final String GUEST = "RegistryPeer";
    private static final boolean ASSEMBLIES_ONLY = "true".equalsIgnoreCase(System.getenv("MDK_REGISTRY_ASSEMBLIES_ONLY"));
    private static final boolean TRACE_PORTAL = "true".equalsIgnoreCase(System.getenv("MDK_DEBUG_VOID_PORTALS"));
    private static final List<GameType> MODES = List.of(GameType.SURVIVAL, GameType.CREATIVE);
    private static final int INVENTORY_BATCH = 36, HOTBAR_BATCH = 8, TOOL_SLOT = 8;
    private static final List<java.lang.reflect.Field> MOVEMENT_TRACE = movementTraceFields();

    private RegistryLanClientTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_REGISTRY_LAN"))) return false;
        return LanClientFixture.runIfRequested(context, "MDK_REGISTRY_LAN", "registryLanClient", "registry-lan", GUEST,
                RegistryLanClientTest::prepare, RegistryLanClientTest::host, RegistryLanClientTest::guest);
    }

    private static void prepare(LegacyClientContext.Server server) {
        server.runOnServer(mc -> {
            var world = mc.overworld();
            world.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, mc);
            world.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, mc);
            world.setDayTime(6000);
            for (int x = -2; x <= 3; x++) for (int z = -5; z <= -1; z++)
                IndustryClientTest.set(world, TARGET.offset(x, -1, z), Blocks.STONE);
            world.setDefaultSpawnPos(TARGET.offset(-1,0,-3),0);
            NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
                if (event.getEntity() instanceof ServerPlayer player)
                    LOG.warn("MDK_REGISTRY_LAN_PLAYER_DIED player={} dimension={} position={} below={} fall={} damage={}",
                            player.getScoreboardName(), player.level().dimension().location(), player.position(),
                            player.level().getBlockState(player.blockPosition().below()), player.fallDistance, event.getSource());
            });
            if (TRACE_PORTAL) {
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, (EntityTravelToDimensionEvent event) -> {
                    if (event.getEntity() instanceof ServerPlayer player)
                        LOG.info("MDK_REGISTRY_VOID_TRAVEL player={} origin={} requested={} canceled={} pos={}",
                                player.getScoreboardName(),player.level().dimension().location(),event.getDimension().location(),
                                event.isCanceled(),player.position());
                });
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (PlayerTickEvent.Post event) -> {
                    if (event.getEntity() instanceof ServerPlayer player && player.level().dimension().equals(CollectorVoidPortalController.VOID)
                            && player.tickCount % 20 == 0) {
                        var beam = beamAt(player.getX(),player.getZ());
                        var level = player.serverLevel();
                        LOG.info("MDK_REGISTRY_VOID_SERVER player={} pos={} overlap={} beamLoaded={} feet={} onGround={} cooldown={} movement={}",
                                player.getScoreboardName(),player.position(),player.getBoundingBox().intersects(new AABB(beam)),
                                level.hasChunkAt(beam),level.getBlockState(player.blockPosition()).getBlock(),
                                player.onGround(),player.isOnPortalCooldown(),movementTrace(player));
                    }
                });
            }
        });
    }

    private static List<java.lang.reflect.Field> movementTraceFields() {
        if (!TRACE_PORTAL) return List.of();
        var fields = new ArrayList<java.lang.reflect.Field>();
        for (String name : List.of("awaitingPositionFromClient", "awaitingTeleport", "awaitingTeleportTime",
                "receivedMovePacketCount", "knownMovePacketCount", "lastGoodX", "lastGoodZ")) {
            try {
                var field = ServerGamePacketListenerImpl.class.getDeclaredField(name);
                field.setAccessible(true);
                fields.add(field);
            } catch (ReflectiveOperationException unavailable) {
                LOG.info("MDK_REGISTRY_VOID_TRACE unavailable field {}",name);
            }
        }
        return List.copyOf(fields);
    }

    private static List<String> movementTrace(ServerPlayer player) {
        var result = new ArrayList<String>();
        for (var field : MOVEMENT_TRACE) {
            try { result.add(field.getName()+"="+field.get(player.connection)); }
            catch (IllegalAccessException unavailable) { result.add(field.getName()+"=unavailable"); }
        }
        return result;
    }

    private static void host(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        fixture.await(context, "the registry peer joined", mc -> mc.getConnection().getPlayerInfo(GUEST) != null);
        var catalogue = RegistryBlockClientTest.catalogue();
        var armor = catalogue.items().stream().filter(ArmorItem.class::isInstance).map(ArmorItem.class::cast).toList();
        var rows = new ArrayList<String>();
        rows.add("kind\tmode\titem\tblock\tsetup\tscope\tresult");
        for (var internal : catalogue.internal()) if (!internal.getPath().equals("collector_essence_tank_glass")
                && !internal.getPath().equals("collector_void_portal") && !internal.getPath().equals("collector_void_return"))
            rows.add("block\tboth\t-\t" + internal + "\tassembly\tno independent player item\tassembly-specific behaviour");
        var output = context.computeOnClient(mc -> mc.gameDirectory.toPath().toAbsolutePath()
                .resolve(ASSEMBLIES_ONLY ? "registry-assemblies-multiplayer.tsv" : "registry-multiplayer.tsv"));
        try {
            if (!ASSEMBLIES_ONLY) {
                for (var mode : MODES) {
                    arrangePlayers(server, mode);
                    fixture.signal(mode.getName() + "-start");
                    fixture.await(context, mode + " starts on the actor", mc -> nativeMode(mc, mode));
                    inventoryHost(context, server, fixture, catalogue.items(), mode, rows);
                    blocksHost(context, server, fixture, catalogue.cases(), mode, rows);
                    writeReport(output, rows);
                }
                for (var mode : MODES) {
                    arrangePlayers(server, mode);
                    fixture.await(context, mode + " starts on the actor before equipment", mc -> nativeMode(mc, mode));
                    armorHost(context, server, fixture, mode, armor, rows);
                }
                LOG.info("MDK_REGISTRY_LAN_OK items={} inventory modes={} independently replicated stacks={} blocks={} blockItems={} "
                        + "native place/break cases={} signs={} armor equips={} report={}", catalogue.items().size(), MODES.size(),
                        catalogue.items().size() * MODES.size() * 2, catalogue.blocks(), catalogue.blockItems(),
                        catalogue.cases().size() * MODES.size(),
                        catalogue.cases().stream().filter(p -> p.block() instanceof SignBlock).count()*MODES.size(),
                        armor.size()*MODES.size(), output);
            }
            for (var mode : MODES) {
                arrangePlayers(server, mode);
                fixture.await(context, mode + " starts on the actor before assembly", mc -> nativeMode(mc, mode));
                assembliesHost(context, server, fixture, mode, rows);
            }
            LOG.info("MDK_REGISTRY_LAN_ASSEMBLIES_OK modes={} report={}", MODES.size(), output);
        } catch (AssertionError | RuntimeException failure) {
            rows.add("failure\t-\t-\t-\t-\t-\t" + failure);
            throw failure;
        } finally {
            writeReport(output, rows);
        }
    }

    private static void writeReport(Path output, List<String> rows) {
        try { Files.write(output, rows); }
        catch (IOException error) { throw new UncheckedIOException(error); }
    }

    private static void arrangePlayers(LegacyClientContext.Server server, GameType mode) {
        server.runOnServer(mc -> {
            var peer = mc.getPlayerList().getPlayerByName(GUEST);
            var actor = mc.getPlayerList().getPlayers().stream().filter(player -> player != peer).findFirst().orElseThrow();
            arrange(actor, mode, .5, -2.5);
            arrange(peer, mode, 2.5, -3.5);
        });
    }

    private static void arrange(ServerPlayer player, GameType mode, double x, double z) {
        player.setGameMode(mode);
        player.getInventory().clearContent();
        player.getAttribute(Attributes.BLOCK_BREAK_SPEED).setBaseValue(1024);
        placePlayer(player,x,TARGET.getY(),z,3);
    }

    private static void inventoryHost(LegacyClientContext context, LegacyClientContext.Server server,
                                      LanClientFixture fixture, List<Item> items, GameType mode, List<String> rows) {
        for (int base = 0; base < items.size(); base += INVENTORY_BATCH) {
            var batch = items.subList(base, Math.min(base + INVENTORY_BATCH, items.size()));
            String phase = mode.getName() + "-inventory-" + base;
            server.runOnServer(mc -> {
                for (var player : mc.getPlayerList().getPlayers()) {
                    player.getInventory().clearContent();
                    for (int i = 0; i < batch.size(); i++) player.getInventory().setItem(i, new ItemStack(batch.get(i)));
                    player.inventoryMenu.broadcastFullState();
                }
            });
            fixture.signal(phase);
            fixture.await(context, phase + " local inventory", mc -> inventory(mc, batch));
            fixture.await(context, phase + " peer inventory", mc -> fixture.has(phase + "-seen"));
            for (var item : batch) rows.add("item\t" + mode.getName() + "\t" + BuiltInRegistries.ITEM.getKey(item)
                    + "\t-\tbatch inventory\titem identity and count on both clients\tverified");
        }
        LOG.info("MDK_REGISTRY_LAN_INVENTORY mode={} items={} clients=2", mode.getName(), items.size());
    }

    private static boolean inventory(Minecraft mc, List<Item> batch) {
        if (mc.player == null) return false;
        for (int slot = 0; slot < batch.size(); slot++) {
            var stack = mc.player.getInventory().getItem(slot);
            if (!stack.is(batch.get(slot)) || stack.getCount() != 1) return false;
        }
        for (int slot = batch.size(); slot < INVENTORY_BATCH; slot++)
            if (!mc.player.getInventory().getItem(slot).isEmpty()) return false;
        return true;
    }

    private static void blocksHost(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture,
                                   List<RegistryBlockClientTest.Placement> cases, GameType mode, List<String> rows) {
        RegistryBlockClientTest.Setup installed = null;
        for (int index = 0; index < cases.size(); index++) {
            var placement = cases.get(index);
            int slot = index % HOTBAR_BATCH;
            if (slot == 0) {
                var batch = cases.subList(index, Math.min(index + HOTBAR_BATCH, cases.size()));
                server.runOnServer(mc -> {
                    var player = mc.getPlayerList().getPlayers().stream()
                            .filter(candidate -> !candidate.getScoreboardName().equals(GUEST)).findFirst().orElseThrow();
                    player.getInventory().clearContent();
                    for (int i = 0; i < batch.size(); i++) player.getInventory().setItem(i, new ItemStack(batch.get(i).item()));
                    player.getInventory().setItem(TOOL_SLOT, new ItemStack(MDKCosmetic.COLLECTOR_PICKAXE.get()));
                    player.inventoryMenu.broadcastFullState();
                });
            }
            if (installed != placement.setup()) {
                RegistryBlockClientTest.configure(server, placement.setup());
                installed = placement.setup();
            }
            var label = mode.getName() + "-block-" + index;
            var identity = BuiltInRegistries.ITEM.getKey(placement.item()) + "\t" + BuiltInRegistries.BLOCK.getKey(placement.block());
            fixture.await(context, label + " input " + identity,
                    mc -> nativeMode(mc, mode) && mc.player.getInventory().getItem(slot).is(placement.item())
                            && placement.setup().ready(mc.level) && mc.level.getBlockState(TARGET).isAir());
            var result = context.computeOnClient(mc -> {
                mc.player.getInventory().selected = slot;
                return RegistryBlockClientTest.placeNative(mc, placement);
            });
            require(result.consumesAction(), label + " rejected native placement " + identity + " result " + result);
            fixture.await(context, label + " local placement " + identity, mc -> placement.present(mc.level)
                    && (mode.isCreative() ? mc.player.getInventory().getItem(slot).is(placement.item())
                            : mc.player.getInventory().getItem(slot).isEmpty()));
            RegistryBlockClientTest.awaitServer(context, server, label + " authoritative placement and stack after client prediction " + identity,
                    level -> placement.present(level) && level.players().stream().filter(p -> !p.getScoreboardName().equals(GUEST))
                            .anyMatch(actor -> mode.isCreative()
                                    ? actor.getInventory().getItem(slot).is(placement.item())
                                    : actor.getInventory().getItem(slot).isEmpty()));
            if (placement.block() instanceof SignBlock) RegistryBlockClientTest.editSign(context, server, placement.block());
            fixture.signal(label + "-placed");
            fixture.await(context, label + " peer observed block state and held item " + identity,
                    mc -> fixture.has(label + "-seen"));
            mine(context, server, fixture, placement, mode, label + " " + identity);
            server.runOnServer(mc -> {
                require(placement.removed(mc.overworld()), label + " removed server state " + identity);
                for (var drop : mc.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(TARGET).inflate(5))) drop.discard();
            });
            fixture.signal(label + "-removed");
            fixture.await(context, label + " peer observed native break " + identity,
                    mc -> fixture.has(label + "-done"));
            rows.add("block\t" + mode.getName() + "\t" + identity + "\t" + placement.setup().name().toLowerCase(java.util.Locale.ROOT)
                    + "\tnative place, consumption, server and peer state, native break"
                    + (placement.block() instanceof SignBlock ? ", synchronized sign edit" : "") + "\tverified");
            if ((index+1) % 35 == 0 || index+1 == cases.size())
                LOG.info("MDK_REGISTRY_LAN_PROGRESS mode={} placements={}/{}", mode.getName(), index+1, cases.size());
        }
    }

    private static void mine(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture,
                             RegistryBlockClientTest.Placement placement, GameType mode, String label) {
        if (!mode.isCreative()) {
            context.runOnClient(mc -> mc.player.getInventory().selected = TOOL_SLOT);
            RegistryBlockClientTest.awaitServer(context, server, label + " selected mining tool",
                    level -> level.players().stream().anyMatch(player -> !player.getScoreboardName().equals(GUEST)
                            && player.getMainHandItem().is(MDKCosmetic.COLLECTOR_PICKAXE.get())));
        }
        context.runOnClient(mc -> require(mc.gameMode.startDestroyBlock(TARGET, Direction.NORTH), label + " rejected native break start"));
        for (int tick = 0; tick < 40 && !context.computeOnClient(mc -> placement.removed(mc.level)); tick++) {
            context.runOnClient(mc -> mc.gameMode.continueDestroyBlock(TARGET, Direction.NORTH));
            context.waitTick();
        }
        fixture.await(context, label + " local break", mc -> placement.removed(mc.level));
        RegistryBlockClientTest.awaitServer(context, server, label + " authoritative break after client prediction", placement::removed);
    }

    private static void guest(LegacyClientContext context, LanClientFixture fixture) {
        var catalogue = RegistryBlockClientTest.catalogue();
        var actor = fixture.read("host");
        var armor = catalogue.items().stream().filter(ArmorItem.class::isInstance).map(ArmorItem.class::cast).toList();
        if (!ASSEMBLIES_ONLY) observeRegistry(context, fixture, catalogue, actor, armor);
        for (var mode : MODES) assembliesGuest(context, fixture, mode);
        fixture.await(context, "all registry rows and both modes complete", mc -> fixture.has("finished"));
    }

    private static void observeRegistry(LegacyClientContext context, LanClientFixture fixture,
                                        RegistryBlockClientTest.Catalogue catalogue, String actor, List<ArmorItem> armor) {
        for (var mode : MODES) {
            fixture.await(context, mode + " starts on the peer", mc -> fixture.has(mode.getName() + "-start") && nativeMode(mc, mode));
            for (int base = 0; base < catalogue.items().size(); base += INVENTORY_BATCH) {
                var batch = catalogue.items().subList(base, Math.min(base + INVENTORY_BATCH, catalogue.items().size()));
                String phase = mode.getName() + "-inventory-" + base;
                fixture.await(context, phase + " peer inventory", mc -> fixture.has(phase) && inventory(mc, batch));
                fixture.signal(phase + "-seen");
            }
            for (int index = 0; index < catalogue.cases().size(); index++) {
                var placement = catalogue.cases().get(index);
                String label = mode.getName() + "-block-" + index;
                fixture.await(context, label + " verify observed placement and actor hand", mc -> {
                    if (!fixture.has(label + "-placed") || !placement.present(mc.level)) return false;
                    var owner = mc.level.players().stream().filter(player -> player.getScoreboardName().equals(actor)).findFirst().orElse(null);
                    if (owner == null) return false;
                    if (mode.isCreative() ? !owner.getMainHandItem().is(placement.item()) : !owner.getMainHandItem().isEmpty()) return false;
                    return !(placement.block() instanceof SignBlock) || mc.level.getBlockEntity(TARGET) instanceof SignBlockEntity sign
                            && (sign.getFrontText().getMessage(0, false).getString().equals("MDK")
                            || sign.getBackText().getMessage(0, false).getString().equals("MDK"));
                });
                fixture.signal(label + "-seen");
                fixture.await(context, label + " verify observed break", mc -> fixture.has(label + "-removed") && placement.removed(mc.level));
                fixture.signal(label + "-done");
            }
        }
        for (var mode : MODES) {
            for (var piece : armor) {
                var label = mode.getName() + "-armor-" + BuiltInRegistries.ITEM.getKey(piece).getPath();
                fixture.await(context, label + " peer saw the equipped armor", mc -> fixture.has(label + "-equipped") && nativeMode(mc, mode)
                        && mc.level.players().stream().filter(player -> player.getScoreboardName().equals(actor))
                                .anyMatch(player -> player.getItemBySlot(piece.getEquipmentSlot()).is(piece)));
                fixture.signal(label + "-seen");
            }
        }
    }

    private static void armorHost(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture,
                                  GameType mode, List<ArmorItem> armor, List<String> rows) {
        for (var piece : armor) {
            var id = BuiltInRegistries.ITEM.getKey(piece);
            var label = mode.getName() + "-armor-" + id.getPath();
            var slot = piece.getEquipmentSlot();
            server.runOnServer(mc -> {
                var actor = mc.getPlayerList().getPlayers().stream().filter(player -> !player.getScoreboardName().equals(GUEST))
                        .findFirst().orElseThrow();
                actor.setItemSlot(slot, ItemStack.EMPTY);
                actor.getInventory().setItem(0, new ItemStack(piece));
                actor.inventoryMenu.broadcastFullState();
            });
            fixture.await(context, label + " native armor input", mc -> mc.player.getInventory().getItem(0).is(piece)
                    && mc.player.getItemBySlot(slot).isEmpty());
            var result = context.computeOnClient(mc -> {
                mc.player.getInventory().selected = 0;
                return mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            });
            require(result.consumesAction(), label + " native armor use");
            RegistryBlockClientTest.awaitServer(context, server, label + " authoritative equipped slot",
                    level -> level.players().stream().filter(player -> !player.getScoreboardName().equals(GUEST))
                            .anyMatch(player -> player.getItemBySlot(slot).is(piece)));
            fixture.await(context, label + " local equipped slot", mc -> mc.player.getItemBySlot(slot).is(piece));
            fixture.signal(label + "-equipped");
            fixture.await(context, label + " peer equipped slot", mc -> fixture.has(label + "-seen"));
            rows.add("equip\t" + mode.getName() + "\t" + id + "\t-\t" + slot.getName()
                    + "\tnative right click, equipped slot on server and both clients\tverified");
        }
        server.runOnServer(mc -> mc.getPlayerList().getPlayers().stream()
                .filter(player -> !player.getScoreboardName().equals(GUEST)).forEach(player -> {
                    for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET))
                        player.setItemSlot(slot, ItemStack.EMPTY);
                }));
        LOG.info("MDK_REGISTRY_LAN_ARMOR mode={} equipped={} visible clients=2", mode.getName(), armor.size());
    }

    private static BlockPos tank(GameType mode) { return TARGET.offset(8, 0, 4+mode.getId()*5); }
    private static BlockPos chamber(GameType mode) { return TARGET.offset(1, 2, 8+mode.getId()*10); }

    private static void assembliesHost(LegacyClientContext context, LegacyClientContext.Server server,
                                       LanClientFixture fixture, GameType mode, List<String> rows) {
        var tank = tank(mode);
        var chamber = chamber(mode);
        var opening = chamber.above(2);
        server.runOnServer(mc -> {
            var world = mc.overworld();
            for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) {
                var base = tank.offset(x, 0, z);
                IndustryClientTest.set(world, base, CollectorEssenceIndustry.TANK.get());
            }
            try {
                var layout = CollectorAdmin.class.getDeclaredMethod("build", ServerLevel.class, BlockPos.class, Direction.class, int.class);
                layout.setAccessible(true);
                require(layout.invoke(null, world, chamber, Direction.NORTH, 3) == null, mode + " portal framework conflicted");
                var core = (CollectorMemoryCoreBlockEntity)world.getBlockEntity(chamber.below(2));
                var guest = mc.getPlayerList().getPlayerByName(GUEST);
                var actor = mc.getPlayerList().getPlayers().stream().filter(player -> player != guest).findFirst().orElseThrow();
                core.access().placedBy(actor);
                var edit = CollectorMemoryAccess.class.getDeclaredMethod("edit", ServerPlayer.class, String.class, int.class);
                edit.setAccessible(true);
                require((Boolean)edit.invoke(core.access(), actor, GUEST, CollectorMemoryAccess.STORAGE | CollectorMemoryAccess.PORTAL),
                        mode + " portal member permission");
            } catch (ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        });
        fixture.signal(mode.getName()+"-assemblies");
        fixture.await(context, mode + " generated tank glass and VOID portal", mc -> structureReady(mc, mode));
        fixture.await(context, mode + " peer observed generated tank glass and VOID portal",
                mc -> fixture.has(mode.getName()+"-assemblies-seen"));
        RegistryBlockClientTest.awaitServer(context, server, mode + " formation shockwave has passed",
                level -> level.getBlockEntity(chamber) instanceof CollectorSoulStorageBlockEntity soul
                        && soul.isAssembled() && !shockwaveAlive(soul));
        rows.add("block\t"+mode.getName()+"\t-\tmdkcosmetic:collector_essence_tank_glass\tassembled tank\tgenerated state on both clients\tverified");
        server.runOnServer(mc -> {
            for (var player : mc.getPlayerList().getPlayers()) {
                int lane = player.getScoreboardName().equals(GUEST) ? 1 : 0;
                placePlayer(player,opening.getX()+lane+.5,opening.getY()+1,opening.getZ()-1.5,0);
            }
        });
        RegistryBlockClientTest.awaitServer(context,server,mode+" both players are grounded on the native portal frame",
                level -> level.players().size()==2 && level.players().stream()
                        .allMatch(p -> p.onGround() && p.fallDistance<=.01F && p.getY() >= opening.getY()+.99
                                && p.blockPosition().getZ() == opening.getZ()-2
                                && level.getBlockState(p.blockPosition().below()).is(MDKCosmetic.COLLECTOR_MEMORY_CASING.get())));
        server.runOnServer(mc -> {
            for (var player : mc.getPlayerList().getPlayers())
                LOG.info("MDK_REGISTRY_LAN_VOID_APPROACH player={} mode={} position={} below={} fall={}",
                        player.getScoreboardName(),mode,player.position(),player.level().getBlockState(player.blockPosition().below()),player.fallDistance);
        });
        fixture.signal(mode.getName()+"-portal-approach");
        fixture.await(context,mode+" actor sees the native rim underfoot",mc -> onPortalRim(mc,opening));
        approachPortal(context, opening, mode, false);
        fixture.await(context, mode + " actor entered VOID", RegistryLanClientTest::inVoid);
        fixture.await(context, mode + " peer entered VOID",
                mc -> fixture.has(mode.getName()+"-void-entered"));
        server.runOnServer(mc -> {
            for (var player : mc.getPlayerList().getPlayers()) {
                require(player.level().dimension().equals(CollectorVoidPortalController.VOID), mode + " both players entered on the server");
                LOG.info("MDK_REGISTRY_LAN_VOID_LANDING player={} mode={} position={} below={} fall={} health={}",
                        player.getScoreboardName(),mode,player.position(),player.level().getBlockState(player.blockPosition().below()),
                        player.fallDistance,player.getHealth());
            }
        });
        rows.add("block\t"+mode.getName()+"\t-\tmdkcosmetic:collector_void_portal\tassembled memory\tshared entrance transported both players\tverified");
        fixture.await(context, mode + " actor sees generated return beam", RegistryLanClientTest::seesReturnBeam);
        fixture.await(context, mode + " peer sees generated return beam",
                mc -> fixture.has(mode.getName()+"-void-seen"));
        rows.add("block\t"+mode.getName()+"\t-\tmdkcosmetic:collector_void_return\tVOID landing platform\tgenerated state on both clients\tverified");
        fixture.await(context, mode + " actor finished loading the VOID screen", mc -> inVoid(mc) && mc.screen == null);
        stepThroughReturn(context, mode);
        fixture.signal(mode.getName()+"-return");
        fixture.await(context, mode + " actor finishes loading the overworld after returning", RegistryLanClientTest::settledOverworld);
        fixture.await(context, mode + " peer returned to the overworld", mc -> fixture.has(mode.getName()+"-return-seen"));
        server.runOnServer(mc -> require(mc.getPlayerList().getPlayers().stream()
                .allMatch(p -> p.level().dimension().equals(Level.OVERWORLD) && p.isAlive()), mode + " both players returned alive on the server"));
        rows.add("block\t"+mode.getName()+"\t-\tmdkcosmetic:collector_void_return\tVOID landing platform\tshared exit transported both players\tverified");
        LOG.info("MDK_REGISTRY_LAN_ASSEMBLIES mode={} observed generated glass and entrance, both players travelled through the VOID return geometry", mode);
    }

    private static void placePlayer(ServerPlayer player, double x, double y, double z, float pitch) {
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(x,y,z,0,pitch);
        player.connection.resetPosition();
        player.resetFallDistance();
    }

    private static boolean shockwaveAlive(CollectorSoulStorageBlockEntity soul) {
        try {
            var ticks = CollectorSoulStorageBlockEntity.class.getDeclaredField("waveTicks");
            ticks.setAccessible(true);
            return ticks.getInt(soul) > 0;
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Could not verify the formation shockwave", error);
        }
    }

    private static void assembliesGuest(LegacyClientContext context, LanClientFixture fixture, GameType mode) {
        fixture.await(context, mode + " peer sees generated assemblies", mc -> fixture.has(mode.getName()+"-assemblies")
                && nativeMode(mc, mode) && structureReady(mc, mode));
        fixture.signal(mode.getName()+"-assemblies-seen");
        var opening = chamber(mode).above(2);
        fixture.await(context, mode + " peer sees the native rim underfoot", mc -> fixture.has(mode.getName()+"-portal-approach")
                && onPortalRim(mc,opening));
        approachPortal(context,opening,mode,true);
        fixture.await(context, mode + " peer entered VOID", RegistryLanClientTest::inVoid);
        fixture.signal(mode.getName()+"-void-entered");
        fixture.await(context, mode + " peer sees generated VOID return beam", RegistryLanClientTest::seesReturnBeam);
        fixture.signal(mode.getName()+"-void-seen");
        fixture.await(context, mode + " host returned and it is the peer's turn",
                mc -> fixture.has(mode.getName()+"-return") && inVoid(mc) && mc.screen == null);
        stepThroughReturn(context, mode);
        fixture.await(context, mode + " peer finishes loading the overworld after returning", RegistryLanClientTest::settledOverworld);
        fixture.signal(mode.getName()+"-return-seen");
    }

    /** Drive the native walking input on both clients without relying on window focus. */
    private static void stepThroughReturn(LegacyClientContext context, GameType mode) {
        var beam = context.computeOnClient(RegistryLanClientTest::beamAtPlayerRealm);
        moveAcross(context,beam,CollectorVoidPortalController.VOID,Level.OVERWORLD,mode + " return");
    }

    private static void approachPortal(LegacyClientContext context, BlockPos opening, GameType mode, boolean peer) {
        moveAcross(context,peer?opening.east():opening,Level.OVERWORLD,CollectorVoidPortalController.VOID,mode + " entrance");
    }

    private static boolean onPortalRim(Minecraft mc, BlockPos opening) {
        if (!seesOverworld(mc) || mc.screen != null || !mc.player.isAlive()) return false;
        var feet = mc.player.blockPosition();
        return feet.getZ() == opening.getZ()-2 && feet.getY() == opening.getY()+1
                && mc.level.getBlockState(feet.below()).is(MDKCosmetic.COLLECTOR_MEMORY_CASING.get());
    }

    private static void moveAcross(LegacyClientContext context, BlockPos target, ResourceKey<Level> initial,
                                   ResourceKey<Level> destination, String label) {
        try {
            for (int step = 0; step < 150 && !context.computeOnClient(mc -> in(mc,destination)); step++) {
                int sample = step;
                context.runOnClient(mc -> {
                    if (!in(mc,initial) || mc.screen != null) {
                        mc.options.keyUp.setDown(false);
                        return;
                    }
                    var offset = Vec3.atCenterOf(target).subtract(mc.player.position()).multiply(1,0,1);
                    boolean walking = offset.lengthSqr() >= .04;
                    if (walking) {
                        mc.player.setYRot((float)(Math.toDegrees(Math.atan2(offset.z,offset.x)) - 90));
                        mc.player.setXRot(0);
                    }
                    mc.options.keyUp.setDown(walking);
                    if (TRACE_PORTAL && initial.equals(CollectorVoidPortalController.VOID) && (sample % 25 == 0 || sample == 149)) {
                        LOG.info("MDK_REGISTRY_VOID_CLIENT player={} step={} pos={} overlap={} feet={} onGround={} walking={} usesPlayerCamera={}",
                                mc.player.getScoreboardName(),sample,mc.player.position(),
                                mc.player.getBoundingBox().intersects(new AABB(target)),
                                mc.level.getBlockState(mc.player.blockPosition()).getBlock(),mc.player.onGround(),walking,
                                mc.getCameraEntity()==mc.player);
                    }
                });
                context.waitTick();
            }
        } finally {
            context.runOnClient(mc -> mc.options.keyUp.setDown(false));
        }
        if (!context.computeOnClient(mc -> in(mc,destination))) {
            String position = context.computeOnClient(mc -> mc.player == null ? "no player" : mc.player.position().toString());
            throw new AssertionError(label + " native movement through portal failed at " + position + " (target " + target + ")");
        }
    }

    private static boolean structureReady(Minecraft mc, GameType mode) {
        return seesOverworld(mc)
                && mc.level.getBlockState(tank(mode).above()).is(BuiltInRegistries.BLOCK.get(
                        ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "collector_essence_tank_glass")))
                && mc.level.getBlockState(chamber(mode).above(2)).is(MDKCosmetic.COLLECTOR_VOID_PORTAL.get());
    }

    private static boolean seesOverworld(Minecraft mc) {
        return in(mc,Level.OVERWORLD);
    }

    private static boolean settledOverworld(Minecraft mc) {
        return seesOverworld(mc) && mc.screen == null && mc.player.onGround() && mc.player.isAlive();
    }
    private static boolean seesReturnBeam(Minecraft mc) {
        return inVoid(mc) && mc.level.getBlockState(beamAtPlayerRealm(mc)).is(MDKCosmetic.COLLECTOR_VOID_RETURN.get());
    }
    private static boolean inVoid(Minecraft mc) {
        return in(mc,CollectorVoidPortalController.VOID);
    }
    private static boolean in(Minecraft mc, ResourceKey<Level> dimension) {
        return mc.level != null && mc.player != null && mc.level.dimension().equals(dimension);
    }
    private static BlockPos beamAtPlayerRealm(Minecraft mc) {
        return beamAt(mc.player.getX(),mc.player.getZ());
    }
    private static BlockPos beamAt(double playerX, double playerZ) {
        int spacing = CollectorVoidInstances.SPACING;
        int x = Math.toIntExact(Math.round(playerX/spacing))*spacing;
        int z = Math.toIntExact(Math.round(playerZ/spacing))*spacing;
        return new BlockPos(x+3,CollectorVoidInstances.center(0).getY()+1,z);
    }

    private static boolean nativeMode(Minecraft mc, GameType mode) {
        return mc.level != null && mc.player != null && mc.player.isAlive() && mc.gameMode != null
                && mc.gameMode.getPlayerMode() == mode && mc.player.getY() > 80;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
