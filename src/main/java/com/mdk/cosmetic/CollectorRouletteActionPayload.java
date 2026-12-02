package com.mdk.cosmetic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;
public record CollectorRouletteActionPayload(int menuId,int requestId,int action) implements CustomPacketPayload {
 public static final Type<CollectorRouletteActionPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"collector_roulette_action"));
 public static final StreamCodec<ByteBuf,CollectorRouletteActionPayload> STREAM_CODEC=StreamCodec.composite(ByteBufCodecs.INT,CollectorRouletteActionPayload::menuId,ByteBufCodecs.INT,CollectorRouletteActionPayload::requestId,ByteBufCodecs.INT,CollectorRouletteActionPayload::action,CollectorRouletteActionPayload::new);
 @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
 public static void register(RegisterPayloadHandlersEvent event){event.registrar("1").playToServer(TYPE,STREAM_CODEC,(payload,ctx)->{
  if(ctx.player() instanceof ServerPlayer player&&player.containerMenu instanceof CollectorLinkMenu menu&&menu.containerId==payload.menuId()&&payload.requestId()>0)menu.rouletteAction(player,payload.requestId(),payload.action());
 });}
}
