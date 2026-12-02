package com.mdk.cosmetic.eyes;

import java.util.WeakHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import com.mdk.cosmetic.platform.ForgePayloads;
import com.mdk.cosmetic.platform.ForgePayloads.Registration;

/** Replicates only the cosmetic torso heading. Vanilla rotation remains the authoritative aim. */
public final class OrbitFacing {
    public static final short OFF = Short.MIN_VALUE;
    public static final float LIMIT = 80;
    private static final WeakHashMap<ServerPlayer, State> PLAYERS = new WeakHashMap<>();

    private OrbitFacing() {}

    public static short encode(float yaw) { return (short) Math.round(Mth.wrapDegrees(yaw) * 128); }
    public static float decode(short angle) { return angle / 128f; }

    public record Pose(int actor, short angle) implements CustomPacketPayload {
        public static final Type<Pose> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mdkcosmetic","orbit_torso"));
        static final StreamCodec<RegistryFriendlyByteBuf,Pose> CODEC = StreamCodec.of((buf, pose) -> {
            buf.writeVarInt(pose.actor);
            buf.writeShort(pose.angle);
        }, buf -> new Pose(buf.readVarInt(),buf.readShort()));
        @Override public Type<Pose> type() { return TYPE; }
    }

    private static final class State { short requested = OFF, published = OFF; }

    static void register(BusGroup bus) {
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener((Registration event) -> event.registrar("1").optional()
                .playBidirectional(Pose.TYPE, Pose.CODEC, (pose, ctx) -> {
                    if (ctx.flow().isClientbound()) {
                        com.mdk.cosmetic.client.eyes.BodyOrbitCamera.receive(pose);
                    } else if (ctx.player() instanceof ServerPlayer player
                            && (pose.angle == OFF || Math.abs((int)pose.angle) <= 180 * 128)) {
                        PLAYERS.computeIfAbsent(player, p -> new State()).requested = pose.angle;
                    }
                }));
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener((PlayerTickEvent.Post event) -> {
            if (!(event.player() instanceof ServerPlayer player)) return;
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
                for (var viewer : com.mdk.cosmetic.platform.ForgeTrackingAccess.watchers(player.level().getChunkSource().chunkMap, player)) {
                    if (viewer != player && com.mdk.cosmetic.platform.ForgePayloads.available(viewer.connection.getConnection(), Pose.TYPE)) ForgePayloads.sendToPlayer(viewer, packet);
                }
            }
            if (state.requested == OFF) PLAYERS.remove(player);
        });
        net.minecraftforge.event.entity.player.PlayerEvent.StartTracking.BUS.addListener((PlayerEvent.StartTracking event) -> {
            if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer actor) {
                var state = PLAYERS.get(actor);
                if (state != null && state.published != OFF && com.mdk.cosmetic.platform.ForgePayloads.available(viewer.connection.getConnection(), Pose.TYPE))
                    ForgePayloads.sendToPlayer(viewer,new Pose(actor.getId(),state.published));
            }
        });
    }
}
