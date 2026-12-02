package com.mdk.cosmetic;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;

/** Locomotion is sent in one persistent ship frame; carrier translation is never counted as walking. */
public record CollectorShipRiderSync(UUID ship,long epoch,long input,long sequence,double x,double y,double z,
        float yaw,float pitch,boolean ground) implements CustomPacketPayload {
    private static final Type<CollectorShipRiderSync> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"ship_walk"));
    private static final StreamCodec<RegistryFriendlyByteBuf,CollectorShipRiderSync> CODEC=StreamCodec.of((b,p)->{
        b.writeUUID(p.ship);b.writeVarLong(p.epoch);b.writeVarLong(p.input);b.writeVarLong(p.sequence);
        b.writeDouble(p.x);b.writeDouble(p.y);b.writeDouble(p.z);
        b.writeFloat(p.yaw);b.writeFloat(p.pitch);b.writeBoolean(p.ground);
    },b->new CollectorShipRiderSync(b.readUUID(),b.readVarLong(),b.readVarLong(),b.readVarLong(),
            b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat(),b.readFloat(),b.readBoolean()));
    @Override public Type<CollectorShipRiderSync> type(){return TYPE;}
    static void register(RegisterPayloadHandlersEvent event){
        event.registrar("3").playToServer(TYPE,CODEC,(packet,context)->{
            if(!(context.player() instanceof ServerPlayer player) || player.isPassenger())return;
            CollectorAirships.movePassenger(player,packet);
        });
    }
}
