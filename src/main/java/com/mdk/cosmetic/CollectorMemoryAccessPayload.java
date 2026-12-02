package com.mdk.cosmetic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class CollectorMemoryAccessPayload {
    private CollectorMemoryAccessPayload() {}
    public record Request(int menu, String name, int flags) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"memory_access_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC = StreamCodec.of(
                (b,p) -> { b.writeVarInt(p.menu); b.writeUtf(p.name,16); b.writeByte(p.flags); },
                b -> new Request(b.readVarInt(), b.readUtf(16), b.readByte()));
        public Type<Request> type() { return TYPE; }
    }
    public record Snapshot(int menu, CompoundTag data, boolean valid) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"memory_access_list"));
        static final StreamCodec<RegistryFriendlyByteBuf,Snapshot> CODEC = StreamCodec.of(
                (b,p) -> { b.writeVarInt(p.menu); b.writeNbt(p.data); b.writeBoolean(p.valid); },
                b -> new Snapshot(b.readVarInt(), b.readNbt(), b.readBoolean()));
        public Type<Snapshot> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var network = event.registrar("1");
        network.playToServer(Request.TYPE,Request.CODEC,(packet,ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer player) || player.isSpectator()
                    || !(player.containerMenu instanceof CollectorLinkMenu menu)
                    || menu.containerId != packet.menu || !menu.stillValid(player)) return;
            var core = menu.craftingMemory();
            if (core == null || !core.access().isOwner(player)) return;
            boolean valid = packet.flags == -1 || core.access().edit(player,packet.name,packet.flags);
            PacketDistributor.sendToPlayer(player,new Snapshot(packet.menu,core.access().save(),valid));
        });
        network.playToClient(Snapshot.TYPE,Snapshot.CODEC,(packet,ctx) ->
                com.mdk.cosmetic.client.CollectorLinkScreen.receiveAccess(packet));
    }
}
