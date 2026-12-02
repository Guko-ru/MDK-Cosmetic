package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.eyes.BodyNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import org.slf4j.LoggerFactory;

/** Tracks the scenario's packets at the server, client ingress and installed pose. */
public final class BodyStrikeTrace {
    private static final boolean ENABLED = "true".equalsIgnoreCase(System.getenv("MDK_BODY_CONTEXT_LAN"));
    private static final String GUEST = "BodyContextGuest";
    private static final List<Integer> SENT = new ArrayList<>();
    private static final List<Integer> ACCEPTED = new ArrayList<>();
    private static BodyContextLanTest.Action latestInstalled;
    private static int pausedItem = -1;

    private BodyStrikeTrace() {}

    static synchronized void pauseWindow(Item item) {
        pausedItem = BuiltInRegistries.ITEM.getId(item);
        SENT.clear();
        ACCEPTED.clear();
        latestInstalled = null;
    }

    static synchronized List<Integer> sent() { return List.copyOf(SENT); }
    static synchronized List<Integer> accepted() { return List.copyOf(ACCEPTED); }
    static synchronized BodyContextLanTest.Action latestInstalled() { return latestInstalled; }

    static synchronized void endWindow() { pausedItem = -1; }

    public static void relayInput(ServerPlayer player, BodyNetwork.Strike strike) {
        if (!ENABLED || !player.getScoreboardName().equals(GUEST)) return;
        int held = BuiltInRegistries.ITEM.getId(player.getItemInHand(strike.hand()).getItem());
        LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_BODY_STRIKE relay-input tick={} held={} item={} hand={} variant={} body={} combat={}",
                player.serverLevel().getGameTime(), held, strike.item(), strike.hand(), strike.variant(),
                BodyNetwork.enabled(player, BodyNetwork.Feature.BODY), BodyNetwork.enabled(player, BodyNetwork.Feature.COMBAT));
    }

    public static synchronized void relayOutput(ServerPlayer player, BodyNetwork.Strike strike) {
        if (!ENABLED || !player.getScoreboardName().equals(GUEST)) return;
        var recipients = player.serverLevel().getChunkSource().chunkMap.getPlayers(player.chunkPosition(), false)
                .stream().filter(viewer -> viewer != player && viewer.connection.hasChannel(BodyNetwork.Strike.TYPE))
                .map(ServerPlayer::getScoreboardName).toList();
        LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_BODY_STRIKE relayed tick={} item={} hand={} variant={} recipients={}",
                player.serverLevel().getGameTime(), strike.item(), strike.hand(), strike.variant(), recipients);
        if (!recipients.isEmpty() && pausedItem == strike.item()) SENT.add(strike.variant());
    }

    public static void ingress(BodyNetwork.Strike strike) {
        if (!ENABLED) return;
        var level = Minecraft.getInstance().level;
        var actor = level == null ? null : level.getEntity(strike.actor());
        LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_BODY_STRIKE client-ingress actor={} actorTick={} item={} hand={} variant={}",
                actor == null ? "missing:" + strike.actor() : actor.getScoreboardName(),
                actor == null ? -1 : actor.tickCount, strike.item(), strike.hand(), strike.variant());
    }

    public static synchronized void accept(AbstractClientPlayer actor, BodyNetwork.Strike strike) {
        if (!ENABLED || !actor.getScoreboardName().equals(GUEST)) return;
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_STRIKE accepted actorTick={} item={} hand={} variant={}",
                actor.tickCount, strike.item(), strike.hand(), strike.variant());
        if (pausedItem == strike.item()) {
            ACCEPTED.add(strike.variant());
            latestInstalled = BodyContextLanTest.action(actor, 0);
        }
    }
}
