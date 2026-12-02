package com.mdk.cosmetic.client;

import com.mdk.cosmetic.endcity.ArchonDialogue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import com.mdk.cosmetic.platform.Networking;

public final class ArchonDialogueScreen extends Screen {
    private final ArchonDialogue.View view;
    private int left,top,w,h,storyHeight,columns,rowHeight;
    private final net.minecraft.world.item.ItemStack coin = new net.minecraft.world.item.ItemStack(com.mdk.cosmetic.MDKCosmetic.PURIFIED_COLLECTOR_COIN.get());
    private final net.minecraft.world.item.ItemStack clock = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CLOCK);
    ArchonDialogueScreen(ArchonDialogue.View view){super(view.speaker());this.view=view;}
    public static void show(ArchonDialogue.View view){Minecraft.getInstance().gui.setScreen(new ArchonDialogueScreen(view));}
    public static void dismiss(long ticket){
        var game=Minecraft.getInstance();
        if(game.gui.screen() instanceof ArchonDialogueScreen current && current.view.ticket()==ticket) game.gui.setScreen(null);
    }
    @Override public void removed(){
        super.removed();
        if(Minecraft.getInstance().getConnection()!=null) Networking.sendToServer(new ArchonDialogue.Choice(view.ticket(),-1));
    }
    public ArchonDialogue.View view(){return view;}
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        w=Math.min(width-18,386); columns=view.rows().size()>5?2:1;
        int lines=font.split(view.story(),w-30).size();
        storyHeight=Math.max(26,lines*(font.lineHeight+1)+6);
        int n=(view.rows().size()+columns-1)/columns;
        rowHeight=Math.min(25,Math.max(17,(height-60-storyHeight)/Math.max(1,n)));
        h=51+storyHeight+n*rowHeight; left=(width-w)/2;top=(height-h)/2;
        int buttonW=(w-24-(columns-1)*4)/columns;
        for(int i=0;i<view.rows().size();i++){
            var row=view.rows().get(i);
            var button=new Button(left+12+(i%columns)*(buttonW+4),top+40+storyHeight+i/columns*rowHeight,buttonW,rowHeight-2,row.label(),
                    b->Networking.sendToServer(new ArchonDialogue.Choice(view.ticket(),row.action())),supplier->supplier.get()){
                @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
                    int x=getX(),y=getY(); boolean hover=active&&isHoveredOrFocused();
                    g.fillGradient(x,y,x+getWidth(),y+getHeight(),hover?0xff50405c:0xff2c2836,0xff211e29);
                    g.outline(x,y,getWidth(),getHeight(),hover?0xffd9afd9:active?0xff886f62:0xff4f4856);
                    g.item(row.icon(),x+3,y+(getHeight()-16)/2);
                    int color=active?0xffe8ded6:0xffaaa1b1;
                    if(row.action()>=10 && row.action()<=16 && getHeight()>=19) {
                        var title=row.icon().getHoverName();
                        if(font.width(title)<=getWidth()-26) g.text(font,title,x+22,y+2,color,false);
                        else scrollLabel(g,font,title,x+22,y,x+getWidth()-4,y+12,color);
                        int price=ArchonDialogue.cost(row.action()-10);
                        int lineY=y+getHeight()-10;
                        drawSmallIcon(g,coin,x+22,lineY);
                        String count="×"+price;
                        g.text(font,count,x+32,lineY+1,0xffe4c99b,false);
                        if(row.label().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tr
                                && tr.getKey().equals("archon.mdkcosmetic.wait_trade") && tr.getArgs().length>1) {
                            int next=x+38+font.width(count);
                            drawSmallIcon(g,clock,next,lineY);
                            g.text(font,ArchonDialogue.text("minutes",tr.getArgs()[1]),next+10,lineY+1,0xffb9a7ca,false);
                        }
                    } else scrollLabel(g,font,getMessage(),x+22,y,x+getWidth()-4,y+getHeight(),color);
                }
            };
            button.active=row.enabled();addRenderableWidget(button);
        }
    }
    private void drawSmallIcon(GuiGraphicsExtractor g,net.minecraft.world.item.ItemStack item,int x,int y) {
        var pose=g.pose();
        pose.pushMatrix(); pose.translate(x, y); pose.scale(.5f, .5f);
        g.item(item,0,0); pose.popMatrix();
    }
    private static void scrollLabel(GuiGraphicsExtractor graphics, net.minecraft.client.gui.Font font,
            Component label, int left, int top, int right, int bottom, int color) {
        int overflow = Math.max(0, font.width(label) - (right - left));
        int period = Math.max(2000, overflow * 65);
        double phase = (net.minecraft.util.Util.getMillis() % period) / (double) period;
        int offset = (int) Math.round((0.5 - 0.5 * Math.cos(phase * 2 * Math.PI)) * overflow);
        graphics.enableScissor(left, top, right, bottom);
        graphics.text(font, label, left - offset, (top + bottom - font.lineHeight) / 2, color, true);
        graphics.disableScissor();
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partial) {}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        super.extractTransparentBackground(g);
        g.fillGradient(left,top,left+w,top+h,0xff211c2b,0xff191922);
        g.outline(left,top,w,h,0xffa28a71);
        g.text(font,title,left+12,top+8,0xffefd6ac);
        g.text(font,ArchonDialogue.text("reputation",view.reputation()),left+12,top+21,0xffc3a7e3);
        g.fill(left+12,top+32,left+w-12,top+33,0xff69536c);
        int y=top+39;for(var line:font.split(view.story(),w-30)){g.text(font,line,left+14,y,0xffddd1e1,false);y+=font.lineHeight+1;}
        for(var child:children())if(child instanceof Button widget) widget.extractRenderState(g,mx,my,partial);
        for(var widget:children())if(widget instanceof Button b&&b.isMouseOver(mx,my)&&font.width(b.getMessage())>b.getWidth()-30)
            g.setTooltipForNextFrame(font,font.split(b.getMessage(),Math.min(220,width-16)),mx,my);
    }
}
