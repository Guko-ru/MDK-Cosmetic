package com.mdk.cosmetic.client;
import com.mdk.cosmetic.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
public final class CollectorWayfinderScreen extends AbstractContainerScreen<CollectorWayfinderMenu> {
    private static final int W=196,H=254;private float scale=1;
    private final EquipmentResonanceTheme theme=new EquipmentResonanceTheme();
    private final EditBox[] fields=new EditBox[3];private Button travel;
    public CollectorWayfinderScreen(CollectorWayfinderMenu m,Inventory i,Component t){super(m,i,t, W, H);}
    private static Component tr(String key){return Component.translatable("screen.mdkcosmetic.wayfinder_"+key);}
    @Override protected void init(){
        String[] old=new String[3];for(int i=0;i<3;i++)if(fields[i]!=null)old[i]=fields[i].getValue();
        scale=Math.max(.25F,Math.min(1F,Math.min((width-10F)/W,(height-10F)/H)));super.init();leftPos=Math.round((width/scale-W)/2);topPos=Math.round((height/scale-H)/2);
        var p=minecraft.player;int[] coords={p.getBlockX(),p.getBlockY(),p.getBlockZ()};
        for(int i=0;i<3;i++){fields[i]=new EditBox(font,leftPos+19+i*56,topPos+95,46,19,Component.literal("XYZ".substring(i,i+1)));fields[i].setMaxLength(10);com.mdk.cosmetic.client.EditBoxFilter.install(fields[i], s->s.matches("-?[0-9]*"));fields[i].setValue(old[i]!=null?old[i]:Integer.toString(coords[i]));fields[i].setTextColor(0xFFE9F6FF);fields[i].setResponder(s->validate());addRenderableWidget(fields[i]);}
        travel=addRenderableWidget(Button.builder(tr("go"),b->send()).bounds(leftPos+19,topPos+129,158,22).build());validate();
    }
    private void validate(){if(travel==null)return;boolean valid=true;for(var f:fields)if(f!=null)try{Integer.parseInt(f.getValue());}catch(NumberFormatException ex){valid=false;}travel.active=valid;}
    private void send(){try{net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorDevicePayload(menu.containerId,0,Integer.parseInt(fields[0].getValue()),Integer.parseInt(fields[1].getValue()),Integer.parseInt(fields[2].getValue())));}catch(NumberFormatException ignored){}}
    @Override protected void containerTick(){super.containerTick();for(int i=0;i<3;i++){boolean editable=menu.axis()==3||menu.axis()==i;fields[i].setEditable(editable);fields[i].setTextColor(editable?0xFFF0F7FF:0xFF697A8A);}}
    private void renderMachineBackground(GuiGraphicsExtractor g,float partial,int mx,int my){
        theme.update(minecraft.player);double time=net.minecraft.util.Util.getMillis()/1000D;theme.background(g,leftPos,topPos,W,H,time);theme.panel(g,leftPos+9,topPos+31,178,125);
        g.centeredText(font,title,leftPos+98,topPos+12,0xFFE9F5FF);g.centeredText(font,tr(menu.axis()==3?"stable":"axis_"+menu.axis()),leftPos+98,topPos+39,theme.accent());
        int color=menu.connected()?0xFF7DF0C4:0xFFFFD184;g.centeredText(font,tr(menu.connected()?"linked":"price"),leftPos+98,topPos+57,color);
        for(int i=0;i<3;i++)g.centeredText(font,Component.literal("XYZ".substring(i,i+1)),leftPos+42+i*56,topPos+80,menu.axis()==3||menu.axis()==i?theme.accent():0xFF5A6B7B);
        g.centeredText(font,tr(menu.error()==0?"safe":"error_"+menu.error()),leftPos+98,topPos+118,menu.error()==0?0xFF88A1B5:0xFFFF9587);g.text(font,playerInventoryTitle,leftPos+17,topPos+159,0xFF9DB3C3,false);
        for(var s:menu.slots)theme.slot(g,leftPos+s.x,topPos+s.y);
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my){}
    @Override public void extractBackground(GuiGraphicsExtractor g,int x,int y,float pt){}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float pt){extractTransparentBackground(g);g.pose().pushMatrix();g.pose().scale(scale,scale);renderMachineBackground(g,pt,(int)(mx/scale),(int)(my/scale));super.extractRenderState(g,(int)(mx/scale),(int)(my/scale),pt);g.pose().popMatrix();if(hoveredSlot!=null&&hoveredSlot.hasItem())g.setTooltipForNextFrame(font,hoveredSlot.getItem(),mx,my);}
    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble){
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button();return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()), mdkDouble);}
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy){
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button();return super.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()), dx/scale, dy/scale);}
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse){
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button();return super.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()));}
    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent mdkKey){
        int key = mdkKey.key(), scan = mdkKey.keycode(), mods = mdkKey.modifiers();if(key!=256&&getFocused() instanceof EditBox f&&f.isFocused()){f.keyPressed(mdkKey);return true;}return super.keyPressed(mdkKey);}
}
