package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssencePipe;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorFarm;
import com.mdk.cosmetic.CollectorFarmMenu;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorGeologyMenu;
import com.mdk.cosmetic.CollectorLiquidProcessor;
import com.mdk.cosmetic.CollectorLiquidProcessorMenu;
import com.mdk.cosmetic.CollectorMachineAssembly;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

/** Exercises the other processors and the farm in the same two-player world as the plant-press test. */
final class IndustryAssemblyLanChecks {
    private static final int Y = 104;
    private static final int DOSE = CollectorExtractCatalog.YIELD;
    private static final BlockPos FARM = new BlockPos(-8, Y, 13);
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("mdkcosmetic-test");
    private static final List<Rig> MACHINES = List.of(
            new Rig(CollectorMachineAssembly.Kind.DRUM, new BlockPos(-5, Y, -14), Direction.EAST,
                    Direction.SOUTH, null),
            new Rig(CollectorMachineAssembly.Kind.ORE, new BlockPos(8, Y, 14), Direction.SOUTH,
                    Direction.WEST, CollectorGeology.Ore.CASSITERITE.liquid()),
            new Rig(CollectorMachineAssembly.Kind.TIMBER, new BlockPos(13, Y, -14), Direction.WEST,
                    Direction.SOUTH, "stone_pine"));

    private record Rig(CollectorMachineAssembly.Kind kind, BlockPos base, Direction front, Direction exit, String liquid) {
        boolean geology() { return kind != CollectorMachineAssembly.Kind.TIMBER; }
        Block controller() {
            return switch (kind) {
                case DRUM -> CollectorGeology.GENERATOR.get();
                case ORE -> CollectorGeology.COMPRESSOR.get();
                case TIMBER -> CollectorEssenceIndustry.WOOD_PRESS.get();
                default -> throw new IllegalStateException("The plant press is tested by IndustryLanClientTest");
            };
        }
        Block casing() { return geology() ? CollectorGeology.CASING.get() : CollectorEssenceIndustry.WOOD_PRESS_CASING.get(); }
        BlockPos at(int x, int y, int z) {
            return base.relative(front.getClockWise(), x).relative(front.getOpposite(), z).above(y);
        }
        BlockPos core() { return at(0, kind.controllerY(), 0); }
        BlockPos post(boolean host) { return at(host ? -1 : 1, 1, 0); }
        BlockPos elbow() {
            int side = exit == front.getClockWise() ? 1 : -1;
            return at(side, 1, 1).relative(exit, 3);
        }
        BlockPos tank() { return elbow().below(2).relative(exit, exit == Direction.WEST ? 3 : 1); }
        Vec3 foot(boolean host) {
            return Vec3.atBottomCenterOf(post(host).below()).relative(front, 2.65);
        }
        boolean active(BlockState state) {
            return state.is(controller()) && state.getValue(geology() ? BlockStateProperties.LIT : CollectorEssenceIndustry.PRESS_ACTIVE);
        }
        String event(String name) { return kind.id() + "-" + name; }
    }

    private IndustryAssemblyLanChecks() {}

    static void build(ServerLevel level) {
        for (var pos : BlockPos.betweenClosed(new BlockPos(-15, Y - 1, -21), new BlockPos(19, Y - 1, 20))) {
            if (level.isEmptyBlock(pos)) IndustryClientTest.set(level, pos, Blocks.POLISHED_DEEPSLATE);
        }
        for (var rig : MACHINES) {
            for (int y = 0; y < 3; y++) for (int z = 0; z < rig.kind.depth(); z++) for (int x = -1; x <= 1; x++) {
                var pos = rig.at(x,y,z);
                if (pos.equals(rig.core()) || y == 1 && x == 0 && z > 0 && z < rig.kind.depth() - 1) continue;
                IndustryClientTest.set(level, pos, rig.casing());
            }
            level.setBlockAndUpdate(rig.core(), rig.controller().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, rig.front));
            if (rig.liquid != null) {
                for (int n = 0; n < 3; n++) IndustryClientTest.set(level, rig.elbow().relative(rig.exit.getOpposite(), n),
                        CollectorEssenceIndustry.PIPE.get());
                IndustryClientTest.set(level, rig.elbow().below(), CollectorEssenceIndustry.PIPE.get());
                IndustryClientTest.tank(level, rig.tank());
            }
            var machine = (Container) level.getBlockEntity(rig.core());
            if (rig.kind == CollectorMachineAssembly.Kind.ORE)
                machine.setItem(CollectorGeologyMenu.INPUT, new ItemStack(CollectorGeology.Ore.CASSITERITE.raw(), 4));
            else if (rig.kind == CollectorMachineAssembly.Kind.TIMBER)
                machine.setItem(CollectorLiquidProcessor.RAW, new ItemStack(CollectorExtractCatalog.sourceItem(rig.liquid), 4));
            machine.setItem(rig.geology() ? CollectorGeologyMenu.FUEL : CollectorLiquidProcessor.FUEL,
                    new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
        }
        for (int y = -1; y <= 1; y++) for (int z = 0; z <= 2; z++) for (int x = -1; x <= 1; x++) {
            if (CollectorFarm.casingCell(x, y, z - 1)) IndustryClientTest.set(level, FARM.offset(x, y, z), CollectorFarm.CASING.get());
        }
        IndustryClientTest.set(level, FARM, CollectorFarm.CROP.get());
    }

    static void host(LegacyClientContext client, LegacyClientContext.Server server, LanClientFixture fixture, String guestName) {
        for (var rig : MACHINES) {
            server.runOnServer(s -> {
                move(s.getPlayerList().getPlayers().getFirst(), rig.foot(true));
                var guest = s.getPlayerList().getPlayerByName(guestName);
                move(guest, rig.foot(false));
                check(!guest.hasPermissions(2), "The observer stays a regular survival player");
            });
            setup(client, fixture, rig, true);
            hitPost(client, rig, true);
            fixture.await(client, rig.event("host-menu"), mc -> hasMenu(mc, rig) && !started(mc));
            fixture.signal(rig.event("host-menu"));
            fixture.await(client, rig.event("guest-attempt"), mc -> fixture.has(rig.event("guest-attempt")));
            server.runOnServer(s -> {
                var guest = s.getPlayerList().getPlayerByName(guestName);
                check((guest.containerMenu == guest.inventoryMenu) == rig.geology(),
                        "The second player can view the shared timber press; geology controls are reserved for their owner");
            });
            toggle(client);
            fixture.await(client, rig.event("host-running"), mc -> started(mc));
            observeProduction(client, fixture, rig, "host");
            fixture.await(client, rig.event("guest-produced"), mc -> fixture.has(rig.event("guest-produced")));
            toggle(client);
            fixture.await(client, rig.event("host-stopped"), mc -> !started(mc) && !rig.active(mc.level.getBlockState(rig.core())));
            IndustryClientTest.close(client);
            fixture.await(client, rig.event("guest-stopped"), mc -> fixture.has(rig.event("guest-stopped")));
        }
        server.runOnServer(s -> {
            move(s.getPlayerList().getPlayers().getFirst(), Vec3.atBottomCenterOf(FARM.north(3)));
            move(s.getPlayerList().getPlayerByName(guestName), Vec3.atBottomCenterOf(FARM.north(2).east()));
        });
        seeFarm(client, fixture, true);
        IndustryClientTest.use(client, FARM, Direction.NORTH);
        fixture.await(client, "Farm owner opens the actual container", mc -> mc.player.containerMenu instanceof CollectorFarmMenu);
        fixture.signal("host-farm-open");
        fixture.await(client, "Guest farm access attempt", mc -> fixture.has("guest-farm-tried"));
        server.runOnServer(s -> {
            var guest = s.getPlayerList().getPlayerByName(guestName);
            check(guest.containerMenu == guest.inventoryMenu, "A survival guest cannot change another player's farm");
            guest.setGameMode(GameType.CREATIVE);
        });
        fixture.await(client, "Creative guest farm access attempt", mc -> fixture.has("guest-farm-tried-creative"));
        server.runOnServer(s -> {
            var guest = s.getPlayerList().getPlayerByName(guestName);
            check(guest.containerMenu == guest.inventoryMenu, "A creative guest cannot change another player's farm");
            guest.setGameMode(GameType.SURVIVAL);
        });
        IndustryClientTest.close(client);
        LOG.info("MDK_INDUSTRY_FOUR_ASSEMBLIES_OK four machines replicated, shared and owner controls checked, farm roles visible and guest denied in survival and creative");
    }

    static void guest(LegacyClientContext client, LanClientFixture fixture) {
        for (var rig : MACHINES) {
            setup(client, fixture, rig, false);
            fixture.await(client, rig.event("host-menu"), mc -> fixture.has(rig.event("host-menu")));
            hitPost(client, rig, false);
            if (!rig.geology()) fixture.await(client, rig.event("guest-menu"), mc -> hasMenu(mc, rig) && !started(mc));
            else {
                client.waitTicks(12);
                check(client.computeOnClient(mc -> mc.screen == null), "Owned geology machinery stays closed for a regular guest");
            }
            fixture.signal(rig.event("guest-attempt"));
            observeProduction(client, fixture, rig, "guest");
            fixture.signal(rig.event("guest-produced"));
            fixture.await(client, rig.event("guest-stopped"), mc -> !rig.active(mc.level.getBlockState(rig.core())));
            if (!rig.geology()) IndustryClientTest.close(client);
            fixture.signal(rig.event("guest-stopped"));
        }
        seeFarm(client, fixture, false);
        fixture.await(client, "The owner opens their farm before a guest attempts access", mc -> fixture.has("host-farm-open"));
        IndustryClientTest.use(client, FARM, Direction.NORTH);
        client.waitTicks(12);
        check(client.computeOnClient(mc -> mc.screen == null), "Guest farm menu remains closed");
        fixture.signal("guest-farm-tried");
        fixture.await(client, "Guest receives creative mode from the server", mc -> mc.player.getAbilities().instabuild);
        IndustryClientTest.use(client, FARM.east().above(), Direction.NORTH);
        client.waitTicks(12);
        check(client.computeOnClient(mc -> mc.screen == null), "Creative guest cannot open another owner's farm casing");
        fixture.signal("guest-farm-tried-creative");
    }

    private static void setup(LegacyClientContext client, LanClientFixture fixture, Rig rig, boolean host) {
        fixture.await(client, rig.event(host ? "host-position-and-skin" : "guest-position-and-skin"), mc ->
                mc.player.position().distanceToSqr(rig.foot(host)) < .36
                && CollectorMachineAssembly.assembled(mc.level.getBlockState(rig.core()))
                && CollectorMachineAssembly.assembled(mc.level.getBlockState(rig.post(host)))
                && mc.level.getBlockState(rig.post(host)).getValue(BlockStateProperties.HORIZONTAL_FACING) == rig.front);
    }

    private static void hitPost(LegacyClientContext client, Rig rig, boolean host) {
        var post = rig.post(host);
        var center = Vec3.atCenterOf(post).relative(rig.front.getClockWise(), host ? -.22 : .22);
        client.runOnClient(mc -> {
            BlockHitResult hit = mc.level.clip(new ClipContext(mc.player.getEyePosition(), center,
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
            check(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(post),
                    "Native interaction uses the visible assembly post " + post);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        });
    }

    private static void observeProduction(LegacyClientContext client, LanClientFixture fixture, Rig rig, String role) {
        fixture.await(client, rig.event(role + "-motion"), mc -> rig.active(mc.level.getBlockState(rig.core())));
        if (rig.liquid != null) {
            fixture.await(client, rig.event(role + "-downward-flow"), mc ->
                    mc.level.getBlockEntity(rig.elbow()) instanceof CollectorEssencePipe pipe
                            && pipe.color() == CollectorExtractCatalog.get(rig.liquid).color()
                            && pipe.input() == rig.exit.getOpposite() && pipe.output() == Direction.DOWN);
            fixture.await(client, rig.event(role + "-tank-product"), mc -> {
                for (var pos : BlockPos.betweenClosed(rig.tank(), rig.tank().offset(2,0,1))) {
                    if (mc.level.getBlockEntity(pos) instanceof CollectorEssenceTank tank &&
                            tank.amount() >= DOSE && rig.liquid.equals(tank.liquid())) return true;
                }
                return false;
            });
        } else if (role.equals("host")) {
            fixture.await(client, rig.event("cobblestone-slot"), mc ->
                    mc.player.containerMenu instanceof CollectorGeologyMenu menu && menu.getSlot(2).getItem().is(Items.COBBLESTONE));
        }
        LOG.info("MDK_INDUSTRY_ASSEMBLY_LAN_STAGE {} {} working block, directional flow and product", role, rig.kind.id());
    }

    private static void seeFarm(LegacyClientContext client, LanClientFixture fixture, boolean host) {
        fixture.await(client, "Farm assembled roles are visible on both clients", mc -> {
            var state = mc.level.getBlockState(FARM);
            var part = mc.level.getBlockState(FARM.east().above());
            return mc.player.position().distanceToSqr(Vec3.atBottomCenterOf(host ? FARM.north(3) : FARM.north(2).east())) < .36
                    && state.is(CollectorFarm.CROP.get()) && Boolean.TRUE.equals(state.getValue(state.getBlock().getStateDefinition().getProperty("formed")))
                    && part.is(CollectorFarm.CASING.get())
                    && !Integer.valueOf(0).equals(part.getValue(part.getBlock().getStateDefinition().getProperty("farm_part")));
        });
    }

    private static boolean hasMenu(Minecraft mc, Rig rig) {
        return rig.geology() ? mc.player.containerMenu instanceof CollectorGeologyMenu menu
                && menu.compressor() == (rig.kind == CollectorMachineAssembly.Kind.ORE)
                : mc.player.containerMenu instanceof CollectorLiquidProcessorMenu press && press.wood();
    }

    private static boolean started(Minecraft mc) {
        return mc.player.containerMenu instanceof CollectorGeologyMenu geology ? geology.enabled()
                : mc.player.containerMenu instanceof CollectorLiquidProcessorMenu press && press.running();
    }

    private static void toggle(LegacyClientContext client) {
        client.runOnClient(mc -> mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, 0));
    }

    private static void move(ServerPlayer player, Vec3 foot) {
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, ItemStack.EMPTY);
        player.inventoryMenu.broadcastChanges();
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(foot.x, foot.y, foot.z, 0, 0);
    }
}
