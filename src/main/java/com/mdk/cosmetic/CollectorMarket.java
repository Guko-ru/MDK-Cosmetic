package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class CollectorMarket extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {
    private static final int LIMIT=128, OWN_LIMIT=16;
    private static final net.minecraft.world.level.saveddata.SavedDataType<CollectorMarket> FACTORY = com.mdk.cosmetic.platform.SavedDataTypes.create("mdkcosmetic_market", CollectorMarket::new, CollectorMarket::load);
    public record Lot(int id,UUID owner,String seller,ItemStack stock,int currency,int price,boolean unit) {
        int payment(int count){return unit?price*count:price;}
    }
    private final List<Lot> lots=new ArrayList<>();
    private final java.util.Map<UUID,int[]> balances=new java.util.HashMap<>();
    private int nextId=1;
    private CollectorMarket(){}
    public static Item currency(int id){return switch(id){case 0->MDKCosmetic.POWER_ESSENCE.get();case 1->MDKCosmetic.CHARGED_POWER_ESSENCE.get();default->MDKCosmetic.PURIFIED_COLLECTOR_COIN.get();};}
    private static boolean available(ServerPlayer p){return p.level().getServer().isDedicatedServer()||p.level().getServer().isPublished();}
    private static CollectorMarket get(ServerPlayer p){return p.level().getServer().overworld().getDataStorage().computeIfAbsent(FACTORY);}
    private static CollectorMarket load(CompoundTag tag,HolderLookup.Provider registries){
        var market=new CollectorMarket();market.nextId=Math.max(1,tag.getIntOr("Sequence", 0));
        var entries=tag.getListOrEmpty("Lots");
        for(int i=0;i<entries.size() && market.lots.size()<LIMIT;i++){
            var row=entries.getCompoundOrEmpty(i);var item=com.mdk.cosmetic.platform.StackNbt.parse(registries,row.getCompoundOrEmpty("Item"));
            if(!item.isEmpty()&&row.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent())market.lots.add(new Lot(row.getIntOr("Id", 0),row.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null),row.getStringOr("Seller", ""),item,row.getIntOr("Currency", 0),row.getIntOr("Price", 0),row.getBooleanOr("Unit", false)));
        }
        var payouts=tag.getListOrEmpty("Balances");
        for(int i=0;i<payouts.size();i++){var row=payouts.getCompoundOrEmpty(i);var balance=row.getIntArray("Value").orElse(new int[0]);if(row.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent()&&balance.length==3)market.balances.put(row.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null),balance);}
        return market;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){
        var entries=new ListTag();
        for(var lot:lots){var row=new CompoundTag();row.putInt("Id",lot.id);row.store("Owner", net.minecraft.core.UUIDUtil.CODEC,lot.owner);row.putString("Seller",lot.seller);row.put("Item",com.mdk.cosmetic.platform.StackNbt.save(lot.stock, registries));row.putInt("Currency",lot.currency);row.putInt("Price",lot.price);row.putBoolean("Unit",lot.unit);entries.add(row);}
        var payouts=new ListTag();
        balances.forEach((owner,balance)->{var row=new CompoundTag();row.store("Owner", net.minecraft.core.UUIDUtil.CODEC,owner);row.putIntArray("Value",balance);payouts.add(row);});
        tag.put("Lots",entries);tag.put("Balances",payouts);tag.putInt("Sequence",nextId);return tag;
    }
    public record Request(int menu,int operation,int target,int count,int currency,int price,boolean unit,ItemStack expected) implements CustomPacketPayload {
        static final Type<Request> TYPE=new Type<>(CollectorHelpers.id("market_request"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,v)->{
            b.writeVarInt(v.menu);b.writeByte(v.operation);b.writeVarInt(v.target);b.writeVarInt(v.count);b.writeByte(v.currency);b.writeVarInt(v.price);b.writeBoolean(v.unit);ItemStack.OPTIONAL_STREAM_CODEC.encode(b,v.expected.copyWithCount(1));
        },b->new Request(b.readVarInt(),b.readUnsignedByte(),b.readVarInt(),b.readVarInt(),b.readUnsignedByte(),b.readVarInt(),b.readBoolean(),ItemStack.OPTIONAL_STREAM_CODEC.decode(b)));
        @Override public Type<Request> type(){return TYPE;}
    }
    public record Snapshot(int menu,boolean enabled,String status,List<Lot> lots,int[] balance) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE=new Type<>(CollectorHelpers.id("market_snapshot"));
        static final StreamCodec<RegistryFriendlyByteBuf,Snapshot> CODEC=StreamCodec.of((b,v)->{
            b.writeVarInt(v.menu);b.writeBoolean(v.enabled);b.writeUtf(v.status,32);b.writeVarInt(v.lots.size());
            for(var l:v.lots){b.writeVarInt(l.id);b.writeUUID(l.owner);b.writeUtf(l.seller,32);ItemStack.STREAM_CODEC.encode(b,l.stock);b.writeByte(l.currency);b.writeVarInt(l.price);b.writeBoolean(l.unit);}
            for(int n:v.balance)b.writeVarInt(n);
        },b->{
            int menu=b.readVarInt();boolean enabled=b.readBoolean();String status=b.readUtf(32);int count=b.readVarInt();
            if(count<0 || count>LIMIT)throw new IllegalArgumentException("Market lot count");
            var lots=new ArrayList<Lot>(count);
            for(int i=0;i<count;i++)lots.add(new Lot(b.readVarInt(),b.readUUID(),b.readUtf(32),ItemStack.STREAM_CODEC.decode(b),b.readUnsignedByte(),b.readVarInt(),b.readBoolean()));
            return new Snapshot(menu,enabled,status,lots,new int[]{b.readVarInt(),b.readVarInt(),b.readVarInt()});
        });
        @Override public Type<Snapshot> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event){
        var reg=event.registrar("1");
        reg.playToServer(Request.TYPE,Request.CODEC,(packet,context)->{
            if(context.player() instanceof ServerPlayer p && p.containerMenu instanceof CollectorLinkMenu menu && packet.menu==menu.containerId && menu.stillValid(p)){
                if(!available(p))PacketDistributor.sendToPlayer(p,new Snapshot(menu.containerId,false,"",List.of(),new int[3]));
                else get(p).handle(p,menu,packet);
            }
        });
        reg.playToClient(Snapshot.TYPE,Snapshot.CODEC,(packet,context)->com.mdk.cosmetic.client.CollectorLinkScreen.receiveMarket(packet));
    }
    private void handle(ServerPlayer p,CollectorLinkMenu menu,Request r){
        String status=switch(r.operation){
            case 0->"";
            case 1->add(p,menu,r);
            case 2,3,4->change(p,menu,r);
            case 5->collect(p,menu,r.currency);
            default->"invalid";
        };
        PacketDistributor.sendToPlayer(p,new Snapshot(menu.containerId,true,status,List.copyOf(lots),balances.getOrDefault(p.getUUID(),new int[3]).clone()));
    }
    private boolean validPrice(Request r){return r.currency>=0 && r.currency<3 && r.price>0 && r.price<=100_000;}
    private String add(ServerPlayer p,CollectorLinkMenu menu,Request r){
        if(!validPrice(r) || r.count<1 || r.count>64 || r.expected.isEmpty())return "invalid";
        if(lots.size()>=LIMIT || lots.stream().filter(l->l.owner.equals(p.getUUID())).count()>=OWN_LIMIT)return "limit";
        var offered=menu.marketSource(r.target,r.count,r.expected,false,p);
        if(offered.isEmpty() || offered.getCount()>offered.getMaxStackSize())return "source_changed";
        if(com.mdk.cosmetic.platform.StackNbt.save(offered, p.registryAccess()).toString().length()>4096)return "data_limit";
        // Bundle trades are one lot; a different stack size cannot change prices in transit.
        offered=menu.marketSource(r.target,r.count,r.expected,true,p);
        if(offered.isEmpty())return "source_changed";
        lots.add(new Lot(nextId++,p.getUUID(),p.getGameProfile().name(),offered,r.currency,r.price,r.unit));
        setDirty();return "listed";
    }
    private String change(ServerPlayer p,CollectorLinkMenu menu,Request r){
        int i=0;
        while(i<lots.size() && lots.get(i).id!=r.target)i++;
        if(i==lots.size())return "source_changed";
        var old=lots.get(i);boolean mine=old.owner.equals(p.getUUID());
        if(r.operation==2){
            if(!mine || !validPrice(r))return "invalid";
            lots.set(i,new Lot(nextId++,old.owner,old.seller,old.stock, r.currency,r.price,r.unit));
        } else if(r.operation==3){
            if(!mine)return "invalid";
            if(!menu.marketDeliver(p,old.stock))return "no_room";
            lots.remove(i);
        }else {
            int quantity=old.unit&&r.count!=old.stock.getCount()?1:old.stock.getCount();
            if(mine || r.price!=old.price || r.currency!=old.currency || r.unit!=old.unit)return "source_changed";
            int price=old.payment(quantity);
            var payout=balances.computeIfAbsent(old.owner,unused->new int[3]);
            if(payout[old.currency]>Integer.MAX_VALUE-price)return "limit";
            if(!menu.marketCanPay(p,currency(old.currency),price))return "no_money";
            if(!menu.marketDeliver(p,old.stock.copyWithCount(quantity)))return "no_room";
            menu.marketPay(p,currency(old.currency),price);
            payout[old.currency]+=price;
            CollectorAdvancementEvents.award(p,"helpers/market_buy");
            var seller=p.level().getServer().getPlayerList().getPlayer(old.owner);
            if(seller!=null)CollectorAdvancementEvents.award(seller,"helpers/market_sale");
            if(quantity==old.stock.getCount())lots.remove(i);
            else lots.set(i,new Lot(nextId++,old.owner,old.seller,old.stock.copyWithCount(old.stock.getCount()-quantity),old.currency,old.price,old.unit));
        }
        setDirty();return r.operation==2?"edited":r.operation==3?"removed":"bought";
    }
    private String collect(ServerPlayer p,CollectorLinkMenu menu,int currency){
        if(currency<0 || currency>2)return "invalid";
        var balance=balances.get(p.getUUID());
        if(balance==null || balance[currency]==0)return "invalid";
        int count=Math.min(64,balance[currency]);
        if(!menu.marketDeliver(p,new ItemStack(currency(currency),count)))return "no_room";
        balance[currency]-=count;
        CollectorAdvancementEvents.award(p,"helpers/market_sale");
        if(balance[0]==0 && balance[1]==0 && balance[2]==0)balances.remove(p.getUUID());
        setDirty();return "claimed";
    }
}
