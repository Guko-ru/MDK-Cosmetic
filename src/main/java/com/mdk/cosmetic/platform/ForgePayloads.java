package com.mdk.cosmetic.platform;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.fml.event.IModBusEvent;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
public final class ForgePayloads {
 private static final Map<CustomPacketPayload.Type<?>,Channel<CustomPacketPayload>> CHANNELS=new HashMap<>();
 private ForgePayloads(){}
 public record Flow(boolean isServerbound) {
  public boolean isClientbound() { return !isServerbound; }
 }
 public record Context(Player player, Flow flow){}
 public static final class Registration extends MutableEvent implements IModBusEvent {
        public static net.minecraftforge.eventbus.api.bus.EventBus<Registration> getBus(net.minecraftforge.eventbus.api.bus.BusGroup group) { return IModBusEvent.getBus(group, Registration.class); }
  private final int version;
  private final boolean optional;
  public Registration() { this(1, false); }
  private Registration(int version, boolean optional) {
   this.version = version;
   this.optional = optional;
  }
  public Registration registrar(String version){return new Registration(Integer.parseInt(version), optional);}
  public Registration versioned(String version){return registrar(version);}
  public Registration optional() { return new Registration(version, true); }
  public <T extends CustomPacketPayload> void playToClient(CustomPacketPayload.Type<T> type,StreamCodec<? super RegistryFriendlyByteBuf,T> codec,BiConsumer<T,Context> handler){register(type,codec,handler,false,false);}
  public <T extends CustomPacketPayload> void playToServer(CustomPacketPayload.Type<T> type,StreamCodec<? super RegistryFriendlyByteBuf,T> codec,BiConsumer<T,Context> handler){register(type,codec,handler,true,false);}
  public <T extends CustomPacketPayload> void playBidirectional(CustomPacketPayload.Type<T> type,StreamCodec<? super RegistryFriendlyByteBuf,T> codec,BiConsumer<T,Context> handler){register(type,codec,handler,false,true);}
  private <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type,StreamCodec<? super RegistryFriendlyByteBuf,T> codec,BiConsumer<T,Context> handler,boolean serverbound,boolean bidirectional){
   var builder = ChannelBuilder.named(type.id()).networkProtocolVersion(version);
   if (optional) builder.optional();
   var protocol = builder.payloadChannel().play();
   var flow = bidirectional ? protocol.flow((net.minecraft.network.protocol.PacketFlow) null)
       : serverbound ? protocol.serverbound() : protocol.clientbound();
   StreamCodec<RegistryFriendlyByteBuf,T> adapted=StreamCodec.of(codec::encode,codec::decode);
   var channel=flow.addMain(type,adapted,(payload,ctx)->
       handler.accept(payload,new Context(ctx.getSender(), new Flow(ctx.isServerSide())))).build();
   if(CHANNELS.putIfAbsent(type,channel)!=null)throw new IllegalStateException("Duplicate MDK payload "+type.id());
  }
 }
 private static Channel<CustomPacketPayload> channel(CustomPacketPayload payload){var channel=CHANNELS.get(payload.type());if(channel==null)throw new IllegalStateException("Unregistered MDK payload "+payload.type().id());return channel;}
 public static void sendToServer(CustomPacketPayload payload){channel(payload).send(payload,PacketDistributor.SERVER.noArg());}
 public static void sendToPlayer(ServerPlayer player,CustomPacketPayload payload){channel(payload).send(payload,PacketDistributor.PLAYER.with(player));}
 public static void sendToPlayersTrackingEntityAndSelf(Entity entity, CustomPacketPayload payload) {
  channel(payload).send(payload, PacketDistributor.TRACKING_ENTITY_AND_SELF.with(entity));
 }
 public static boolean available(net.minecraft.network.Connection connection, CustomPacketPayload.Type<?> type) {
  var channel = CHANNELS.get(type);
  return channel != null && channel.isRemotePresent(connection);
 }
}
