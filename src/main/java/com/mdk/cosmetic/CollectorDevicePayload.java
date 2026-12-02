package com.mdk.cosmetic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;
public record CollectorDevicePayload(int container,int action,int x,int y,int z) implements CustomPacketPayload {
    public static final Type<CollectorDevicePayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"collector_devices"));
    public static final StreamCodec<ByteBuf,CollectorDevicePayload> STREAM_CODEC=StreamCodec.composite(ByteBufCodecs.INT,CollectorDevicePayload::container,ByteBufCodecs.INT,CollectorDevicePayload::action,ByteBufCodecs.INT,CollectorDevicePayload::x,ByteBufCodecs.INT,CollectorDevicePayload::y,ByteBufCodecs.INT,CollectorDevicePayload::z,CollectorDevicePayload::new);
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void register(RegisterPayloadHandlersEvent e){e.registrar("1").playToServer(TYPE,STREAM_CODEC,(p,c)->{
        if(!(c.player() instanceof ServerPlayer player)||player.containerMenu.containerId!=p.container)return;
        if(p.action==0&&player.containerMenu instanceof CollectorWayfinderMenu m)m.teleport(player,p.x,p.y,p.z);
        else if(p.action==1)CollectorBackpackSkins.select(player,p.x);
    });}
}
