package com.mdk.cosmetic;
import net.minecraft.world.item.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import java.util.List;
public final class CollectorRecyclerItem extends BlockItem {
    public CollectorRecyclerItem(Block b,Properties p){super(b,p);}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<net.minecraft.network.chat.Component> lines, TooltipFlag flag){super.appendHoverText(stack, context, display, lines, flag);var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();if(data.getLongOr("Raw", 0L)>0)lines.accept(Component.translatable("screen.mdkcosmetic.recycler_carried",CollectorRecyclingValues.format(CollectorRecyclingValues.savedUnits(data,"Raw"))).withStyle(ChatFormatting.AQUA));lines.accept(Component.translatable("tooltip.mdkcosmetic.recycler").withStyle(ChatFormatting.GRAY));}
}
