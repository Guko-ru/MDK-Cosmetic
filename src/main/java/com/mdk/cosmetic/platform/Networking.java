package com.mdk.cosmetic.platform;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Payload identifiers and codecs are preserved across loaders. */
public final class Networking {
    private Networking() {}
    public static final Map<CustomPacketPayload.Type<?>,BiConsumer<CustomPacketPayload,Context>> CLIENT_HANDLERS=new LinkedHashMap<>();
    public record Context(Player player, PacketFlow flow) {}
    public static final class RegisterPayloadHandlersEvent {
        public Registrar registrar(String version){return new Registrar();}
    }
    public static final class Registrar {
        public Registrar optional() { return this; }
        public Registrar versioned(String version) { return this; }
        public <T extends CustomPacketPayload> void playBidirectional(CustomPacketPayload.Type<T> type,
                StreamCodec<? super RegistryFriendlyByteBuf,T> codec, BiConsumer<T,Context> handler) {
            playToServer(type, codec, handler);
            playToClient(type, codec, handler);
        }
        public <T extends CustomPacketPayload> void playToServer(CustomPacketPayload.Type<T> type,StreamCodec<? super RegistryFriendlyByteBuf,T> codec,BiConsumer<T,Context> handler){
            PayloadTypeRegistry.serverboundPlay().register(type,codec);
            ServerPlayNetworking.registerGlobalReceiver(type,(payload,context)->
                    handler.accept(payload,new Context(context.player(), PacketFlow.SERVERBOUND)));
        }
        @SuppressWarnings("unchecked") public <T extends CustomPacketPayload> void playToClient(CustomPacketPayload.Type<T> type,StreamCodec<? super RegistryFriendlyByteBuf,T> codec,BiConsumer<T,Context> handler){
            PayloadTypeRegistry.clientboundPlay().register(type,codec);
            CLIENT_HANDLERS.put(type,(payload,context)->handler.accept((T)payload,context));
        }
    }
    public static void sendToPlayer(ServerPlayer player,CustomPacketPayload payload){
        if (ServerPlayNetworking.canSend(player, payload.type())) ServerPlayNetworking.send(player,payload);
    }
    public static void sendToPlayersTrackingEntityAndSelf(Entity entity, CustomPacketPayload payload) {
        if (entity instanceof ServerPlayer player) sendToPlayer(player, payload);
        for (ServerPlayer observer : PlayerLookup.tracking(entity)) {
            if (observer != entity) sendToPlayer(observer, payload);
        }
    }
    public static void sendToServer(CustomPacketPayload payload){com.mdk.cosmetic.client.FabricNetworking.send(payload);}
}
