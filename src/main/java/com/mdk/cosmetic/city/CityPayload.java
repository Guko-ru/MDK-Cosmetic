package com.mdk.cosmetic.city;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;

public record CityPayload(int tier, BlockPos center, boolean inside, boolean injured, int flash, int radius) implements CustomPacketPayload {
    public CityPayload(int tier, BlockPos center, boolean inside, boolean injured, int flash) {
        this(tier, center, inside, injured, flash, ShardCityPiece.RADIUS);
    }

    static final CityPayload CLEAR = new CityPayload(-1, BlockPos.ZERO, false, false, 0);
    private static final Type<CityPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "shard_city"));
    private static final StreamCodec<ByteBuf, CityPayload> CODEC = new StreamCodec<>() {
        @Override public CityPayload decode(ByteBuf buf) {
            return new CityPayload(buf.readByte(), BlockPos.of(buf.readLong()), buf.readBoolean(), buf.readBoolean(), buf.readByte(), buf.readUnsignedByte());
        }
        @Override public void encode(ByteBuf buf, CityPayload value) {
            buf.writeByte(value.tier);
            buf.writeLong(value.center.asLong());
            buf.writeBoolean(value.inside);
            buf.writeBoolean(value.injured);
            buf.writeByte(value.flash);
            buf.writeByte(value.radius);
        }
    };

    @Override public Type<CityPayload> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(TYPE, CODEC, (packet, context) ->
                com.mdk.cosmetic.client.CityClient.receive(packet));
    }
}
