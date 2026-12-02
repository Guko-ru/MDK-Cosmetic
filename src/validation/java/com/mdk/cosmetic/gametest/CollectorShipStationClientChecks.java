package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorResonanceData;
import com.mdk.cosmetic.CollectorShip;
import com.mdk.cosmetic.CollectorShipMechanismDamage;
import com.mdk.cosmetic.CollectorShipPose;
import com.mdk.cosmetic.CollectorShipSeat;
import com.mdk.cosmetic.CollectorShipStationBlockEntity;
import com.mdk.cosmetic.CollectorShipView;
import com.mdk.cosmetic.CollectorShipViewBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import com.mdk.cosmetic.client.CollectorShipViewClient;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Native mounted-pilot visual checks. Does not replace or add production renderer instrumentation. */
final class CollectorShipStationClientChecks {
    private static final BlockPos HELM = new BlockPos(4, 0, 0), CONSOLE = new BlockPos(3, 0, 0);
    private static final BlockPos OBSERVER_A = new BlockPos(6,0,2), OBSERVER_B = new BlockPos(4,0,3);
    private CollectorShipStationClientChecks() { }

    private record Station(boolean powered, float steering, float angle, int primary, int secondary) { }
    private record ServerState(boolean powered, int gear, Station helm, Station console, int first, int second) { }
    private record Presentation(Entity camera, CameraType type, boolean hideGui, float yaw, float pitch) { }

    /** Call after the ordinary right-click has mounted the helm, before the walking/cruising probes. */
    static void pilot(LegacyClientContext context, LegacyClientContext.World world, UUID id, BlockPos base) {
        var presentation = context.computeOnClient(game -> new Presentation(game.getCameraEntity(), game.options.getCameraType(),
                game.options.hideGui, game.player.getYRot(), game.player.getXRot()));
        var serverState = onServer(world, server -> serverState(server, id));
        check(serverState.powered && serverState.helm.powered && serverState.console.powered,
                "Both actual workshop stations follow the running engine");
        check(serverState.helm.primary == serverState.first && serverState.console.primary == serverState.first,
                "Actual station palette comes from the armor-bound memory");
        try {
            waitSynced(context, id, true, 0, -1);
            context.runOnClient(game -> {
                checkModels(game, id);
                CollectorShipAnimationChecks.pilot(game.player);
                game.setCameraEntity(game.player);
                game.options.setCameraType(CameraType.FIRST_PERSON);
                game.options.hideGui = false;
                look(game.player, hub(id));
            });
            context.waitTicks(4);
            context.takeScreenshot("ship-helm-pilot-first-person");
            photograph(context, id, "ship-helm-pilot-third-person-active");
            check(onServer(world, server -> serverState(server, id)).gear == serverState.gear,
                    "Pilot appearance validation leaves the actual gear unchanged");
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info(
                    "MDK_SHIP_STATIONS_OK firstPerson thirdPerson standingPose actualPalette bakedModels renderCopies");
        } finally {
            context.runOnClient(game -> {
                game.setCameraEntity(presentation.camera);
                game.options.setCameraType(presentation.type);
                game.options.hideGui = presentation.hideGui;
                game.player.setYRot(presentation.yaw);
                game.player.setXRot(presentation.pitch);
                game.player.yRotO = presentation.yaw;
                game.player.xRotO = presentation.pitch;
            });
        }
    }

    static void placeObservers(ServerLevel level, BlockPos base) {
        level.setBlockAndUpdate(base.offset(OBSERVER_A),
                CollectorShipView.BLOCK.get().defaultBlockState().setValue(CollectorShipView.FACING, Direction.EAST));
        level.setBlockAndUpdate(base.offset(OBSERVER_B),
                CollectorShipView.BLOCK.get().defaultBlockState().setValue(CollectorShipView.FACING, Direction.SOUTH));
    }

    static void camerasAndSteering(LegacyClientContext context, LegacyClientContext.World world, UUID id) {
        await(context, "two active replicated views", game -> CollectorShipRenderer.viewPoints(id).stream()
                .filter(CollectorShipView.CameraPoint::active).count() == 2);
        context.runOnClient(game -> {
            game.options.setCameraType(CameraType.FIRST_PERSON);
            f5(game);
            check(game.options.getCameraType() == CameraType.THIRD_PERSON_BACK, "F5 native rear view");
            f5(game);
            check(game.options.getCameraType() == CameraType.THIRD_PERSON_FRONT, "F5 native front view");
            f5(game);
            check(OBSERVER_A.equals(staticField(CollectorShipViewClient.class, "lensCell")), "F5 selects first actual mounted view");
        });
        context.waitTicks(3);
        context.takeScreenshot("camera-mounted-first");
        float startYaw = onServer(world, server -> flightPose(server, id).yaw());
        float right = turn(context, world, id, GLFW.GLFW_KEY_D);
        check(Math.abs(Mth.wrapDegrees(onServer(world, server -> flightPose(server, id).yaw()) - startYaw)) > 3,
                "Holding the native steering key rotates the real ship with the observer enabled");
        float left = turn(context, world, id, GLFW.GLFW_KEY_A);
        check(right * left < 0 && Math.abs(right) > 25 && Math.abs(left) > 25,
                "The synced wheel turns both ways with opposite signs");
        await(context, "wheel returns to center", game -> Math.abs(clientStation(id, HELM).wheelAngle(1)) < 3);
        context.runOnClient(game -> {
            check(CollectorShipViewClient.frame(1) != null && OBSERVER_A.equals(staticField(CollectorShipViewClient.class, "lensCell")),
                    "First observer remains stable during real ship steering");
            f5(game);
            check(OBSERVER_B.equals(staticField(CollectorShipViewClient.class, "lensCell")), "F5 selects the exact second actual observer");
        });
        context.waitTicks(3);
        context.takeScreenshot("camera-mounted-second");
        context.runOnClient(game -> {
            f5(game);
            check(game.options.getCameraType() == CameraType.FIRST_PERSON, "The second observer exits to native first person");
            f5(game);
            f5(game);
            f5(game);
        });
        world.getServer().runOnServer(server -> {
            var observer = observer(server, id, OBSERVER_A);
            CollectorShipMechanismDamage.disable(observer);
            check(observer.stateKey().equals("disabled"), "The actual server observer entered the disabled state");
            server.getPlayerList().getPlayers().getFirst().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
        });
        await(context, "disabled observer exits to first person", game -> {
            var observer = CollectorShipRenderer.observer(id, OBSERVER_A);
            return observer != null && !observer.active() && !CollectorShipViewClient.custom()
                    && game.options.getCameraType() == CameraType.FIRST_PERSON && game.player.getMainHandItem().is(MDKCosmetic.POWER_ESSENCE.get());
        });
        context.takeScreenshot("camera-mounted-disabled");
        context.runOnClient(game -> {
            f5(game);
            f5(game);
            f5(game);
            check(OBSERVER_B.equals(staticField(CollectorShipViewClient.class, "lensCell")), "F5 skips the broken lens and still selects the second lens");
        });
        context.waitTicks(3);
        context.takeScreenshot("camera-mounted-single");
        context.runOnClient(game -> {
            PacketDistributor.sendToServer(new CollectorShip.AirUse(id, OBSERVER_A));
        });
        await(context, "real shard repair packet starts the timer", game -> CollectorShipRenderer.observer(id, OBSERVER_A).stateKey().equals("repairing"));
        context.waitTicks(35);
        check(onServer(world,server -> CollectorShipMechanismDamage.repairing(observer(server,id,OBSERVER_A))
                && server.getPlayerList().getPlayers().getFirst().getMainHandItem().isEmpty()),
                "Repair is still timed and consumes one actual shard");
        await(context, "repair synchronizes active observer", game -> {
            var observer = CollectorShipRenderer.observer(id, OBSERVER_A);
            return observer.active() && observer.openness(1) > .9;
        });
        context.runOnClient(game -> {
            f5(game);
            f5(game);
            f5(game);
            f5(game);
            check(OBSERVER_A.equals(staticField(CollectorShipViewClient.class, "lensCell"))
                    && CollectorShipViewClient.frame(1) != null, "The repaired first observer rejoins the native F5 cycle");
        });
        context.waitTicks(3);
        context.takeScreenshot("camera-mounted-repaired");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_REAL_SHIP_CAMERAS_OK two live lenses, exact F5 order, native hull steering, wheel angles {}/{} degrees, damage reset and shard repair", left, right);
    }

    private static float turn(LegacyClientContext context, LegacyClientContext.World world, UUID id, int key) {
        LegacyClientContext.HELD.add(key);
        try {
            await(context, "native steering rotates the mounted wheel " + key,
                    game -> Math.abs(clientStation(id, HELM).wheelAngle(1)) > 27);
            float client = context.computeOnClient(game -> clientStation(id, HELM).wheelAngle(1));
            float server = onServer(world, s -> serverState(s, id).helm.angle);
            check(client * server > 0 && Math.abs(server) > 20, "The moving wheel agrees on client and server");
            return client;
        } finally {
            LegacyClientContext.HELD.remove(key);
            await(context, "wheel eases to center after steering release", game -> Math.abs(clientStation(id, HELM).wheelAngle(1)) < 3);
        }
    }

    private static CollectorShipViewBlockEntity observer(MinecraftServer server, UUID id, BlockPos relative) {
        var workshop = field(flight(server,id),"workshop");
        var level = (ServerLevel) invoke(workshop,"level");
        return (CollectorShipViewBlockEntity) level.getBlockEntity((BlockPos) invoke(workshop,"pos",new Class<?>[]{BlockPos.class},relative));
    }

    private static CollectorShipPose flightPose(MinecraftServer server, UUID id) {
        return (CollectorShipPose) invoke(field(flight(server,id), "ship"), "pose");
    }

    private static void await(LegacyClientContext context, String description, Predicate<Minecraft> ready) {
        for(int tick=0;tick<200;tick++) {
            if(context.computeOnClient(ready::test))return;
            context.waitTick();
        }
        throw new AssertionError("Did not observe " + description);
    }

    private static void f5(Minecraft game) {
        boolean previous = LegacyClientContext.DISPATCHING_INPUT;
        LegacyClientContext.DISPATCHING_INPUT = true;
        try {
            long window = game.getWindow().getWindow();
            game.keyboardHandler.keyPress(window, GLFW.GLFW_KEY_F5, 0, GLFW.GLFW_PRESS, 0);
            game.keyboardHandler.keyPress(window, GLFW.GLFW_KEY_F5, 0, GLFW.GLFW_RELEASE, 0);
        } finally {
            LegacyClientContext.DISPATCHING_INPUT = previous;
        }
    }

    private static void waitSynced(LegacyClientContext context, UUID id, boolean powered, int steering, int palette) {
        for (int tick = 0; tick < 80; tick++) {
            if (context.computeOnClient(game -> {
                var helm = clientStation(id, HELM);
                var console = clientStation(id, CONSOLE);
                return helm != null && console != null && helm.powered() == powered && console.powered() == powered
                        && Math.abs(helm.steering() - steering) < .001
                        && (palette < 0 || helm.primary() == palette && console.primary() == palette);
            })) {
                context.runOnClient(game -> checkRenderCopies(id, powered, steering));
                return;
            }
            context.waitTick();
        }
        throw new AssertionError("Native station visual state did not synchronize: powered=" + powered + " steering=" + steering + " palette=" + palette);
    }

    private static void checkRenderCopies(UUID id, boolean powered, int steering) {
        for (var relative : new BlockPos[]{HELM, CONSOLE}) {
            var part = clientPart(id, relative);
            var tag = (CompoundTag) field(part, "visual");
            var station = clientStation(id, relative);
            check(tag != null && tag.getBoolean("EnginePowered") == powered
                    && Math.abs(tag.getFloat("Steering") - steering) < .001,
                    "Cached render-part NBT contains the authoritative engine/steering values");
            check(tag.getInt("ResonancePrimary") == station.primary() && tag.getInt("ResonanceSecondary") == station.secondary(),
                    "The renderer-owned block entity consumes its synchronized palette tags");
            check(Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(station) != null,
                    "The moving station copy has an actual registered animated renderer");
        }
    }

    private static void checkModels(Minecraft game, UUID id) {
        var manager = game.getModelManager();
        for (String path : new String[]{"collector_ship_helm_wheel", "collector_ship_helm_body_lights",
                "collector_ship_helm_wheel_lights", "collector_ship_control_body_lights"}) {
            var model = manager.getModel(ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "block/" + path)));
            check(model != manager.getMissingModel() && !model.getQuads(null, null, RandomSource.create(1)).isEmpty(),
                    "Native resource load bakes the station mesh " + path);
        }
        for (var relative : new BlockPos[]{HELM, CONSOLE}) {
            var station = clientStation(id, relative);
            check(station.getBlockState().getRenderShape() == RenderShape.MODEL, "Station casing participates in the cached hull mesh");
            var model = game.getBlockRenderer().getBlockModel(station.getBlockState());
            check(model != manager.getMissingModel() && !model.getQuads(station.getBlockState(), null, RandomSource.create(1)).isEmpty(),
                    "The stationary casing has real baked geometry");
        }
        check(CollectorShipRenderer.visualStats().stream().anyMatch(s -> s.id().equals(id) && s.frames() > 0 && s.vertices() > 0),
                "The native renderer is submitting the actual detached hull");
    }

    private static void photograph(LegacyClientContext context, UUID id, String name) {
        context.runOnClient(game -> {
            var pose = CollectorShipRenderer.renderPose(id);
            var station = clientStation(id, HELM);
            var facing = station.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
            var local = Vec3.atLowerCornerOf(HELM).add(facing.getStepX() * 3.2 + 2.7, 1.95,
                    facing.getStepZ() * 3.2 - .7);
            var point = pose.toWorld(local);
            var camera = new ArmorStand(game.level, point.x, point.y, point.z);
            camera.xOld = camera.xo = point.x; camera.yOld = camera.yo = point.y; camera.zOld = camera.zo = point.z;
            look(camera, pose.toWorld(Vec3.atLowerCornerOf(HELM).add(0, .45, -.2)));
            game.options.setCameraType(CameraType.FIRST_PERSON);
            game.options.hideGui = true;
            game.setCameraEntity(camera);
        });
        context.waitTicks(3);
        context.takeScreenshot(name);
        context.runOnClient(game -> { game.setCameraEntity(game.player); game.options.hideGui = false; });
    }

    private static Vec3 hub(UUID id) {
        var helm = clientStation(id, HELM);
        var facing = helm.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        return CollectorShipRenderer.renderPose(id).toWorld(Vec3.atLowerCornerOf(HELM).add(
                facing.getStepX() * .175, .4375, facing.getStepZ() * .175));
    }

    private static void look(Entity actor, Vec3 target) {
        var direction = target.subtract(actor.getEyePosition());
        actor.setYRot((float) (Mth.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG));
        actor.setXRot((float) (-Mth.atan2(direction.y, direction.horizontalDistance()) * Mth.RAD_TO_DEG));
        actor.yRotO = actor.getYRot(); actor.xRotO = actor.getXRot();
        actor.setYHeadRot(actor.getYRot());
        if (actor instanceof net.minecraft.world.entity.LivingEntity living) living.yHeadRotO = actor.getYRot();
    }

    private static Object clientPart(UUID id, BlockPos relative) {
        var ship = ((Map<?, ?>) staticField(CollectorShipRenderer.class, "SHIPS")).get(id);
        return ship == null ? null : ((Map<?, ?>) field(ship, "parts")).get(relative);
    }
    private static CollectorShipStationBlockEntity clientStation(UUID id, BlockPos relative) {
        var part = clientPart(id, relative);
        return part == null ? null : (CollectorShipStationBlockEntity) field(part, "entity");
    }
    private static ServerState serverState(MinecraftServer server, UUID id) {
        var flight = flight(server, id);
        var workshop = field(flight, "workshop");
        var level = (net.minecraft.server.level.ServerLevel) invoke(workshop, "level");
        var helm = (CollectorShipStationBlockEntity) level.getBlockEntity((BlockPos) invoke(workshop, "pos", new Class<?>[]{BlockPos.class}, HELM));
        var console = (CollectorShipStationBlockEntity) level.getBlockEntity((BlockPos) invoke(workshop, "pos", new Class<?>[]{BlockPos.class}, CONSOLE));
        double phase = server.overworld().getGameTime() * .002;
        var resonance = memory(server, id).resonance();
        return new ServerState((Boolean) field(flight, "powered"), (Integer) field(flight, "gear"),
                snapshot(helm), snapshot(console), resonance.palette(phase), resonance.palette(phase + .18));
    }
    private static Station snapshot(CollectorShipStationBlockEntity station) {
        return new Station(station.powered(), station.steering(), station.wheelAngle(0), station.primary(), station.secondary());
    }
    private static CollectorMemoryCoreBlockEntity memory(MinecraftServer server, UUID id) {
        return (CollectorMemoryCoreBlockEntity) invoke(field(flight(server, id), "workshop"), "memory");
    }
    private static Object flight(MinecraftServer server, UUID id) {
        try {
            var method = Class.forName("com.mdk.cosmetic.CollectorAirships").getDeclaredMethod("flights", MinecraftServer.class);
            method.setAccessible(true);
            var result = ((Map<?, ?>) method.invoke(null, server)).get(id);
            check(result != null, "The authoritative station probe flight exists");
            return result;
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static Object staticField(Class<?> type, String name) {
        try { var field = type.getDeclaredField(name); field.setAccessible(true); return field.get(null); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static Object field(Object target, String name) {
        try { var field = target.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(target); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static void setField(Object target, String name, Object value) {
        try { Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target, value); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static Object invoke(Object target, String name) { return invoke(target, name, new Class<?>[0]); }
    private static Object invoke(Object target, String name, Class<?>[] types, Object... values) {
        try { var method = target.getClass().getDeclaredMethod(name, types); method.setAccessible(true); return method.invoke(target, values); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static <T> T onServer(LegacyClientContext.World world, Function<MinecraftServer, T> action) {
        var value = new AtomicReference<T>();
        world.getServer().runOnServer(server -> value.set(action.apply(server)));
        return value.get();
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
