package com.mdk.cosmetic;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import java.math.BigDecimal;
import java.util.*;

/** 1280 subdivisions represent tenths and every fraction from old saves exactly. */
public final class CollectorRecyclingValues {
    public static final int SCALE=1280,SHARD_COST=1000*SCALE;
    public static final int[] TIERS={64000,11520,5120,2560,1280,960,640,160,128};
    private static final Map<Integer,TagKey<Item>> TAGS=new LinkedHashMap<>();
    static{for(int tier:TIERS)TAGS.put(tier,TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"recycling/value_"+tier)));}
    private CollectorRecyclingValues(){}
    public static int units(ItemStack stack){if(stack.isEmpty()||!stack.getComponentsPatch().isEmpty())return 0;for(var e:TAGS.entrySet())if(stack.is(e.getValue()))return e.getKey();return 0;}
    public static String format(long units){return BigDecimal.valueOf(units).divide(BigDecimal.valueOf(SCALE)).stripTrailingZeros().toPlainString();}
    public static long savedUnits(net.minecraft.nbt.CompoundTag tag, String key) {
        long amount = Math.max(0, tag.getLongOr(key, 0L));
        return tag.getIntOr("RawScale", 0) == SCALE ? amount
                : amount > Long.MAX_VALUE / 5 ? Long.MAX_VALUE : amount * 5;
    }
}
