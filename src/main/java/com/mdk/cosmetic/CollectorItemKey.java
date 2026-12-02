package com.mdk.cosmetic;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.*;
/** Private stored templates are immutable; counts are deliberately excluded from a key. */
public record CollectorItemKey(Item item,DataComponentMap components){public static CollectorItemKey of(ItemStack stack){return new CollectorItemKey(stack.getItem(),stack.getComponents());}}
