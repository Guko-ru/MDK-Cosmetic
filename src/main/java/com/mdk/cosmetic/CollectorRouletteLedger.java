package com.mdk.cosmetic;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/** Personal, durable credits stored with the portable memory core. */
public final class CollectorRouletteLedger {
    public record Balance(int regular,int boosted){public int total(){return regular+boosted;}}
    private static final class Account {int regular,boosted;long nextSpinTick;}
    private final Map<UUID,Account> accounts=new HashMap<>();
    public Balance balance(UUID player){var a=accounts.get(player);return a==null?new Balance(0,0):new Balance(a.regular,a.boosted);}
    public boolean canBuy(UUID player,int count){return balance(player).total()<=CollectorRoulette.MAX_CREDITS-count;}
    void add(UUID player,int count){var a=accounts.computeIfAbsent(player,id->new Account());if(count==10)a.boosted+=count;else a.regular+=count;}
    boolean busy(UUID player,long tick){var a=accounts.get(player);return a!=null&&tick<a.nextSpinTick;}
    void spend(UUID player,int count,long tick){
        var a=accounts.get(player);int boosted=Math.min(count,a.boosted);a.boosted-=boosted;a.regular-=count-boosted;a.nextSpinTick=tick+20;
    }
    public boolean isEmpty(){return accounts.values().stream().allMatch(a->a.regular+a.boosted==0);}
    public ListTag save(){
        ListTag list=new ListTag();
        accounts.forEach((id,a)->{if(a.regular+a.boosted>0){CompoundTag tag=new CompoundTag();tag.store("Player", net.minecraft.core.UUIDUtil.CODEC,id);tag.putInt("Regular",a.regular);tag.putInt("Boosted",a.boosted);list.add(tag);}});
        return list;
    }
    public void load(ListTag list){
        accounts.clear();
        for(int i=0;i<list.size();i++){
            var tag=list.getCompoundOrEmpty(i);if(!tag.read("Player", net.minecraft.core.UUIDUtil.CODEC).isPresent())continue;
            Account a=new Account();a.regular=Math.clamp(tag.getIntOr("Regular", 0),0,CollectorRoulette.MAX_CREDITS);a.boosted=Math.clamp(tag.getIntOr("Boosted", 0),0,CollectorRoulette.MAX_CREDITS-a.regular);
            if(a.regular+a.boosted>0)accounts.put(tag.read("Player", net.minecraft.core.UUIDUtil.CODEC).orElse(null),a);
        }
    }
}
