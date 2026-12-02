package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorMemoryMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Native memory slots and pagination on the shared animated resonance canvas. */
public final class CollectorMemoryScreen extends AbstractContainerScreen<CollectorMemoryMenu> {
    private static final int W=176,H=208;
    private final EquipmentResonanceTheme theme=new EquipmentResonanceTheme();
    private float scale=1;
    public CollectorMemoryScreen(CollectorMemoryMenu menu,Inventory inv,Component title){super(menu,inv,title,176,208);inventoryLabelY=111;}
    @Override protected void init(){scale=Math.max(.25f,Math.min(1f,Math.min((width-8f)/W,(height-8f)/H)));super.init();leftPos=Math.round((width/scale-W)/2);topPos=Math.round((height/scale-H)/2);}
    private void renderMachineBackground(GuiGraphicsExtractor g,float partial,int mx,int my){
        theme.update(minecraft==null?null:minecraft.player);double time=net.minecraft.util.Util.getMillis()/1000.0;
        theme.background(g,leftPos,topPos,W,H,time);
        theme.panel(g,leftPos+5,topPos+18,166,64);theme.panel(g,leftPos+5,topPos+121,166,82);
        for(int i=0;i<27;i++)theme.slot(g,leftPos+8+i%9*18,topPos+22+i/9*18);
        for(int i=0;i<36;i++)theme.slot(g,leftPos+8+i%9*18,topPos+(i<27?123+i/9*18:181));
        int x=mx-leftPos,y=my-topPos;
        theme.button(g,leftPos+8,topPos+87,27,17,false,x>=8&&x<35&&y>=87&&y<104,time);
        theme.button(g,leftPos+141,topPos+87,27,17,false,x>=141&&x<168&&y>=87&&y<104,time);
        int pages=Math.min(12,menu.getPages()),current=(int)((long)menu.getPage()*pages/menu.getPages());
        for(int i=0;i<pages;i++)g.fill(leftPos+88-pages*3+i*6,topPos+104,leftPos+92-pages*3+i*6,topPos+105,i==current?theme.accent():0xFF415160);
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my){
        var visible=font.plainSubstrByWidth(title.getString(),160);g.centeredText(font,visible,88,6,0xFFE5EDF7);
        g.centeredText(font,"‹",21,91,theme.accent());g.centeredText(font,"›",154,91,theme.accent());
        g.centeredText(font,(menu.getPage()+1)+" / "+menu.getPages(),88,91,0xFFCCD8E3);
        g.text(font,Component.translatable("container.inventory"),8,111,0xFFBAC9D8,false);
        for(int i=0;i<27;i++){
            long n=menu.getQuantity(i);if(n<=1)continue;
            String count=n>=1_000_000?((n/100_000)/10.0)+"m":n>=1000?(n/1000)+"k":Long.toString(n);
            int x=8+i%9*18,y=22+i/9*18;g.text(font,count,x+16-font.width(count),y+10,0xFFF4F8FF,true);
        }
    }
    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble){
        double mx = mdkMouse.x(), my = mdkMouse.y(); int button = mdkMouse.button();
        double x=mx/scale-leftPos,y=my/scale-topPos;
        if(button==0&&y>=87&&y<104&&((x>=8&&x<35)||(x>=141&&x<168))){
            if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,x<88?0:1);return true;
        }
        return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(mx/scale, my/scale, mdkMouse.buttonInfo()), mdkDouble);
    }
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse){
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();return super.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()));}
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy){
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();return super.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()), dx/scale, dy/scale);}
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial){}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        extractTransparentBackground(g);int x=(int)(mx/scale),y=(int)(my/scale);
        g.pose().pushMatrix();g.pose().scale(scale, scale);renderMachineBackground(g,partial,x,y);super.extractRenderState(g,x,y,partial);g.pose().popMatrix();
        if(hoveredSlot!=null&&hoveredSlot.hasItem()&&menu.getCarried().isEmpty())g.setTooltipForNextFrame(font,hoveredSlot.getItem(),mx,my);
    }
}
