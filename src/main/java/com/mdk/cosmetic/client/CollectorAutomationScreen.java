package com.mdk.cosmetic.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** One scaled coordinate system for rendering, native container slots and every pointer event. */
abstract class CollectorAutomationScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    static final int W=420,H=308; protected float scale=1; protected double time;
    protected final EquipmentResonanceTheme theme=new EquipmentResonanceTheme();
    CollectorAutomationScreen(M m,Inventory i,Component t){super(m,i,t, W, H);}
    protected static net.minecraft.network.chat.MutableComponent tr(String key,Object...args){return Component.translatable("screen.mdkcosmetic.automation_"+key,args);}
    @Override protected void init(){scale=Math.max(.25F,Math.min(1F,Math.min((width-12F)/W,(height-12F)/H)));super.init();leftPos=Math.round((width/scale-W)/2);topPos=Math.round((height/scale-H)/2);}
    protected void text(GuiGraphicsExtractor g,Component text,int x,int y,int max,int color){float s=Math.min(1F,max/(float)Math.max(1,font.width(text)));g.pose().pushMatrix();g.pose().translate(leftPos+x, topPos+y);g.pose().scale(s, s);g.text(font,text,0,0,color,false);g.pose().popMatrix();}
    protected void text(GuiGraphicsExtractor g,String text,int x,int y,int max,int color){text(g,Component.literal(text),x,y,max,color);}
    protected void panel(GuiGraphicsExtractor g,int x,int y,int w,int h){theme.panel(g,leftPos+x,topPos+y,w,h);}
    protected void button(GuiGraphicsExtractor g,int x,int y,int w,int h,Component label,boolean active,int mx,int my){theme.button(g,leftPos+x,topPos+y,w,h,active,inside(mx,my,x,y,w,h),time);int tw=font.width(label);text(g,label,x+8,y+(h-8)/2,w-16,active?theme.accent():0xFFD6E6EE);}
    protected boolean inside(double mx,double my,int x,int y,int w,int h){return mx>=leftPos+x&&mx<leftPos+x+w&&my>=topPos+y&&my<topPos+y+h;}
    protected void send(int id){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    protected Component headerBadge(){return tr("network");}
    protected void header(GuiGraphicsExtractor g,Component status,int color){theme.update(minecraft.player);time=net.minecraft.util.Util.getMillis()/1000D;theme.background(g,leftPos,topPos,W,H,time);text(g,title,18,13,310,0xFFE9F5FF);text(g,headerBadge(),325,15,78,theme.accent());g.fill(leftPos+12,topPos+31,leftPos+408,topPos+32,theme.tint(0xFF334C5D));text(g,status,18,38,384,color);}
    protected void inventory(GuiGraphicsExtractor g){panel(g,12,197,192,99);text(g,playerInventoryTitle,26,201,164,0xFF9BB2C2);for(var s:menu.slots)if(s.isActive())theme.slot(g,leftPos+s.x,topPos+s.y);}
    protected void line(GuiGraphicsExtractor g,int x,int y,int w){g.fill(leftPos+x,topPos+y,leftPos+x+w,topPos+y+1,theme.tint(0xFF304554));}
    protected void gear(GuiGraphicsExtractor g,int cx,int cy,int r,boolean active){int col=active?theme.accent():theme.tint(0xFF4B677A);double angle=active?time*.8:0;for(int i=0;i<12;i++){double a=i*Math.PI/6+angle;int x=(int)(cx+Math.cos(a)*r),y=(int)(cy+Math.sin(a)*r);g.fill(leftPos+x-2,topPos+y-2,leftPos+x+3,topPos+y+3,col);}for(int i=0;i<80;i++){double a=i*Math.PI/40;int x=(int)(cx+Math.cos(a)*(r-4)),y=(int)(cy+Math.sin(a)*(r-4));g.fill(leftPos+x,topPos+y,leftPos+x+2,topPos+y+2,col);}g.fill(leftPos+cx-4,topPos+cy-4,leftPos+cx+5,topPos+cy+5,col);g.fill(leftPos+cx-1,topPos+cy-1,leftPos+cx+2,topPos+cy+2,0xFF0B1520);}
    @Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my){}
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float pt){}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float pt){extractTransparentBackground(g);g.pose().pushMatrix();g.pose().scale(scale, scale);renderMachineBackground(g,pt,(int)(mx/scale),(int)(my/scale));super.extractRenderState(g,(int)(mx/scale),(int)(my/scale),pt);g.pose().popMatrix();if(hoveredSlot!=null&&hoveredSlot.hasItem()&&menu.getCarried().isEmpty())tooltip(g,mx,my);}
    protected abstract void renderMachineBackground(GuiGraphicsExtractor graphics, float partialTick, int mouseX, int mouseY);
    protected void tooltip(GuiGraphicsExtractor g,int mx,int my){g.setTooltipForNextFrame(font,hoveredSlot.getItem(),mx,my);}
    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble){
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button();double mx=x/scale,my=y/scale;if(b==0&&control(mx,my))return true;return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(mx, my, mdkMouse.buttonInfo()), mdkDouble);}
    protected abstract boolean control(double mx,double my);
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy){
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button();return super.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()), dx/scale, dy/scale);}
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse){
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button();return super.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()));}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return super.mouseScrolled(x/scale,y/scale,dx,dy);}
}
