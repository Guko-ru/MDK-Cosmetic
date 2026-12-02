package com.mdk.cosmetic.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Real player riding behavior, without a fake client login or unnegotiated mod payloads. */
final class CombatPlayerFactory {
    private CombatPlayerFactory(){}
    static ServerPlayer create(ServerLevel level){
        return create(level,UUID.randomUUID(),"combat-operator");
    }
    static ServerPlayer create(ServerLevel level,UUID identity,String name){
        return create(level,identity,name,packet->{});
    }
    static ServerPlayer create(ServerLevel level,UUID identity,String name,Consumer<Packet<?>> outbound){
        var profile=new GameProfile(identity,name);
        var cookie=CommonListenerCookie.createInitial(profile,false);
        var player=new ServerPlayer(level.getServer(),level,profile,cookie.clientInformation());
        var transport=new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(transport);
        player.connection=new ServerGamePacketListenerImpl(level.getServer(),transport,player,cookie){
            @Override public void send(Packet<?> packet){outbound.accept(packet);}
            @Override public void send(Packet<?> packet,PacketSendListener listener){outbound.accept(packet);}
        };
        return player;
    }
}
