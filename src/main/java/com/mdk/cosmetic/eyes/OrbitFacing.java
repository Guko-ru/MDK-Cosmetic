package com.mdk.cosmetic.eyes;

import java.util.WeakHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Replicates only the cosmetic torso heading. Vanilla rotation remains the authoritative aim. */
public final class OrbitFacing {
    public static final short OFF = Short.MIN_VALUE;
    public static final float LIMIT = 80;
    private static final WeakHashMap<ServerPlayer, State> PLAYERS = new WeakHashMap<>();

    private OrbitFacing() {}

    public static short encode(float yaw) { return (short) Math.round(Mth.wrapDegrees(yaw) * 128); }
    public static float decode(short angle) { return angle / 128f; }

    public record Pose(int actor, short angle) implements CustomPacketPayload {
        public static final Type<Pose> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mdkcosmetic","orbit_torso"));
        static final StreamCodec<RegistryFriendlyByteBuf,Pose> CODEC = StreamCodec.of((buf, pose) -> {
            buf.writeVarInt(pose.actor);
            buf.writeShort(pose.angle);
        }, buf -> new Pose(buf.readVarInt(),buf.readShort()));
        @Override public Type<Pose> type() { return TYPE; }
    }

    private static final class State { short requested = OFF, published = OFF; }

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").optional()
                .playBidirectional(Pose.TYPE, Pose.CODEC, (pose, ctx) -> {
                    if (ctx.player() instanceof ServerPlayer player
                            && (pose.angle == OFF || Math.abs((int)pose.angle) <= 180 * 128)) {
                        PLAYERS.computeIfAbsent(player, p -> new State()).requested = pose.angle;
                    }
                }, (pose, ctx) -> com.mdk.cosmetic.client.eyes.BodyOrbitCamera.receive(pose)));
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            var state = PLAYERS.get(player);
            if (state == null) return;
            if (!player.isAlive() || player.isPassenger() || player.isSleeping() || player.isSpectator()) state.requested = OFF;
            if (state.requested != OFF) {
                player.yBodyRot = decode(state.requested);
                player.setYHeadRot(player.getYRot());
            }
            if (state.requested != state.published) {
                state.published = state.requested;
                var packet = new Pose(player.getId(), state.published);
                for (var viewer : com.mdk.cosmetic.platform.ChunkTrackingPlayers.watchers(player.level().getChunkSource().chunkMap, player)) {
                    if (viewer != player && net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(viewer.connection.getConnection(), net.minecraft.network.ConnectionProtocol.PLAY, Pose.TYPE.id())) PacketDistributor.sendToPlayer(viewer, packet);
                }
            }
            if (state.requested == OFF) PLAYERS.remove(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StartTracking event) -> {
            if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer actor) {
                var state = PLAYERS.get(actor);
                if (state != null && state.published != OFF && net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(viewer.connection.getConnection(), net.minecraft.network.ConnectionProtocol.PLAY, Pose.TYPE.id()))
                    PacketDistributor.sendToPlayer(viewer,new Pose(actor.getId(),state.published));
            }
        });
    }
}
