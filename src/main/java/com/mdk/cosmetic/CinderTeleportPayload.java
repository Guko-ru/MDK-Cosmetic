package com.mdk.cosmetic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;
public record CinderTeleportPayload(int container,int x,int y,int z) implements CustomPacketPayload {
    public static final Type<CinderTeleportPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_teleport"));
    public static final StreamCodec<ByteBuf,CinderTeleportPayload> STREAM_CODEC=StreamCodec.composite(ByteBufCodecs.INT,CinderTeleportPayload::container,ByteBufCodecs.INT,CinderTeleportPayload::x,ByteBufCodecs.INT,CinderTeleportPayload::y,ByteBufCodecs.INT,CinderTeleportPayload::z,CinderTeleportPayload::new);
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static boolean perform(ServerPlayer p,int container,int x,int y,int z){
        if(p.containerMenu.containerId!=container||!(p.containerMenu instanceof CollectorEquipmentMenu)||!CollectorArmorTiers.fullSet(p,4)||p.isSpectator()||!p.isAlive()||p.isPassenger()||p.isSleeping())return false;
        if(!CollectorArmorFuel.powered(p,4)){p.displayClientMessage(net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.armor_fuel_empty"),true);return false;}
        if(!CollectorTeleport.valid(p,x+.5,y,z+.5)){p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mdkcosmetic.wayfinder_bounds"),true);return false;}CollectorTeleport.move(p,x+.5,y,z+.5);return true;
    }
    public static void register(RegisterPayloadHandlersEvent e){e.registrar("1").playToServer(TYPE,STREAM_CODEC,(p,c)->{if(c.player() instanceof ServerPlayer player)perform(player,p.container,p.x,p.y,p.z);});}
}
