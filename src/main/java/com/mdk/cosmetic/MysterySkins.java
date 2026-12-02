package com.mdk.cosmetic;

import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;
import com.mdk.cosmetic.platform.Networking;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;




public final class MysterySkins {

    private static final TagKey<Block> EXCLUDED=TagKey.create(Registries.BLOCK,

            ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"expensive_mystery_skins"));

    private static final TagKey<Block> ORES=TagKey.create(Registries.BLOCK,ResourceLocation.parse("c:ores"));

    private static final TagKey<Block> STORAGE_BLOCKS=TagKey.create(Registries.BLOCK,ResourceLocation.parse("c:storage_blocks"));

    private static final WeakHashMap<ServerPlayer,Session> SESSIONS=new WeakHashMap<>();

    private record Session(InteractionHand hand,ItemStack stack,int slot,Set<Block> allowed) {}

    private MysterySkins(){}



    public static List<Block> catalogue(Level level,int shape) {

        var blocks=new ArrayList<Block>();

        for(var block:BuiltInRegistries.BLOCK) {

            if(!(block.asItem() instanceof BlockItem item) || item.getBlock()!=block || block instanceof GameMasterBlock

                    || !block.isEnabled(level.enabledFeatures()) || block.defaultDestroyTime()<0)continue;

            if(shape==0 && expensive(block,item))continue;

            if(MysteryBlocks.compatible(block,shape))blocks.add(block);

        }

        return List.copyOf(blocks);

    }



    private static boolean expensive(Block block,BlockItem item) {

        var state=block.defaultBlockState();

        var rarity=item.components().get(net.minecraft.core.component.DataComponents.RARITY);

        return state.is(EXCLUDED) || rarity==Rarity.EPIC

                || rarity==Rarity.RARE && (state.is(ORES) || state.is(STORAGE_BLOCKS));

    }



    static void open(ServerPlayer player,InteractionHand hand) {

        var stack=player.getItemInHand(hand);

        if(player.isSpectator() || !(stack.getItem() instanceof BlockItem item) || !MysteryBlocks.isMystery(item.getBlock()))return;

        var faces=catalogue(player.level(),MysteryBlocks.shape(item.getBlock()));

        SESSIONS.put(player,new Session(hand,stack,player.getInventory().getSelectedSlot(),Set.copyOf(faces)));

        Networking.sendToPlayer(player,new Open(hand==InteractionHand.MAIN_HAND,

                faces.stream().map(BuiltInRegistries.BLOCK::getKey).toList()));

    }



    private static Session heldSession(ServerPlayer player) {

        var session=SESSIONS.get(player);

        if(session==null || player.isSpectator() || player.getItemInHand(session.hand)!=session.stack

                || session.hand==InteractionHand.MAIN_HAND && player.getInventory().getSelectedSlot()!=session.slot

                || !(session.stack.getItem() instanceof BlockItem))return null;

        return session;

    }

    static void choose(ServerPlayer player,String id) {

        var session=heldSession(player);

        if(session==null)return;

        var key=id.isEmpty() ? null : ResourceLocation.tryParse(id);

        var face=key==null ? null : BuiltInRegistries.BLOCK.getOptional(key).orElse(null);

        if(!id.isEmpty() && (face==null || !session.allowed.contains(face)))return;

        MysteryBlocks.skin(session.stack,face);

        player.getInventory().setChanged();

        player.containerMenu.broadcastChanges();

    }



    public record Open(boolean main,List<ResourceLocation> faces) implements CustomPacketPayload {

        static final Type<Open> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"mystery_skin_open"));

        static final StreamCodec<RegistryFriendlyByteBuf,Open> CODEC=StreamCodec.of(

                (buf,p)->{

                    buf.writeBoolean(p.main);buf.writeVarInt(p.faces.size());

                    for(var face:p.faces)buf.writeVarInt(BuiltInRegistries.BLOCK.getId(BuiltInRegistries.BLOCK.getValue(face)));

                },buf->{

                    boolean main=buf.readBoolean();

                    int count=buf.readVarInt();

                    if(count<0 || count>BuiltInRegistries.BLOCK.size())throw new io.netty.handler.codec.DecoderException("Invalid skin catalogue size");

                    var faces=new java.util.ArrayList<ResourceLocation>(count);

                    for(int i=0;i<count;i++)faces.add(BuiltInRegistries.BLOCK.getKey(BuiltInRegistries.BLOCK.byId(buf.readVarInt())));

                    return new Open(main,List.copyOf(faces));

                });

        @Override public Type<Open> type(){return TYPE;}

    }

    public record Select(String id) implements CustomPacketPayload {

        static final Type<Select> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"mystery_skin_select"));

        static final StreamCodec<RegistryFriendlyByteBuf,Select> CODEC=StreamCodec.of((buf,p)->buf.writeUtf(p.id,256),buf->new Select(buf.readUtf(256)));

        @Override public Type<Select> type(){return TYPE;}

    }

    public record Configure(int radius,boolean isStatic) implements CustomPacketPayload {

        static final Type<Configure> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"mystery_attachment"));

        static final StreamCodec<RegistryFriendlyByteBuf,Configure> CODEC=StreamCodec.of(

                (buf,p)->{buf.writeByte(p.radius);buf.writeBoolean(p.isStatic);},

                buf->new Configure(buf.readUnsignedByte(),buf.readBoolean()));

        @Override public Type<Configure> type(){return TYPE;}

        void apply(ServerPlayer player) {

            var session=heldSession(player);

            if(session==null || radius<1 || radius>5)return;

            MysteryBlocks.configure(session.stack,radius,isStatic);

            player.getInventory().setChanged();

            player.containerMenu.broadcastChanges();

        }

    }

    static void register(RegisterPayloadHandlersEvent event) {

        var network=event.registrar("1");

        network.playToClient(Open.TYPE,Open.CODEC,(packet,ctx)->com.mdk.cosmetic.client.MysterySkinScreen.open(packet));

        network.playToServer(Select.TYPE,Select.CODEC,(packet,ctx)->{if(ctx.player() instanceof ServerPlayer server)choose(server,packet.id);});

        network.playToServer(Configure.TYPE,Configure.CODEC,(packet,ctx)->{if(ctx.player() instanceof ServerPlayer server)packet.apply(server);});

    }

}



