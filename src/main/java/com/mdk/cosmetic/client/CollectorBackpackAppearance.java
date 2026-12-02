package com.mdk.cosmetic.client;
import com.mdk.cosmetic.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
/** Modal input is consumed before any native inventory slot can receive the click. */
public final class CollectorBackpackAppearance {
    public boolean open;
    private static Component tr(String key){return Component.translatable("screen.mdkcosmetic.backpack_skin_"+key);}
    public static void gear(GuiGraphics g,int x,int y,int accent){
        g.fill(x,y,x+18,y+18,0xFF182C3A);g.renderOutline(x,y,18,18,accent);double t=net.minecraft.util.Util.getMillis()*.0006;
        for(int i=0;i<8;i++){double a=t+i*Math.PI/4;int px=x+9+(int)Math.round(Math.cos(a)*5),py=y+9+(int)Math.round(Math.sin(a)*5);g.fill(px-1,py-1,px+2,py+2,accent);}g.fill(x+6,y+6,x+12,y+12,accent);g.fill(x+8,y+8,x+10,y+10,0xFF091620);
    }
    private static final int WIDTH = 280, HEIGHT = 220, FIRST = 25, STEP = 28;
    public void render(GuiGraphics g,int left,int top,int width,int height,int selected,int unlocks,int accent,int error) {
        if (!open) return;
        var font = Minecraft.getInstance().font;
        int x = left + (width-WIDTH)/2, y = top + (height-HEIGHT)/2;
        g.pose().pushMatrix();
        g.nextStratum();
        g.fill(left,top,left+width,top+height,0xd9040a13);
        g.fillGradient(x,y,x+WIDTH,y+HEIGHT,0xff20303f,0xff0a1522);
        g.renderOutline(x,y,WIDTH,HEIGHT,accent);
        g.drawString(font,tr("title"),x+13,y+9,0xffe7f6ff,false);
        g.drawString(font,"×",x+WIDTH-16,y+8,0xffa6baca,false);
        for (int row=0; row<CollectorBackpackSkins.STYLES.size(); row++) {
            int id=CollectorBackpackSkins.STYLES.get(row), yy=y+FIRST+row*STEP;
            boolean owned=(unlocks & (1<<id))!=0, active=selected==id;
            g.fill(x+9,yy,x+WIDTH-9,yy+25,active?0xff2a4052:0xff132333);
            g.renderOutline(x+9,yy,WIDTH-18,25,active?accent:0xff344c5d);
            CollectorBackpackDesign.preview(g,x+15,yy+4,id);
            g.drawString(font,tr(Integer.toString(id)),x+38,yy+3,active?0xfff3faff:0xffcddce9,false);
            Component hint;
            if (active) hint=tr("equipped");
            else if (owned) hint=tr("available");
            else if (id==4 || id==5) hint=tr("price_"+id);
            else hint=Component.translatable("screen.mdkcosmetic.backpack_skin_goal",
                        Component.translatable("advancements.mdkcosmetic."+CollectorBackpackSkins.advancement(id)+".title"));
            g.drawString(font,hint,x+38,yy+14,owned?0xff94bdc1:0xffe2bb89,false);
            if (active) g.drawString(font,"✓",x+WIDTH-27,yy+8,accent,false);
        }
        g.drawCenteredString(font,tr(error>0?"missing_funds":"payment"),x+WIDTH/2,y+HEIGHT-16,
                error>0?0xffff978c:0xff9eb2c4);
        g.pose().popMatrix();
    }
    public boolean click(double x,double y,int width,int height,int container,int button) {
        if (!open) return false;
        if (button!=0) return true;
        int xx=(width-WIDTH)/2, yy=(height-HEIGHT)/2;
        if (x<xx||x>=xx+WIDTH||y<yy||y>=yy+HEIGHT||(x>=xx+WIDTH-26 && y<yy+FIRST)) {
            open=false;
            return true;
        }
        for (int row=0;row<CollectorBackpackSkins.STYLES.size();row++) {
            int top=yy+FIRST+row*STEP;
            if(x>=xx+9 && x<xx+WIDTH-9 && y>=top && y<top+25) {
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorDevicePayload(container,1,CollectorBackpackSkins.STYLES.get(row),0,0));
                break;
            }
        }
        return true;
    }
}
