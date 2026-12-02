package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorInteractionMotion.Motion;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyInteractions;
import com.mdk.cosmetic.client.VoidTraderRenderer;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.eyes.BodyNetwork.Feature;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.progression.VoidTrader;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;

/** Both clients run the released JAR and connect to a third JVM running a dedicated server. */
public final class DedicatedLanClientTest implements LegacyClientContext.Fixture {
    private static final String OPERATOR = "MDKOperator";
    private static final String GUEST = "MDKGuest";
    private static final BlockPos CHEST = new BlockPos(0, 108, 0);
    private static final double START = -1.72;

    @Override
    public void runTest(LegacyClientContext context) {
        try (var fixture = LanClientFixture.external(Path.of(System.getProperty("mdkcosmetic.dedicatedLanExchange")))) {
            int port = Integer.parseInt(fixture.read("port"));
            context.runOnClient(game -> ConnectScreen.startConnecting(new TitleScreen(), game,
                    new ServerAddress("127.0.0.1", port), new ServerData("MDK QA", "127.0.0.1:" + port, ServerData.Type.OTHER),
                    false, null));
            fixture.await(context, "connection to the separate dedicated server", game -> game.level != null && game.player != null
                    && game.getSingleplayerServer() == null && game.screen == null);
            boolean operator = context.computeOnClient(game -> game.player.getGameProfile().getName().equals(OPERATOR));
            fixture.signal(operator ? "operator-connected" : "guest-connected");
            if (operator) operator(context, fixture);
            else guest(context, fixture);
            if (Boolean.getBoolean("mdkcosmetic.dedicatedIndustry")) DedicatedIndustryChecks.run(context, fixture, operator);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DEDICATED_LAN_OK {}", operator ? OPERATOR : GUEST);
        }
    }

    private static void operator(LegacyClientContext context, LanClientFixture fixture) {
        fixture.await(context, "survival operator has the dedicated admin command", 180, game -> fixture.has("staged")
                && !game.player.getAbilities().instabuild && hasAdminCommand(game) && peer(game, GUEST) != null && targetChest(game));
        fixture.await(context, "creative guest could not grant itself an item", game -> fixture.has("guest-denied"));
        context.runOnClient(game -> game.getConnection().sendCommand("mdkadmin give " + peer(game, GUEST).getUUID()
                + " item \"mdkcosmetic:collector_essence_pipe\" 7"));
        fixture.await(context, "grant to the guest UUID arrived in the real inventory", game -> fixture.has("guest-grant"));

        context.runOnClient(BlockInteractionLanTest::nativeUse);
        fixture.await(context, "native chest opens after an animated step", game -> game.screen instanceof ContainerScreen
                && game.player.getZ() > START + .35 && chestContact(game.player));
        fixture.await(context, "dedicated peer confirms the chest animation", game -> fixture.has("guest-chest-pose"));
        context.runOnClient(game -> {
            game.player.closeContainer();
            PacketDistributor.sendToServer(new BodyNetwork.Update(BodyClient.flags(game.player) & ~Feature.BLOCK_ACTIONS.bit()));
        });
        fixture.signal("reset-chest-position");
        fixture.await(context, "position reset with opt-out active", game -> fixture.has("chest-position-reset") && game.screen == null && targetChest(game)
                && Math.abs(game.player.getZ() - START) < .10 && blockAnimationsOff(game.player));
        fixture.await(context, "peer sees opt-out and the closed chest", game -> fixture.has("guest-opt-out"));
        context.runOnClient(BlockInteractionLanTest::nativeUse);
        fixture.await(context, "native chest still opens with block animations off", game -> game.screen instanceof ContainerScreen
                && Math.abs(game.player.getZ() - START) < .12 && !chestContact(game.player));
        fixture.await(context, "peer sees an open chest with no contact animation", game -> fixture.has("guest-chest-plain"));
        fixture.await(context, "non-operator tried the new summon command", game -> fixture.has("guest-summon-denied"));
        context.runOnClient(game -> game.getConnection().sendCommand("mdkadmin give " + peer(game, GUEST).getUUID()
                + " entity \"mdkcosmetic:void_trader\""));
        fixture.await(context, "operator tracks the packaged T4 wayfarer and renderer", DedicatedLanClientTest::armoredWayfarer);
        fixture.signal("wayfarer-" + context.computeOnClient(game -> wayfarer(game).getUUID()));
        fixture.await(context, "guest tracks the same UUID from the packaged mod", game -> fixture.has("guest-shared-wayfarer"));
    }

    private static void guest(LegacyClientContext context, LanClientFixture fixture) {
        fixture.await(context, "unprivileged creative guest staged", 180, game -> fixture.has("staged") && game.player.getAbilities().instabuild
                && peer(game, OPERATOR) != null && game.player.getX() > 2 && game.player.getX() < 3);
        context.runOnClient(game -> {
            if (hasAdminCommand(game)) throw new AssertionError("Non-op creative player received the admin command");
            game.getConnection().sendCommand("mdkadmin give " + GUEST + " item \"mdkcosmetic:collector_essence_pipe\" 1");
        });
        context.waitTicks(12);
        if (context.computeOnClient(DedicatedLanClientTest::pipes) != 0)
            throw new AssertionError("Non-op creative player received items through an unauthorized command");
        fixture.signal("guest-denied");
        fixture.await(context, "exactly seven pipes granted via UUID", game -> pipes(game) == 7);
        fixture.signal("guest-grant");

        fixture.await(context, "animated contact from remote survival player", game -> chestContact(peer(game, OPERATOR)) && openNess(game) > .25f);
        context.takeScreenshot("dedicated-chest-contact");
        fixture.signal("guest-chest-pose");
        fixture.await(context, "peer's block setting synced and chest fully closed", game -> blockAnimationsOff(peer(game, OPERATOR))
                && openNess(game) < .08f);
        fixture.signal("guest-opt-out");
        fixture.await(context, "unanimated chest reopens on a separate JVM", game -> openNess(game) > .25f);
        for (int i = 0; i < 12; i++) {
            if (context.computeOnClient(game -> chestContact(peer(game, OPERATOR))))
                throw new AssertionError("Block-contact animation broadcast after opting out");
            context.waitTick();
        }
        context.takeScreenshot("dedicated-chest-opt-out");
        fixture.signal("guest-chest-plain");
        context.runOnClient(game -> game.getConnection().sendCommand("mdkadmin give " + GUEST
                + " entity \"mdkcosmetic:void_trader\""));
        context.waitTicks(12);
        if (context.computeOnClient(game -> wayfarer(game) != null))
            throw new AssertionError("Non-op creative player spawned a wayfarer");
        fixture.signal("guest-summon-denied");
        fixture.await(context, "guest sees the same armored T4 wayfarer", game -> armoredWayfarer(game)
                && fixture.has("wayfarer-" + wayfarer(game).getUUID()));
        fixture.signal("guest-shared-wayfarer");
    }

    private static boolean targetChest(Minecraft game) {
        return game.player.onGround() && game.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(CHEST);
    }

    private static boolean hasAdminCommand(Minecraft game) {
        return game.getConnection().getCommands().getRoot().getChild("mdkadmin") != null;
    }

    private static int pipes(Minecraft game) {
        return game.player.getInventory().countItem(CollectorEssenceIndustry.PIPE_ITEM.get());
    }

    private static float openNess(Minecraft game) {
        return game.level.getBlockEntity(CHEST) instanceof ChestBlockEntity chest ? chest.getOpenNess(1) : 0;
    }

    private static boolean blockAnimationsOff(AbstractClientPlayer player) {
        if (player == null) return false;
        int flags = BodyClient.flags(player);
        return Feature.BODY.in(flags) && !Feature.BLOCK_ACTIONS.in(flags);
    }

    private static boolean chestContact(AbstractClientPlayer player) {
        if (player == null) return false;
        var pose = BodyInteractions.pose(player, 0);
        return pose != null && pose.motion() == Motion.CHEST_OPEN && pose.target().distanceToSqr(Vec3.atCenterOf(CHEST)) < .4;
    }

    private static AbstractClientPlayer peer(Minecraft game, String name) {
        return game.level.players().stream().filter(player -> player.getGameProfile().getName().equals(name)).findFirst().orElse(null);
    }

    private static VoidTrader wayfarer(Minecraft game) {
        var matches = game.level.getEntitiesOfClass(VoidTrader.class, new AABB(CHEST).inflate(15));
        return matches.size() == 1 ? matches.getFirst() : null;
    }

    private static boolean armoredWayfarer(Minecraft game) {
        var trader = wayfarer(game);
        return trader != null && CollectorArmorTiers.fullSet(trader, 4)
                && game.getEntityRenderDispatcher().getRenderer(trader) instanceof VoidTraderRenderer;
    }
}
