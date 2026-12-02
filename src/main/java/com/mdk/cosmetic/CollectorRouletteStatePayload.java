package com.mdk.cosmetic;
import java.util.List;
import java.util.ArrayList;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;
public record CollectorRouletteStatePayload(int menuId,int requestId,int status,int regular,int boosted,long coins,List<CollectorRoulette.Prize> prizes) implements CustomPacketPayload {
 public static final Type<CollectorRouletteStatePayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"collector_roulette_state"));
 public static final StreamCodec<ByteBuf,CollectorRouletteStatePayload> STREAM_CODEC=new StreamCodec<>(){
  public void encode(ByteBuf b,CollectorRouletteStatePayload s){b.writeInt(s.menuId);b.writeInt(s.requestId);b.writeInt(s.status);b.writeInt(s.regular);b.writeInt(s.boosted);b.writeLong(s.coins);b.writeByte(s.prizes.size());for(var p:s.prizes){b.writeInt(p.offer());b.writeByte(p.multiplier());b.writeBoolean(p.boosted());}}
  public CollectorRouletteStatePayload decode(ByteBuf b){int menu=b.readInt(),request=b.readInt(),status=b.readInt(),regular=b.readInt(),boosted=b.readInt();long coins=b.readLong();int n=b.readUnsignedByte();if(n>10||status<0||status>CollectorRoulette.INVALID||regular<0||boosted<0||regular>CollectorRoulette.MAX_CREDITS-boosted||coins<0)throw new DecoderException("Invalid Collector roulette state");List<CollectorRoulette.Prize> prizes=new ArrayList<>();for(int i=0;i<n;i++){int offer=b.readInt(),mult=b.readUnsignedByte();boolean bonus=b.readBoolean();if(offer<0||offer>=CollectorOffers.COUNT||(mult!=1&&mult!=2))throw new DecoderException("Invalid Collector prize");prizes.add(new CollectorRoulette.Prize(offer,mult,bonus));}return new CollectorRouletteStatePayload(menu,request,status,regular,boosted,coins,List.copyOf(prizes));}
 };
 @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
 public static void register(RegisterPayloadHandlersEvent event){event.registrar("1").playToClient(TYPE,STREAM_CODEC,(payload,ctx)->com.mdk.cosmetic.client.CollectorRouletteOverlay.receive(payload));}
}
