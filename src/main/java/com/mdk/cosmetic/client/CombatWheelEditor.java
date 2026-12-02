package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorCombatWheel;
import com.mdk.cosmetic.CollectorCombatWheel.Choice;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class CombatWheelEditor extends Screen {
    private static final int PAGE_SIZE=6;
    private final RuneButton[] slots=new RuneButton[CollectorCombatWheel.SLOTS];
    private final RuneButton[] choices=new RuneButton[Choice.values().length];
    private int selected,left,top,column,row,page;
    private RuneButton previous,next;
    CombatWheelEditor(){super(CollectorCombatWheel.label("edit"));}
    @Override protected void init(){
        int panelWidth=Math.min(474,width-18);
        left=(width-panelWidth)/2+6;column=(panelWidth-20)/2;row=Math.clamp((height-64)/8,12,24);
        top=(height-row*8+23)/2;
        for(int i=0;i<slots.length;i++){
            int slot=i;
            slots[i]=addRenderableWidget(new RuneButton(left,top+i*row,column,Component.empty(),i,null,b->{selected=slot;refresh();}));
        }
        int right=left+column+8;
        for(var choice:Choice.values()){
            int i=choice.ordinal();
            var title=choice==Choice.EMPTY?CollectorCombatWheel.label("clear"):choice.title();
            choices[i]=addRenderableWidget(new RuneButton(right,top+(i%PAGE_SIZE)*row,column,title,-1,choice,b->
                    CollectorStyleClient.send(CollectorCombatWheel.ASSIGN,CollectorCombatWheel.encode(selected,choice))));
        }
        previous=addRenderableWidget(new RuneButton(right,top+6*row,column/3,Component.literal("◀"),-1,null,b->{page--;refresh();}));
        next=addRenderableWidget(new RuneButton(right+column*2/3,top+6*row,column-column*2/3,Component.literal("▶"),-1,null,b->{page++;refresh();}));
        addRenderableWidget(new RuneButton(right,top+7*row,column,net.minecraft.network.chat.CommonComponents.GUI_DONE,-1,null,b->onClose()));
        refresh();
    }
    @Override public void tick(){refresh();}
    private void refresh(){
        for(int i=0;i<slots.length;i++){
            var choice=CollectorStyleClient.favorite(i);
            if(choice!=slots[i].shown){
                slots[i].shown=choice;
                slots[i].setMessage(Component.literal((i+1)+"  ").append(choice.title()));
                slots[i].setTooltip(Tooltip.create(choice.title()));
            }
        }
        previous.active=page>0;next.active=(page+1)*PAGE_SIZE<choices.length;
        for(var choice:Choice.values()){
            var button=choices[choice.ordinal()];
            button.visible=choice.ordinal()/PAGE_SIZE==page;
            button.active=button.visible&&(choice==Choice.EMPTY||choice.rank(minecraft.player)>0);
        }
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial){
        int x=left-6,y=top-31,w=column*2+20,h=row*8+36;
        g.fillGradient(0,0,width,height,0xB50D0B13,0xE00C0B12);
        g.fillGradient(x,y,x+w,y+h,0xFF211D24,0xFF16151A);
        EquipmentResonanceTheme.frame(g,x,y,w,h,CombatWheelArt.EDGE);
        g.fill(x+3,y,x+26,y+1,CombatWheelArt.COPPER);g.fill(x+w-26,y,x+w-3,y+1,CombatWheelArt.COPPER);
        g.fill(x+5,y+16,x+w-5,y+17,0xFF46363D);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        super.extractRenderState(g,mx,my,partial);
        g.centeredText(font,title,width/2,top-26,CombatWheelArt.TEXT);
        g.text(font,CollectorCombatWheel.label("slots"),left+2,top-11,CombatWheelArt.MUTED,false);
        g.text(font,CollectorCombatWheel.label("available"),left+column+10,top-11,CombatWheelArt.MUTED,false);
        g.centeredText(font,(page+1)+" / "+((choices.length+PAGE_SIZE-1)/PAGE_SIZE),left+column+8+column/2,top+6*row+row/2-5,CombatWheelArt.MUTED);
    }
    @Override public boolean isPauseScreen(){return false;}
    private final class RuneButton extends Button{
        final int slot;Choice shown;
        RuneButton(int x,int y,int w,Component title,int slot,Choice choice,OnPress press){
            super(x,y,w,row-2,title,press,DEFAULT_NARRATION);this.slot=slot;shown=choice;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
            int x=getX(),y=getY(),w=getWidth(),h=getHeight(),mid=y+h/2;
            boolean current=slot>=0&&selected==slot,hot=active&&isHoveredOrFocused();
            int border=current?CombatWheelArt.AMETHYST:hot?CombatWheelArt.COPPER:active?CombatWheelArt.EDGE:0xff383238;
            g.fillGradient(x,y,x+w,y+h,current?0xff47364f:hot?0xff363039:0xff28252b,current?0xff312736:0xff201d23);
            EquipmentResonanceTheme.frame(g,x,y,w,h,border);
            int at=x+4;
            if(slot>=0){g.text(font,Integer.toString(slot+1),at,mid-4,current?CombatWheelArt.AMETHYST:CombatWheelArt.MUTED,false);at+=10;}
            String name=getMessage().getString();
            if(shown!=null&&shown!=Choice.EMPTY){
                int size=Math.min(19,h-2);
                PedestalGlyphs.draw(g,shown.skill,at,mid-size/2,size);
                if(!active)g.fill(at,mid-size/2,at+size,mid-size/2+size,0x88212027);
                at+=size+3;name=shown.title().getString();
            }else if(slot>=0)name=CollectorCombatWheel.label("empty").getString();
            int space=x+w-at-4;
            CombatWheelArt.text(g,name,at+space/2,mid-4,space,active?CombatWheelArt.TEXT:0xffada3ad);
        }
    }
}
