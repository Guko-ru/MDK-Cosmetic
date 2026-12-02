package com.mdk.cosmetic;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;

@EventBusSubscriber(modid = MDKCosmetic.MOD_ID)
public final class CollectorSaturationSync {
    private static final Map<ServerPlayer, Float> SENT = new WeakHashMap<>();

    private CollectorSaturationSync() {}

    @SubscribeEvent
    public static void sync(PlayerTickEvent.Post event) {
        if (!(event.player() instanceof ServerPlayer player) || player.isSpectator()
                || player.isCreative() || player.tickCount % 4 != 0) return;
        var food = player.getFoodData();
        float saturation = food.getSaturationLevel();
        Float previous = SENT.put(player, saturation);
        // Vanilla sends this value on health/food changes and when saturation reaches zero.
        // Send intermediate changes to this player so the HUD can measure exhaustion in multiplayer.
        if (previous == null || previous != saturation) {
            player.connection.send(new ClientboundSetHealthPacket(player.getHealth(), food.getFoodLevel(), saturation));
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SENT.remove(player);
    }
}
