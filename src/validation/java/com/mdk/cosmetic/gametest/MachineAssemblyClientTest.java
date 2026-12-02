package com.mdk.cosmetic.gametest;

import java.util.function.Predicate;
import java.util.concurrent.atomic.AtomicBoolean;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorGeologyMenu;
import com.mdk.cosmetic.CollectorLiquidProcessor;
import com.mdk.cosmetic.CollectorLiquidProcessorMenu;
import com.mdk.cosmetic.CollectorMachineAssembly;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

/** Composes one complete, functioning assembly at a time on an isolated stage. */
final class MachineAssemblyClientTest {
    private static final BlockPos BASE = new BlockPos(0, 106, 0);
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("mdkcosmetic-test");

    private record Rig(CollectorMachineAssembly.Kind kind, Block controller, Block casing, Direction front, String input,
                       BlockPos base) {
        Rig(CollectorMachineAssembly.Kind kind, Block controller, Block casing, Direction front, String input) {
            this(kind, controller, casing, front, input, BASE);
        }
        boolean geology() { return kind.controllerY() == 1; }
        BlockPos at(int x, int y, int z) {
            return base.relative(front.getClockWise(), x).above(y).relative(front.getOpposite(), z);
        }
        BlockPos core() { return at(0, kind.controllerY(), 0); }
        boolean formed(BlockState state) {
            return state.is(controller) && CollectorMachineAssembly.assembled(state);
        }
        boolean working(BlockState state) {
            return formed(state)
                    && state.getValue(geology() ? BlockStateProperties.LIT : CollectorEssenceIndustry.PRESS_ACTIVE);
        }
    }

    private MachineAssemblyClientTest() {}

    static boolean runIfRequested(LegacyClientContext client) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_MACHINE_VISUAL"))) return false;
        try (var world = client.worldBuilder().create()) {
            var server = world.getServer();
            client.runOnClient(mc -> {
                GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1600, 1000);
                mc.options.gamma().set(.65);
                mc.options.fov().set(51);
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                mc.options.hideGui = true;
            });
            server.runOnServer(s -> {
                var level = s.overworld();
                level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, s);
                level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, s);
                level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, s);
                level.setDayTime(4310);
                for (var pos : BlockPos.betweenClosed(BASE.offset(-14,-1,-14), BASE.offset(14,-1,14))) {
                    int distance = Math.max(Math.abs(pos.getX()), Math.abs(pos.getZ()));
                    set(level, pos, (distance == 14 ? Blocks.POLISHED_DEEPSLATE
                            : distance >= 10 ? Blocks.TUFF_BRICKS : Blocks.SMOOTH_STONE).defaultBlockState());
                }
                var player = s.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.CREATIVE);
                player.getInventory().clearContent();
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            });
            verifyChunkBoundary(client, server);
            if ("true".equalsIgnoreCase(System.getenv("MDK_MACHINE_DISK_CHECK"))) verifyChunkDisk(client, server);
            examine(client, server, new Rig(CollectorMachineAssembly.Kind.DRUM, CollectorGeology.GENERATOR.get(),
                    CollectorGeology.CASING.get(), Direction.NORTH, null));
            examine(client, server, new Rig(CollectorMachineAssembly.Kind.ORE, CollectorGeology.COMPRESSOR.get(),
                    CollectorGeology.CASING.get(), Direction.EAST, "raw_cassiterite"));
            examine(client, server, new Rig(CollectorMachineAssembly.Kind.PLANT, CollectorEssenceIndustry.PLANT_PRESS.get(),
                    CollectorEssenceIndustry.PLANT_PRESS_CASING.get(), Direction.SOUTH, "arctic_poppy_flower"));
            examine(client, server, new Rig(CollectorMachineAssembly.Kind.TIMBER, CollectorEssenceIndustry.WOOD_PRESS.get(),
                    CollectorEssenceIndustry.WOOD_PRESS_CASING.get(), Direction.WEST, "stone_pine_log"));
            client.runOnClient(mc -> mc.options.hideGui = false);
        }
        LOG.info("MDK_MACHINE_VISUAL_OK four actual structures, 4 rotations, collisions, menu from casing, real motion and teardown");
        return true;
    }

    private static void examine(LegacyClientContext client, LegacyClientContext.Server server, Rig rig) {
        var corner = rig.at(-1, 1, 0);
        String name = rig.kind().id();
        server.runOnServer(s -> {
            place(s.overworld(), rig);
        });
        await(client, mc -> rig.formed(mc.level.getBlockState(rig.core())), name + " visual assembly");
        server.runOnServer(s -> verifyShape(s.overworld(), rig));
        frame(client, server, rig, 3.6, 5.2, 3.55, name + "-idle");
        frame(client, server, rig, -4.5, 4.65, 5.15, name + "-other-side");

        server.runOnServer(s -> {
            var level = s.overworld();
            buildOutput(level, rig);
            Container machine = (Container) level.getBlockEntity(rig.core());
            if (rig.input() != null) {
                var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", rig.input()));
                check(item != net.minecraft.world.item.Items.AIR, "Sample input is registered for " + name);
                machine.setItem(rig.geology() ? CollectorGeologyMenu.INPUT : CollectorLiquidProcessor.RAW,
                        new ItemStack(item, 12));
            }
            machine.setItem(rig.geology() ? CollectorGeologyMenu.FUEL : CollectorLiquidProcessor.FUEL,
                    new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 2));
        });
        Vec3 post = Vec3.atCenterOf(corner).relative(rig.front(), .23).relative(rig.front().getClockWise(), -.22);
        Vec3 lookout = post.relative(rig.front(), 2.3).add(0, .72, 0);
        move(client, server, lookout, post, GameType.CREATIVE);
        client.runOnClient(mc -> {
            BlockHitResult hit = mc.level.clip(new ClipContext(mc.player.getEyePosition(),
                    post.relative(rig.front().getOpposite(), .35), ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, mc.player));
            check(hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && hit.getBlockPos().equals(corner),
                    "A ray from in front hits the visible casing column");
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
            LOG.info("MDK_MACHINE_CLICK id={} pos={} hit={}", name, corner, hit.getLocation());
        });
        await(client, mc -> mc.screen instanceof AbstractContainerScreen<?> screen
                && (rig.geology() ? screen.getMenu() instanceof CollectorGeologyMenu
                                 : screen.getMenu() instanceof CollectorLiquidProcessorMenu), name + " menu");
        client.runOnClient(mc -> mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, 0));
        IndustryClientTest.close(client);
        await(client, mc -> rig.working(mc.level.getBlockState(rig.core())), name + " working state");
        frame(client, server, rig, 3.25, 5.2, 3.25, name + "-active");
        client.waitTicks(7);
        IndustryClientTest.shot(client, name + "-active-phase-two");
        client.waitTicks(150);
        server.runOnServer(s -> {
            var level = s.overworld();
            check(rig.working(level.getBlockState(rig.core())), "Real production lit " + name);
            if (rig.kind() == CollectorMachineAssembly.Kind.DRUM) {
                var producer = (Container) level.getBlockEntity(rig.core());
                check(producer.getItem(2).is(net.minecraft.world.item.Items.COBBLESTONE), "The rock generator actually produced stone");
            } else {
                BlockPos tank = tankCorner(rig);
                boolean filled = false;
                for (var pos : BlockPos.betweenClosed(tank, tank.offset(2,0,1))) {
                    if (level.getBlockEntity(pos) instanceof CollectorEssenceTank vessel && vessel.amount() >= 250)
                        filled = true;
                }
                check(filled, "A complete dose actually travelled through the new visual port: " + name);
            }
            set(level, corner, Blocks.AIR.defaultBlockState());
        });
        await(client, mc -> !rig.formed(mc.level.getBlockState(rig.core())), name + " dismantlement");
        server.runOnServer(s -> {
            check(!CollectorMachineAssembly.assembled(s.overworld().getBlockState(rig.at(1,1,0))),
                    "Dismantling restores the loose casing appearance");
            set(s.overworld(), corner, rig.casing().defaultBlockState());
        });
        await(client, mc -> rig.formed(mc.level.getBlockState(rig.core())), name + " reassembly");
        server.runOnServer(s -> {
            var level = s.overworld();
            set(level, rig.core(), Blocks.AIR.defaultBlockState());
            for (var pos : BlockPos.betweenClosed(BASE.offset(-13,0,-13), BASE.offset(13,3,13))) {
                if (!level.isEmptyBlock(pos)) level.removeBlock(pos, false);
            }
            level.getEntitiesOfClass(ItemEntity.class, new AABB(BASE).inflate(15, 5, 15)).forEach(ItemEntity::discard);
        });
        await(client, mc -> mc.level.isEmptyBlock(rig.core()), name + " stage clear");
        LOG.info("MDK_MACHINE_ASSEMBLY_OK id={} front={} state, collision, port, native menu and powered motion verified", name, rig.front());
    }

    private static void place(ServerLevel level, Rig rig) {
        for (int y = 0; y <= 2; y++) for (int z = 0; z < rig.kind().depth(); z++) for (int x = -1; x <= 1; x++) {
            if (x == 0 && y == 1 && z > 0 && z < rig.kind().depth() - 1) continue;
            var position = rig.at(x,y,z);
            set(level, position, position.equals(rig.core())
                    ? rig.controller().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, rig.front())
                    : rig.casing().defaultBlockState());
        }
    }

    private static void verifyChunkBoundary(LegacyClientContext client, LegacyClientContext.Server server) {
        var rig = new Rig(CollectorMachineAssembly.Kind.ORE, CollectorGeology.COMPRESSOR.get(), CollectorGeology.CASING.get(),
                Direction.NORTH, null, new BlockPos(15, BASE.getY(), 10));
        server.runOnServer(s -> place(s.overworld(), rig));
        await(client, mc -> rig.formed(mc.level.getBlockState(rig.core())), "assembly crossing the X chunk boundary");
        server.runOnServer(s -> {
            var level = s.overworld();
            var across = rig.at(1, 1, 0);
            var saved = level.getBlockState(across);
            check(level.getBlockTicks().hasScheduledTick(across, rig.casing()), "Cross-chunk casing schedules owner checks");
            saved.tick(level, across, level.random);
            check(level.getBlockState(across) == saved, "A loaded part with a legitimate owner stays intact");
            set(level, rig.core(), Blocks.AIR.defaultBlockState());
            check(!CollectorMachineAssembly.assembled(level.getBlockState(across)), "Breaking a loaded owner restores its loaded casing");
            // Restore the old state as a part that was still on disk when the controller was removed.
            set(level, across, saved);
            saved.tick(level, across, level.random);
            check(level.getBlockState(across).is(rig.casing()) && !CollectorMachineAssembly.assembled(level.getBlockState(across)),
                    "A late-loading saved casing sheds its orphaned role without being destroyed");
            for (var pos : BlockPos.betweenClosed(rig.at(-1,0,0), rig.at(1,2,2))) level.removeBlock(pos, false);
        });
        LOG.info("MDK_MACHINE_CHUNK_BOUNDARY_OK legitimate and late-restored casing states, real boundary and scheduled owner check");
    }

    private static void verifyChunkDisk(LegacyClientContext client, LegacyClientContext.Server server) {
        var rig = new Rig(CollectorMachineAssembly.Kind.DRUM, CollectorGeology.GENERATOR.get(), CollectorGeology.CASING.get(),
                Direction.NORTH, null, new BlockPos(645, BASE.getY(), 654));
        var casePos = rig.at(1, 1, 2);
        var coreChunk = new ChunkPos(rig.core());
        var backupTicket = new ChunkPos(coreChunk.x, coreChunk.z - 2);
        try {
            server.runOnServer(s -> s.overworld().setChunkForced(coreChunk.x, coreChunk.z, true));
            awaitServer(client, server, level -> level.hasChunkAt(rig.core()) && level.hasChunkAt(casePos),
                    200, "owner ticket loads both chunk halves");
            server.runOnServer(s -> place(s.overworld(), rig));
            awaitServer(client, server, level -> rig.formed(level.getBlockState(rig.core())),
                    120, "remote generator assembled");
            server.runOnServer(s -> {
                var level = s.overworld();
                check(level.getBlockTicks().hasScheduledTick(casePos, rig.casing()),
                        "Case NBT will include the scheduled owner check");
                level.setChunkForced(backupTicket.x, backupTicket.z, true);
                level.setChunkForced(coreChunk.x, coreChunk.z, false);
            });
            awaitServer(client, server, level -> level.hasChunkAt(rig.core()) && !level.hasChunkAt(casePos),
                    600, "outer casing really unloads while its owner stays resident");
            server.runOnServer(s -> {
                var level = s.overworld();
                check(!level.hasChunkAt(casePos), "The part's chunk is absent during owner removal");
                var core = rig.core();
                var chunk = level.getChunkAt(core);
                // An edited save can lose the controller without executing ordinary block-removal callbacks.
                chunk.removeBlockEntity(core);
                chunk.getSection(chunk.getSectionIndex(core.getY()))
                        .setBlockState(core.getX() & 15, core.getY() & 15, core.getZ() & 15, Blocks.AIR.defaultBlockState());
                chunk.setUnsaved(true);
                level.setChunkForced(coreChunk.x, coreChunk.z, true);
            });
            awaitServer(client, server, level -> level.hasChunkAt(casePos)
                            && CollectorMachineAssembly.assembled(level.getBlockState(casePos)),
                    240, "persisted role restored from disk");
            awaitServer(client, server, level -> !CollectorMachineAssembly.assembled(level.getBlockState(casePos)),
                    1000, "ordinary scheduled callback clears the late-loading orphan");
            server.runOnServer(s -> {
                var level = s.overworld();
                check(level.getBlockState(casePos).is(rig.casing()), "A scheduled correction retains the actual casing block");
                for (var pos : BlockPos.betweenClosed(rig.at(-1,0,0), rig.at(1,2,2))) level.removeBlock(pos, false);
            });
            LOG.info("MDK_MACHINE_CHUNK_DISK_OK displaced ticket, real unload and natural owner check on chunk reload");
        } finally {
            server.runOnServer(s -> {
                var level = s.overworld();
                level.setChunkForced(coreChunk.x, coreChunk.z, false);
                level.setChunkForced(backupTicket.x, backupTicket.z, false);
            });
        }
    }

    private static void awaitServer(LegacyClientContext client, LegacyClientContext.Server server,
                                    Predicate<ServerLevel> condition, int ticks, String description) {
        var ready = new AtomicBoolean();
        for (int tick = 0; tick < ticks; tick++) {
            server.runOnServer(s -> ready.set(condition.test(s.overworld())));
            if (ready.get()) return;
            client.waitTick();
        }
        throw new AssertionError("Server condition timed out: " + description);
    }

    private static void verifyShape(ServerLevel level, Rig rig) {
        BlockPos aperture = rig.at(0, 1, 0), pillar = rig.at(-1,1,0), floor = rig.at(0,0,1);
        var gap = rotatedProbe(rig.front(), .46,.46,.003, .54,.54,.105);
        var column = rotatedProbe(rig.front(), .20,.42,.21, .37,.58,.38);
        var mouth = level.getBlockState(aperture);
        var shape = mouth.getCollisionShape(level, aperture);
        check(rig.formed(level.getBlockState(rig.core())), "Server confirms " + rig.kind() + " assembly");
        check(!Shapes.joinIsNotEmpty(shape, gap, BooleanOp.AND),
                "The visible front opening has no invisible cubic wall: " + mouth + " " + shape.toAabbs());
        check(Shapes.joinIsNotEmpty(level.getBlockState(pillar).getCollisionShape(level, pillar), column, BooleanOp.AND),
                "The visible post retains a collision shape");
        check(Shapes.joinIsNotEmpty(level.getBlockState(floor).getCollisionShape(level, floor),
                Shapes.box(.4,.15,.4,.6,.31,.6), BooleanOp.AND), "The plinth retains collision across its full width");
        int probes = 0;
        for (var pos : BlockPos.betweenClosed(rig.at(-1,0,0), rig.at(1,2,rig.kind().depth() - 1))) {
            BlockState state = level.getBlockState(pos);
            if (!rig.formed(state) && !(state.is(rig.casing()) && CollectorMachineAssembly.assembled(state))) continue;
            for (var facing : Direction.Plane.HORIZONTAL) {
                var rotated = state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
                for (var from : Direction.values()) {
                    var port = CollectorMachineAssembly.pipePort(rotated, from);
                    check(port != null && port.seat() >= .5 && port.seat() < 1.5
                                    && Math.abs(port.x()) <= .51 && Math.abs(port.z()) <= .51,
                            "The pipe seats on the casing from " + from + " for " + rotated);
                    probes++;
                }
            }
        }
        check(probes == (rig.kind().depth() * 8 + 2) * 24,
                "All casing and controller roles were tested in four rotations and six directions");
        LOG.info("MDK_MACHINE_PORTS_OK id={} samples={}", rig.kind().id(), probes);
    }

    private static void await(LegacyClientContext client, Predicate<Minecraft> condition, String description) {
        for (int tick = 0; tick < 200; tick++) {
            if (client.computeOnClient(condition::test)) return;
            client.waitTick();
        }
        throw new AssertionError("Client condition timed out: " + description);
    }

    private static net.minecraft.world.phys.shapes.VoxelShape rotatedProbe(Direction front, double x, double y, double z,
                                                                          double xx, double yy, double zz) {
        return switch (front) {
            case EAST -> Shapes.box(1-zz,y,x,1-z,yy,xx);
            case SOUTH -> Shapes.box(1-xx,y,1-zz,1-x,yy,1-z);
            case WEST -> Shapes.box(z,y,1-xx,zz,yy,1-x);
            default -> Shapes.box(x,y,z,xx,yy,zz);
        };
    }

    private static void buildOutput(ServerLevel level, Rig rig) {
        var side = rig.front().getClockWise();
        var outlet = rig.at(1,1,1);
        for (int n = 1; n <= 8; n++)
            set(level, outlet.relative(side,n), CollectorEssenceIndustry.PIPE.get().defaultBlockState());
        var tail = outlet.relative(side,8).below();
        set(level, tail, CollectorEssenceIndustry.PIPE.get().defaultBlockState());
        IndustryClientTest.tank(level, tankCorner(rig));
    }

    private static BlockPos tankCorner(Rig rig) {
        var side = rig.front().getClockWise();
        var tail = rig.at(1,1,1).relative(side,8).below();
        return tail.relative(side, switch (side) { case WEST -> 3; case NORTH -> 2; default -> 1; });
    }

    private static void frame(LegacyClientContext client, LegacyClientContext.Server server, Rig rig,
                              double side, double front, double eye, String name) {
        var center = Vec3.atBottomCenterOf(BASE).relative(rig.front().getOpposite(), .47 * (rig.kind().depth() - 1));
        var camera = center.relative(rig.front().getClockWise(), side).relative(rig.front(), front).add(0, eye, 0);
        move(client, server, camera, center.add(0, 1.55, 0), GameType.SPECTATOR);
        client.waitTicks(4);
        IndustryClientTest.shot(client, name);
    }

    private static void move(LegacyClientContext client, LegacyClientContext.Server server, Vec3 camera, Vec3 target,
                             GameType mode) {
        Vec3 ray = target.subtract(camera);
        float yaw = (float) Math.toDegrees(Math.atan2(-ray.x, ray.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(ray.y, ray.horizontalDistance()));
        double feet = camera.y - 1.62;
        server.runOnServer(s -> {
            var player = s.getPlayerList().getPlayers().getFirst();
            player.setGameMode(mode);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(camera.x, feet, camera.z, yaw, pitch);
        });
        await(client, mc -> mc.player.distanceToSqr(camera.x, feet, camera.z) < .25, "camera at " + camera);
        client.waitTicks(2);
        client.runOnClient(mc -> {
            var delta = target.subtract(mc.player.getEyePosition());
            float actualYaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
            float actualPitch = (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
            mc.player.setYRot(actualYaw);
            mc.player.setXRot(actualPitch);
            mc.player.yRotO = actualYaw;
            mc.player.xRotO = actualPitch;
        });
        client.waitTicks(3);
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) { level.setBlockAndUpdate(pos, state); }
}
