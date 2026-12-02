package com.mdk.cosmetic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;

/** Cosmetic only: server-owned damage never comes from a weather lightning entity. */
public record ArchonRayPayload(double x,double y,double z,double tx,double ty,double tz) implements CustomPacketPayload {
    public static final Type<ArchonRayPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"archon_ray"));
    public static final StreamCodec<ByteBuf,ArchonRayPayload> STREAM_CODEC=new StreamCodec<>(){
        public void encode(ByteBuf b,ArchonRayPayload p){b.writeDouble(p.x);b.writeDouble(p.y);b.writeDouble(p.z);b.writeDouble(p.tx);b.writeDouble(p.ty);b.writeDouble(p.tz);}
        public ArchonRayPayload decode(ByteBuf b){return new ArchonRayPayload(b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble());}
    };
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event){event.registrar("1").playToClient(TYPE,STREAM_CODEC,(p,ctx)->com.mdk.cosmetic.client.ArchonRayRenderer.receive(p));}
}
