package com.mdk.cosmetic.progression;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;

public record ProgressionMistPayload(ResourceLocation dimension, ProgressionMist.Sight sight) implements CustomPacketPayload {
    private static final Type<ProgressionMistPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "progression_mist"));
    private static final ProgressionMist.Sight[] SIGHTS = ProgressionMist.Sight.values();
    private static final StreamCodec<ByteBuf, ProgressionMistPayload> CODEC = StreamCodec.of((buffer, value) -> {
        ResourceLocation.STREAM_CODEC.encode(buffer, value.dimension);
        buffer.writeByte(value.sight.ordinal());
    }, buffer -> {
        var dimension = ResourceLocation.STREAM_CODEC.decode(buffer);
        int index = buffer.readUnsignedByte();
        return new ProgressionMistPayload(dimension, index < SIGHTS.length ? SIGHTS[index] : ProgressionMist.Sight.CLEAR);
    });

    @Override public Type<ProgressionMistPayload> type() {
        return TYPE;
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) ->
                com.mdk.cosmetic.client.ProgressionMistClient.receive(packet));
    }
}
