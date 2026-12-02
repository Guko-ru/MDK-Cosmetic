package com.mdk.cosmetic;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;




/** Authoritative feet in the carrier frame, shared by everyone watching the hull. */

public record CollectorShipCrew(UUID ship, long serverTick, List<Passenger> passengers) implements CustomPacketPayload {

    private static final Type<CollectorShipCrew> TYPE = new Type<>(

            Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"ship_crew"));

    public record Passenger(int entityId, Vec3 feet, Vec3 intermediate) {}

    private static final StreamCodec<FriendlyByteBuf, Passenger> PASSENGER = StreamCodec.of(

            (buf, p) -> {

                buf.writeVarInt(p.entityId());

                net.minecraft.world.phys.Vec3.STREAM_CODEC.encode(buf, p.feet());

                buf.writeNullable(p.intermediate(), net.minecraft.world.phys.Vec3.STREAM_CODEC::encode);
            }, buf -> new Passenger(buf.readVarInt(), net.minecraft.world.phys.Vec3.STREAM_CODEC.decode(buf), buf.readNullable(net.minecraft.world.phys.Vec3.STREAM_CODEC::decode)));
    private static final StreamCodec<FriendlyByteBuf, List<Passenger>> PASSENGERS =
            PASSENGER.apply(net.minecraft.network.codec.ByteBufCodecs.list(1024));

    private static final StreamCodec<RegistryFriendlyByteBuf, CollectorShipCrew> CODEC = StreamCodec.of(

            (buf, crew) -> { buf.writeUUID(crew.ship()); buf.writeVarLong(crew.serverTick()); PASSENGERS.encode(buf, crew.passengers()); },
            buf -> new CollectorShipCrew(buf.readUUID(), buf.readVarLong(), PASSENGERS.decode(buf)));



    @Override public Type<CollectorShipCrew> type() { return TYPE; }



    static void register(net.neoforged.neoforge.network.registration.PayloadRegistrar registrar) {

        registrar.playToClient(TYPE,CODEC,(msg,ctx) -> com.mdk.cosmetic.client.CollectorShipRenderer.receiveCrew(msg));

    }

}

