package com.mdk.cosmetic;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.*;
import net.minecraft.world.item.trading.*;
import com.mdk.cosmetic.platform.Events.PlayerInteractEvent;
import java.util.Optional;

public final class ShardGuardWanderingTrades {
    private static final String ROLLED="mdkcosmetic_shard_guard_trade_rolled";
    private ShardGuardWanderingTrades(){}
    public static void onInteract(PlayerInteractEvent.EntityInteract e){
        if(e.getEntity() instanceof ServerPlayer&&e.getTarget() instanceof WanderingTrader trader)addOnce(trader);
    }
    public static void addOnce(WanderingTrader trader){
        if(trader.level().isClientSide()||com.mdk.cosmetic.platform.PersistentData.of(trader).getBooleanOr(ROLLED, false))return;
        com.mdk.cosmetic.platform.PersistentData.of(trader).putBoolean(ROLLED,true);
        var random=trader.getRandom();if(random.nextInt(4)!=0)return;
        int choice=random.nextInt(4);var slot=new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}[choice];
        int cost=new int[]{16,24,20,16}[choice];
        trader.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD,cost),Optional.empty(),new ItemStack(CollectorArmorTiers.piece(1,slot)),1,0,0f));
    }
}
