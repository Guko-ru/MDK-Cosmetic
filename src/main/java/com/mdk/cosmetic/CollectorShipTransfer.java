package com.mdk.cosmetic;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Bounded wire frames, including when a single visual block-entity tag spans several frames. */
public final class CollectorShipTransfer {
    private static final int PAGE_BYTES=48*1024;
    private CollectorShipTransfer(){}
    public record Page(UUID ship,UUID batch,boolean full,int index,boolean last,CollectorShipPose pose,long sequence,long tick,byte[] bytes) implements CustomPacketPayload {
        static final Type<Page> TYPE=new Type<>(Identifier.fromNamespaceAndPath("mdkcosmetic","ship_visual_page"));
        static final StreamCodec<RegistryFriendlyByteBuf,Page> CODEC=StreamCodec.of((b,p)->{
            b.writeUUID(p.ship);b.writeUUID(p.batch);b.writeBoolean(p.full);b.writeVarInt(p.index);b.writeBoolean(p.last);
            CollectorShip.writePose(b,p.pose);b.writeVarLong(p.sequence);b.writeVarLong(p.tick);b.writeByteArray(p.bytes);
        },b->new Page(b.readUUID(),b.readUUID(),b.readBoolean(),b.readVarInt(),b.readBoolean(),CollectorShip.readPose(b),b.readVarLong(),b.readVarLong(),b.readByteArray(PAGE_BYTES)));
        @Override public Type<Page> type(){return TYPE;}
    }
    public record Request(UUID ship) implements CustomPacketPayload {
        static final Type<Request> TYPE=new Type<>(Identifier.fromNamespaceAndPath("mdkcosmetic","ship_visual_request"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->b.writeUUID(p.ship),b->new Request(b.readUUID()));
        @Override public Type<Request> type(){return TYPE;}
    }
    static void register(net.neoforged.neoforge.network.registration.PayloadRegistrar registrar){
        registrar.playToClient(Page.TYPE,Page.CODEC,(p,ctx)->com.mdk.cosmetic.client.CollectorShipRenderer.receivePage(p));
        registrar.playToServer(Request.TYPE,Request.CODEC,(p,ctx)->{
            if(ctx.player() instanceof ServerPlayer player)CollectorAirships.requestSnapshot(player,p.ship);
        });
    }

    static List<byte[]> encode(List<CollectorShip.ShipPart> parts){
        var pages=new ArrayList<byte[]>();
        var output=new FriendlyByteBuf(Unpooled.buffer());
        var tag=new FriendlyByteBuf(Unpooled.buffer());
        try{
            for(var part:parts){
                tag.clear();
                if(part.data()!=null)tag.writeNbt(part.data());
                output.writeBlockPos(part.relative());output.writeVarInt(Block.getId(part.state()));
                output.writeVarInt(tag.readableBytes());output.writeBytes(tag);
                while(output.readableBytes()>=PAGE_BYTES){
                    byte[] page=new byte[PAGE_BYTES];output.readBytes(page);pages.add(page);
                }
                if(output.readerIndex()>0)output.discardReadBytes();
            }
            if(output.isReadable()){
                byte[] tail=new byte[output.readableBytes()];output.readBytes(tail);pages.add(tail);
            }
            return List.copyOf(pages);
        }finally{tag.release();output.release();}
    }
    public static List<CollectorShip.ShipPart> decode(List<byte[]> pages){
        var bytes=new FriendlyByteBuf(Unpooled.wrappedBuffer(Math.max(1,pages.size()),pages.toArray(byte[][]::new)));
        try{
            var parts=new ArrayList<CollectorShip.ShipPart>();
            while(bytes.isReadable()){
                var pos=bytes.readBlockPos();var state=Block.stateById(bytes.readVarInt());
                int len=bytes.readVarInt();
                if(len<0 || len>bytes.readableBytes())throw new DecoderException("Truncated ship visual tag");
                var tag=len==0?null:new FriendlyByteBuf(bytes.readSlice(len)).readNbt(NbtAccounter.create(Math.max(2_097_152L,64L*len)));
                if(tag!=null && !(tag instanceof net.minecraft.nbt.CompoundTag))throw new DecoderException("Invalid ship visual tag");
                parts.add(new CollectorShip.ShipPart(pos,state,(net.minecraft.nbt.CompoundTag)tag));
            }
            return parts;
        }finally{bytes.release();}
    }
    static void send(ServerPlayer player,UUID ship,boolean full,List<byte[]> pages,CollectorShipPose pose,long sequence,long tick){
        var batch=UUID.randomUUID();
        for(int i=0;i<pages.size();i++)PacketDistributor.sendToPlayer(player,new Page(ship,batch,full,i,i+1==pages.size(),pose,sequence,tick,pages.get(i)));
    }
}
