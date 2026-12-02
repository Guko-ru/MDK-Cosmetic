package com.mdk.cosmetic.eyes;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import com.mdk.cosmetic.platform.ForgePayloads;
import com.mdk.cosmetic.platform.ForgePayloads.Registration;

import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;

/** Shares body preferences and the chosen variant of each weapon swing. Locomotion stays client-side. */
public final class BodyNetwork {
    private static final String KEY = "MDKExpressionBody";
    private static final String VERSION_KEY = "MDKExpressionBodyVersion";
    private static final int PROFILE_INTERVAL = 5;

    public enum Feature {
        BODY, BREATHING, IDLE, CROUCH, WALK, SPRINT, SLEEP, CLIMB, COMBAT, JOINTS, BLOCK_ACTIONS;

        public int bit() { return 1 << ordinal(); }
        public boolean in(int flags) { return (flags & bit()) != 0; }
    }

    public static final int ALL = (1 << Feature.values().length) - 1;
    // All animation flags are enabled by default. Armor hiding is a separate, opt-in preference.
    private static final int LEGACY_HIDE_ARMOR = 1 << 16;
    public static final int HIDE_ARMOR = 0b1111 << 17;

    public static int armorBit(net.minecraft.world.entity.EquipmentSlot slot) {
        return slot.getType() == net.minecraft.world.entity.EquipmentSlot.Type.HUMANOID_ARMOR ? armorBit(slot.getIndex()) : 0;
    }

    // The inventory indexes the four armor slots from boots (0) to helmet (3).
    public static int armorBit(int index) {
        return index >= 0 && index < 4 ? 1 << (17 + index) : 0;
    }

    public static int normalizeProfile(int flags) {
        return ((flags & LEGACY_HIDE_ARMOR) != 0 ? flags | HIDE_ARMOR : flags) & PROFILE_MASK;
    }
    public static final int PROFILE_MASK = ALL | HIDE_ARMOR;

    private BodyNetwork() {}

    public record Update(int flags) implements CustomPacketPayload {
        public static final Type<Update> TYPE = BodyNetwork.type("body_update");
        public static final StreamCodec<RegistryFriendlyByteBuf, Update> CODEC =
                StreamCodec.of((buffer, value) -> buffer.writeVarInt(value.flags), buffer -> new Update(buffer.readVarInt()));

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Sync(UUID owner, int flags) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = BodyNetwork.type("body_sync");
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of((buffer, value) -> {
            buffer.writeUUID(value.owner);
            buffer.writeVarInt(value.flags);
        }, buffer -> new Sync(buffer.readUUID(), buffer.readVarInt()));

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Strike(int actor, InteractionHand hand, int item, int variant) implements CustomPacketPayload {
        public static final Type<Strike> TYPE = BodyNetwork.type("body_strike");
        public static final StreamCodec<RegistryFriendlyByteBuf, Strike> CODEC = StreamCodec.of((buffer, strike) -> {
            buffer.writeVarInt(strike.actor);
            buffer.writeBoolean(strike.hand == InteractionHand.OFF_HAND);
            buffer.writeVarInt(strike.item);
            buffer.writeVarInt(strike.variant);
        }, buffer -> new Strike(buffer.readVarInt(), buffer.readBoolean() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
                buffer.readVarInt(), buffer.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Flight(UUID owner, boolean flying) implements CustomPacketPayload {
        public static final Type<Flight> TYPE = BodyNetwork.type("body_flight");
        public static final StreamCodec<RegistryFriendlyByteBuf, Flight> CODEC = StreamCodec.of((buf, value) -> {
            buf.writeUUID(value.owner);
            buf.writeBoolean(value.flying);
        }, buf -> new Flight(buf.readUUID(), buf.readBoolean()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private static final java.util.Set<ServerPlayer> FLYING = java.util.Collections.newSetFromMap(new WeakHashMap<>());

    private static void flightChanged(ServerPlayer player) {
        boolean flying = player.getAbilities().flying;
        if (!(flying ? FLYING.add(player) : FLYING.remove(player))) return;
        var message = new Flight(player.getUUID(), flying);
        for (var viewer : player.level().getChunkSource().chunkMap.getPlayers(player.chunkPosition(), false)) {
            if (viewer != player && com.mdk.cosmetic.platform.ForgePayloads.available(viewer.connection.getConnection(), Flight.TYPE)) ForgePayloads.sendToPlayer(viewer, message);
        }
    }

    private static final class SwingBurst {
        long tick;
        int count;
    }
    private static final WeakHashMap<ServerPlayer, SwingBurst> SWINGS = new WeakHashMap<>();

    private static final class ProfileDelivery {
        long lastSent = Long.MIN_VALUE;
        boolean pending;
    }

    private static final WeakHashMap<ServerPlayer, ProfileDelivery> PROFILES = new WeakHashMap<>();

    private static void updateProfile(ServerPlayer player, int requested) {
        int desired = normalizeProfile(requested);
        if (desired == flags(player)) return;
        var data = player.getPersistentData();
        // Preserve the last preference even if the player disconnects before the next broadcast.
        data.putInt(KEY, desired);
        data.putInt(VERSION_KEY, 3);
        var delivery = PROFILES.computeIfAbsent(player, ignored -> new ProfileDelivery());
        delivery.pending = true;
        publishProfile(player, delivery);
    }

    private static void publishProfile(ServerPlayer player, ProfileDelivery delivery) {
        long now = player.level().getGameTime();
        if (delivery.lastSent != Long.MIN_VALUE && now >= delivery.lastSent
                && now - delivery.lastSent < PROFILE_INTERVAL) return;
        delivery.lastSent = now;
        delivery.pending = false;
        ForgePayloads.sendToPlayersTrackingEntityAndSelf(player, profile(player));
    }

    private static void relayStrike(ServerPlayer actor, Strike strike) {
        var held = actor.getItemInHand(strike.hand);
        if (held.isEmpty() || strike.variant < 0 || strike.variant > 31 || !enabled(actor, Feature.BODY) || !enabled(actor, Feature.COMBAT)
                || BuiltInRegistries.ITEM.getId(held.getItem()) != strike.item) return;
        long now = actor.level().getGameTime();
        var budget = SWINGS.computeIfAbsent(actor, ignored -> new SwingBurst());
        if (budget.tick != now) {
            budget.tick = now;
            budget.count = 0;
        }
        // More than one genuine swing can arrive in the same server tick after a stall.
        if (budget.count >= 4) return;
        budget.count++;
        var packet = new Strike(actor.getId(), strike.hand, strike.item, strike.variant);
        for (var viewer : actor.level().getChunkSource().chunkMap.getPlayers(actor.chunkPosition(), false)) {
            if (viewer != actor && com.mdk.cosmetic.platform.ForgePayloads.available(viewer.connection.getConnection(), Strike.TYPE)) ForgePayloads.sendToPlayer(viewer, packet);
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String key) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, key));
    }

    private static Sync profile(ServerPlayer player) {
        int current=flags(player);
        // 1.20.33 clients understand the single hide-all bit.
        int wire=(current & HIDE_ARMOR) == HIDE_ARMOR ? current | LEGACY_HIDE_ARMOR : current;
        return new Sync(player.getUUID(), wire);
    }

    public static boolean enabled(ServerPlayer player, Feature feature) { return feature.in(flags(player)); }

    private static int flags(ServerPlayer player) {
        var data = player.getPersistentData();
        if (!data.contains(KEY)) return ALL;
        int flags = data.getIntOr(KEY, 0);
        if (!data.contains(VERSION_KEY)) flags |= Feature.BLOCK_ACTIONS.bit();
        int result = normalizeProfile(flags);
        if (data.getIntOr(VERSION_KEY, 0) < 3) {
            data.putInt(KEY, result);
            data.putInt(VERSION_KEY, 3);
        }
        return result;
    }

    public static void register(BusGroup bus) {
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener((Registration event) -> {
            var registrar = event.registrar("1");
            registrar.optional().playBidirectional(Strike.TYPE, Strike.CODEC, (strike, context) -> {
                if (context.flow().isServerbound()) {
                    if (context.player() instanceof ServerPlayer actor) relayStrike(actor, strike);
                } else {
                    com.mdk.cosmetic.client.eyes.BodyClient.receive(strike);
                }
            });
            registrar.optional().playToClient(Flight.TYPE, Flight.CODEC, (flight, context) ->
                    com.mdk.cosmetic.client.eyes.BodyClient.receive(flight));
            registrar.playToServer(Update.TYPE, Update.CODEC, (message, context) -> {
                if (context.player() instanceof ServerPlayer player) updateProfile(player, message.flags);
            });
            registrar.playToClient(Sync.TYPE, Sync.CODEC, (message, context) ->
                    com.mdk.cosmetic.client.eyes.BodyClient.receive(message));
        });
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) ForgePayloads.sendToPlayer(player, profile(player));
        });
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener((PlayerTickEvent.Post event) -> {
            if (!(event.player() instanceof ServerPlayer player)) return;
            flightChanged(player);
            if (PROFILES.isEmpty()) return;
            var delivery = PROFILES.get(player);
            if (delivery != null && delivery.pending) publishProfile(player, delivery);
        });
        net.minecraftforge.event.entity.player.PlayerEvent.StartTracking.BUS.addListener((PlayerEvent.StartTracking event) -> {
            if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer owner) {
                ForgePayloads.sendToPlayer(viewer, profile(owner));
                if (com.mdk.cosmetic.platform.ForgePayloads.available(viewer.connection.getConnection(), Flight.TYPE)) ForgePayloads.sendToPlayer(viewer,
                        new Flight(owner.getUUID(), owner.getAbilities().flying));
            }
        });
        net.minecraftforge.event.entity.player.PlayerEvent.Clone.BUS.addListener((PlayerEvent.Clone event) -> {
            if (event.getOriginal() instanceof ServerPlayer player) PROFILES.remove(player);
            var original = event.getOriginal().getPersistentData();
            var replacement = event.getEntity().getPersistentData();
            if (original.contains(KEY) && event.getOriginal() instanceof ServerPlayer player) {
                replacement.putInt(KEY, flags(player));
                replacement.putInt(VERSION_KEY, 3);
            }
        });
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent.BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player)
                ForgePayloads.sendToPlayersTrackingEntityAndSelf(player, profile(player));
        });
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) PROFILES.remove(player);
        });
        net.minecraftforge.event.server.ServerStoppedEvent.BUS.addListener((ServerStoppedEvent event) ->
                PROFILES.keySet().removeIf(player -> player.level().getServer() == event.getServer()));
    }
}
