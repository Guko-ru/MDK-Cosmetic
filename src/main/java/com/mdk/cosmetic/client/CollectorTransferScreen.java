package com.mdk.cosmetic.client;

import com.mdk.cosmetic.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.component.CustomData;

public final class CollectorTransferScreen extends CollectorAutomationScreen<CollectorTransferMenu> {
    public CollectorTransferScreen(CollectorTransferMenu m,Inventory i,Component t){super(m,i,t);}
        @Override protected void renderMachineBackground(GuiGraphicsExtractor g,float pt,int mx,int my){
        header(g,tr("bus_status_"+menu.status()),menu.status()==0?0xFF91DCC0:0xFFFFC181);
        panel(g,12,50,90,84);panel(g,112,50,222,84);panel(g,340,50,68,42);panel(g,340,106,68,42);panel(g,12,145,322,49);panel(g,340,153,68,41);panel(g,214,204,194,92);
        text(g,tr("filters").append(" · "+menu.filterCount()),26,54,64,theme.accent());text(g,tr(menu.importer()?"import_flow":"export_flow"),125,57,196,theme.accent());
        int last = menu.visibleLastFilterRow();
        if (last > 0) {
            int thumb = Math.max(8, 54 * 3 / (last + 3));
            int y = 67 + (int)((54 - thumb) * (long)menu.visibleFilterRow() / last);
            g.fill(leftPos+89,topPos+67,leftPos+93,topPos+121,0xFF152431);
            g.fill(leftPos+89,topPos+y,leftPos+93,topPos+y+thumb,theme.accent());
        }
        gear(g,menu.importer()?291:151,100,17,menu.enabled()&&menu.status()==0);int start=menu.importer()?130:181,end=menu.importer()?260:309;
        g.fill(leftPos+start,topPos+99,leftPos+end,topPos+101,theme.tint(0xFF304D60));for(int i=0;i<3;i++){int x=start+Math.floorMod((int)(time*24)+i*22,end-start);for(int j=0;j<5;j++){int a=menu.importer()?x+j:x-j;g.fill(leftPos+a,topPos+96+j,leftPos+a+1,topPos+104-j,theme.accent());}}
        text(g,tr("ghost_hint"),125,119,195,0xFF93ADBE);text(g,tr("memory"),345,54,58,0xFF9EB6C5);text(g,tr("buffer"),345,110,58,0xFF9EB6C5);
        var tag=menu.slots.get(9).getItem().getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();boolean linked=tag.read("Identity", net.minecraft.core.UUIDUtil.CODEC).isPresent();
        text(g,tr(linked?"linked":"bind"),26,154,292,linked?0xFF8EE1BE:0xFFFFCB88);if(linked){BlockPos p=BlockPos.of(tag.getLongOr("Pos", 0L));text(g,tag.getStringOr("Dimension", "")+"  ·  "+p.getX()+" / "+p.getY()+" / "+p.getZ(),26,168,292,0xFF92B0C3);}else text(g,tr("bind_hint"),26,168,292,0xFF92B0C3);
        text(g,tr("transferred"),345,159,58,0xFF92B0C3);text(g,Long.toString(menu.moved()),345,178,58,theme.accent());text(g,tr(menu.blacklist()?"deny_hint":"allow_hint"),26,183,292,0xFF718EA2);
        inventory(g);button(g,228,210,166,19,tr(menu.enabled()?"enabled":"disabled"),menu.enabled(),mx,my);button(g,228,232,166,19,tr(menu.blacklist()?"deny":"allow"),false,mx,my);button(g,228,254,166,19,tr(menu.exact()?"exact":"item_only"),menu.exact(),mx,my);button(g,228,276,166,19,tr("redstone_"+menu.redstone()),false,mx,my);
        if(!menu.slots.get(10).hasItem())text(g,"·",356,126,8,0xFF4E6F83);
    }
    @Override protected boolean control(double mx,double my){for(int i=0;i<4;i++)if(inside(mx,my,228,210+i*22,166,19)){send(i);return true;}return false;}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
        if(dy!=0 && inside(x/scale,y/scale,12,50,90,84)) {
            send(dy>0 ? CollectorTransferMenu.SCROLL_UP : CollectorTransferMenu.SCROLL_DOWN);
            return true;
        }
        return super.mouseScrolled(x,y,dx,dy);
    }
    @Override protected void tooltip(GuiGraphicsExtractor g,int mx,int my){if(hoveredSlot.index==9){g.setTooltipForNextFrame(font,tr("bind_hint"),mx,my);return;}super.tooltip(g,mx,my);}
}
