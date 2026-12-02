package com.mdk.cosmetic.client;

import com.mdk.cosmetic.progression.ArenaMatches;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ArenaEntryScreen extends Screen {
    private final ArenaMatches.Prompt offer;
    private final EquipmentResonanceTheme theme=new EquipmentResonanceTheme();
    private int x,y,w,h;
    private java.util.List<net.minecraft.util.FormattedCharSequence> lines;
    private ArenaEntryScreen(ArenaMatches.Prompt offer){super(ArenaMatches.label("registrar"));this.offer=offer;}
    public static void open(ArenaMatches.Prompt offer){Minecraft.getInstance().setScreen(new ArenaEntryScreen(offer));}
    private boolean challenge;
    private void enter(com.mdk.cosmetic.progression.ArenaMode mode) {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new ArenaMatches.Enroll(offer.registrar(),offer.uuid(),mode));onClose();
    }
    @Override protected void init() {
        theme.update(minecraft.player);w=Math.min(width-18,360);
        lines=font.split(ArenaMatches.label(challenge?"warning":"tourney"),w-28);
        int actions=challenge?2:5;
        h=48+font.lineHeight*lines.size()+actions*22;x=(width-w)/2;y=(height-h)/2;
        int row=y+h-actions*22-4;
        if(challenge){
            addRenderableWidget(new Seal(x+12,row,w-24,ArenaMatches.label("accept_herald"),Items.NETHERITE_SWORD,b->enter(com.mdk.cosmetic.progression.ArenaMode.HERALD)));
            addRenderableWidget(new Seal(x+12,row+22,w-24,ArenaMatches.label("back"),Items.BOOK,b->{challenge=false;rebuildWidgets();}));
            return;
        }
        for(var mode:com.mdk.cosmetic.progression.ArenaMode.values()){
            int seconds=offer.seconds().get(mode.ordinal());
            var name=ArenaMatches.label("mode."+mode.key);
            if(seconds>0)name=name.copy().append(" \u00b7 ").append(ArenaMatches.label("timer",(seconds+59)/60));
            var icon=switch(mode){case MASK->Items.CARVED_PUMPKIN;case COMPANY->Items.SHIELD;case MELEE->Items.IRON_SWORD;case HERALD->Items.NETHERITE_SWORD;};
            var button=new Seal(x+12,row,w-24,name,icon,b->{if(mode==com.mdk.cosmetic.progression.ArenaMode.HERALD){challenge=true;rebuildWidgets();}else enter(mode);});
            button.active=!offer.busy() && seconds==0;
            button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(ArenaMatches.label(offer.busy()?"busy":"details."+mode.key)));
            addRenderableWidget(button);row+=22;
        }
        addRenderableWidget(new Seal(x+12,row,w-24,ArenaMatches.label("leave"),Items.ENDER_EYE,b->onClose()));
    }
    private final class Seal extends Button {
        private final ItemStack icon;
        Seal(int x,int y,int w,Component name,Item item,OnPress press){super(x,y,w,20,name,press,DEFAULT_NARRATION);icon=new ItemStack(item);}
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial) {
            theme.button(g,getX(),getY(),getWidth(),height,isHoveredOrFocused()&&active,isHoveredOrFocused(),0);
            g.item(icon,getX()+5,getY()+2);
            g.centeredText(font,getMessage(),getX()+getWidth()/2,getY()+6,active?0xfff4e9e3:0xffbb989c);
        }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {
        g.fill(0,0,width,height,0x88080711);theme.background(g,x,y,w,h,(minecraft.player.tickCount+partial)/20.);
        g.text(font,title,x+15,y+12,theme.accent());g.fill(x+13,y+26,x+w-13,y+27,0xff6d576e);
        int row=y+35;for(var line:lines){g.text(font,line,x+15,row,0xffe8e2ef,false);row+=font.lineHeight;}
        super.extractRenderState(g,mx,my,partial);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial){}
    @Override public boolean isPauseScreen(){return false;}
}
