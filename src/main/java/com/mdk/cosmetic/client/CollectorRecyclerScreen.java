package com.mdk.cosmetic.client;

import com.mdk.cosmetic.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import java.util.ArrayList;

public final class CollectorRecyclerScreen extends CollectorAutomationScreen<CollectorRecyclerMenu> {
    public CollectorRecyclerScreen(CollectorRecyclerMenu m,Inventory i,Component t){super(m,i,t);}
        @Override protected void renderMachineBackground(GuiGraphicsExtractor g,float pt,int mx,int my){
        header(g,tr("recycler_status_"+menu.status()),menu.status()==2||menu.status()==3||menu.status()==5?0xFFFFC181:0xFF98B9C9);
        panel(g,12,50,192,84);panel(g,214,50,194,84);panel(g,12,141,396,53);panel(g,214,204,194,92);
        text(g,tr("feedstock"),26,53,164,theme.accent());text(g,tr("conversion"),228,56,166,theme.accent());
        boolean working=menu.running()&&!menu.paused()&&menu.status()==1;gear(g,258,95,20,working);
        int phase=(int)(time*26)%54;for(int x=0;x<54;x+=3){int c=working&&Math.floorMod(x-phase,54)<12?theme.accent():theme.tint(0xFF273E4E);g.fill(leftPos+284+x,topPos+103,leftPos+286+x,topPos+105,c);}
        text(g,tr("yield"),339,78,60,0xFFABC0CC);text(g,tr(menu.running()?menu.paused()?"paused":"locked":"feed_hint"),26,121,164,0xFF8EA8B8);
        long needed=CollectorRecyclingValues.SHARD_COST;int fill=(int)Math.min(376,376D*menu.raw()/needed);g.fill(leftPos+22,topPos+149,leftPos+398,topPos+159,0xFF070E17);
        for(int x=0;x<fill;x+=4)g.fill(leftPos+22+x,topPos+149,leftPos+22+Math.min(fill,x+4),topPos+159,EquipmentResonanceTheme.mix(0xFF213545,theme.palette(x/376D+time*.045),.70));
        text(g,tr("raw",CollectorRecyclingValues.format(menu.raw())),27,150,362,0xFFF0F6FC);
        text(g,tr("total_raw",CollectorRecyclingValues.format(menu.totalRaw())),26,168,182,0xFFA9BFCC);text(g,tr("processed",Long.toString(menu.processed())),26,182,182,0xFF8DA9BB);
        text(g,tr("produced",Long.toString(menu.produced())),225,168,141,theme.accent());text(g,tr(menu.connected()?"free":"fee"),225,182,141,menu.connected()?0xFF8FEAC0:0xFFFFCE8A);
        inventory(g);if(menu.connected()){text(g,tr("linked"),374,174,25,0xFF8FEAC0);}else if(!menu.slots.get(28).hasItem())text(g,"+",379,174,9,0xFF557182);
        button(g,228,215,166,25,tr(menu.running()?menu.paused()?"resume":"pause":"start"),working,mx,my);button(g,228,247,166,25,tr("stop"),false,mx,my);text(g,tr(menu.paid()?"batch_paid":"one_batch"),228,282,166,0xFF91ADBE);
    }
    @Override protected boolean control(double mx,double my){if(inside(mx,my,228,215,166,25)){send(0);return true;}if(inside(mx,my,228,247,166,25)){send(1);return true;}return false;}
    @Override protected void tooltip(GuiGraphicsExtractor g,int mx,int my){var s=hoveredSlot.getItem();var lines=new ArrayList<>(s.getTooltipLines(Item.TooltipContext.of(minecraft.level),minecraft.player,TooltipFlag.NORMAL));if(hoveredSlot.index<27||hoveredSlot.index>=CollectorRecyclerMenu.PLAYER_START){int value=CollectorRecyclingValues.units(s);lines.add(tr(value>0?"value":"unpriced",CollectorRecyclingValues.format(value)).withStyle(value>0?net.minecraft.ChatFormatting.AQUA:net.minecraft.ChatFormatting.GRAY));}else if(hoveredSlot.index==28)lines.add(tr("fee").withStyle(net.minecraft.ChatFormatting.GOLD));g.setTooltipForNextFrame(font,lines,java.util.Optional.empty(),mx,my);}
}
