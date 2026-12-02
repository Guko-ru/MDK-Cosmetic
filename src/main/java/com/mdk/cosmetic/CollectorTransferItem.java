package com.mdk.cosmetic;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;


public final class CollectorTransferItem extends BlockItem {

    public CollectorTransferItem(Block b,Properties p){super(b,p);}

    public static CompoundTag read(ItemStack stack){return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompoundOrEmpty("CollectorTransfer");}

    public static void write(ItemStack stack,CompoundTag config){var t=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();t.put("CollectorTransfer",config);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(t));}

    @Override public InteractionResult useOn(UseOnContext context){

        var l=context.getLevel();if(l.getBlockEntity(context.getClickedPos()) instanceof CollectorMemoryCoreBlockEntity core&&!context.isSecondaryUseActive()){

            if(!l.isClientSide()){var p=context.getPlayer();if(!core.access().permits(p,CollectorMemoryAccess.STORAGE)){CollectorMemoryAccess.denied(p);return InteractionResult.FAIL;}if(!core.automationReady()){if(p!=null)p.displayClientMessage(Component.translatable("message.mdkcosmetic.automation_inactive"),true);return InteractionResult.CONSUME;}

                var link=new CollectorTransferLink();link.bind(core,p.getUUID());var cfg=read(context.getItemInHand());cfg.put("Link",link.save());write(context.getItemInHand(),cfg);if(p!=null)p.displayClientMessage(Component.translatable("message.mdkcosmetic.automation_bound",core.getBlockPos().toShortString()),true);

            }return (l.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

        }return super.useOn(context);

    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext ctx, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<net.minecraft.network.chat.Component> lines, TooltipFlag flags){super.appendHoverText(stack, ctx, display, lines, flags);var link=new CollectorTransferLink();link.load(read(stack).getCompoundOrEmpty("Link"));lines.accept(Component.translatable(link.linked()?"tooltip.mdkcosmetic.bus_bound":"tooltip.mdkcosmetic.bus_bind",link.pos().toShortString(),link.dimension()).withStyle(link.linked()?ChatFormatting.AQUA:ChatFormatting.GRAY));}

}

