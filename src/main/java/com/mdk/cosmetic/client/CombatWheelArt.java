package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorCombatWheel;
import com.mdk.cosmetic.PedestalSkills;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;




final class CombatWheelArt {

    static final int COPPER = 0xFFA67A5A, EDGE = 0xFF604940, AMETHYST = 0xFFDAB2FF;

    static final int INK = 0xFF15161D, TEXT = 0xFFF6F0E8, MUTED = 0xFFC1ACA1;

    record Passive(PedestalSkills.Skill skill, EquipmentSlot slot, int rank) {}

    private CombatWheelArt() {}



    static void draw(GuiGraphics g, int width, int height, int selected, List<Passive> passives) {

        var mc=Minecraft.getInstance();

        int outer=Math.min(123,Math.min(width/2-12,(height-54)/2));

        if (outer<38) return;

        int cx=width/2, cy=(height-16)/2, inner=(int)(outer*.68);

        g.fillGradient(0,0,width,height,0xA5090A10,0xD3111018);

        var slots=new CollectorCombatWheel.Choice[CollectorCombatWheel.SLOTS];

        var ranks=new int[slots.length];

        var cooldown=new int[slots.length];

        double sector=Math.PI/4;

        for (int i=0;i<slots.length;i++) {

            var choice=CollectorStyleClient.favorite(i);

            slots[i]=choice; ranks[i]=choice.rank(mc.player); cooldown[i]=CollectorStyleClient.cooldown(choice.ability);

            boolean empty=choice==CollectorCombatWheel.Choice.EMPTY, hot=i==selected, ready=ranks[i]>0&&cooldown[i]==0;

            var middle=i*sector-Math.PI/2;

            double start=middle-sector*.485,end=middle+sector*.485;

            int fill=hot?0xFF51385C:ready?0xFF2C2732:0xFF232127;

            int rim=hot?AMETHYST:ready?COPPER:EDGE;

            arc(g,cx,cy,inner,outer,start,end,rim);

            arc(g,cx,cy,inner+1.4,outer-1.5,start+.008,end-.008,fill);

            if (!empty) arc(g,cx,cy,outer-2,outer+1,middle-.048,middle+.048,hot?0xFFFFFFFF:ready?0xFFE3B893:0xFF80746C);

        }

        g.flush();

        for (int i=0;i<slots.length;i++) {

            double middle=i*sector-Math.PI/2, radius=(inner+outer)*.5;

            int x=(int)Math.round(cx+Math.cos(middle)*radius),y=(int)Math.round(cy+Math.sin(middle)*radius);

            var choice=slots[i];

            int size=Math.clamp(outer-inner-12,13,26);

            if(choice==CollectorCombatWheel.Choice.EMPTY) {

                g.drawCenteredString(mc.font,Integer.toString(i+1),x,y-4,i==selected?TEXT:MUTED);

            } else {

                PedestalGlyphs.draw(g,choice.skill,x-size/2,y-size/2-2,size);

                if(ranks[i]==0||cooldown[i]>0) g.fill(x-size/2,y-size/2-2,x-size/2+size,y-size/2+size-2,0x80201C25);

                String hand=CollectorCombatWheel.label("mark_"+choice.source.getName()).getString();

                text(g,hand,x,y+size/2-1,32,i==selected?TEXT:MUTED);

            }

        }

        text(g,CollectorCombatWheel.label("title").getString(),cx,Math.max(2,cy-outer-14),outer*2,TEXT);

        var choice=selected<0?CollectorCombatWheel.Choice.EMPTY:slots[selected];

        var key=CollectorEquipmentKeys.SWORD_WHEEL.getTranslatedKeyMessage();

        var hint=CollectorCombatWheel.label("edit_hint",key);

        int centerWidth=Math.max(54,inner*2-12);

        if(choice==CollectorCombatWheel.Choice.EMPTY) {

            var title=selected<0?CollectorHelpersOverlay.tr("wheel_move"):choice.title();

            text(g,title.getString(),cx,cy-8,centerWidth,AMETHYST);

        } else {

            text(g,CollectorCombatWheel.label(choice.source.getName()).getString(),cx,cy-20,centerWidth,COPPER);

            text(g,choice.skill.title().getString(),cx,cy-6,centerWidth,TEXT);

            hint=ranks[selected]==0?CollectorCombatWheel.label("unavailable")

                    :cooldown[selected]>0?CollectorCombatWheel.label("cooldown",(cooldown[selected]+19)/20):CollectorHelpersOverlay.tr("wheel_release");

        }

        text(g,hint.getString(),cx,cy+8,centerWidth,MUTED);

        if (!passives.isEmpty()) {

            int gap=Math.min(54,(width-8)/passives.size()), start=cx-passives.size()*gap/2;

            int y=Math.min(height-19,cy+outer+5);

            for (int i=0;i<passives.size();i++) {

                var p=passives.get(i); int x=start+i*gap;

                PedestalGlyphs.draw(g,p.skill,x+1,y,14);

                var mark=CollectorCombatWheel.label("mark_"+p.slot.getName()).getString();

                text(g,mark+" "+p.rank,x+(gap+14)/2,y+3,gap-17,MUTED);

            }

        }

    }



    private static void arc(GuiGraphics g,int cx,int cy,double inner,double outer,double start,double end,int color) {

        var buffer=((com.mdk.cosmetic.mixin.GuiGraphicsBuffers) g).mdk$buffers().getBuffer(RenderType.gui());

        var pose=g.pose().last().pose();

        double cos=Math.cos(start),sin=Math.sin(start);

        for (int i=1;i<=10;i++) {

            double next=start+(end-start)*i/10,c=Math.cos(next),s=Math.sin(next);

            buffer.addVertex(pose,(float)(cx+cos*inner),(float)(cy+sin*inner),0).setColor(color);

            buffer.addVertex(pose,(float)(cx+c*inner),(float)(cy+s*inner),0).setColor(color);

            buffer.addVertex(pose,(float)(cx+c*outer),(float)(cy+s*outer),0).setColor(color);

            buffer.addVertex(pose,(float)(cx+cos*outer),(float)(cy+sin*outer),0).setColor(color);

            cos=c; sin=s;

        }

    }

    static void text(GuiGraphics g,String label,int cx,int y,int width,int color) {

        var font=Minecraft.getInstance().font;

        float scale=Math.min(1f,width/(float)Math.max(1,font.width(label)));

        var pose=g.pose();

        pose.pushPose(); pose.translate(cx,y+(1-scale)*4,0); pose.scale(scale,scale,1);

        g.drawString(font,label,-font.width(label)/2,0,color,false);

        pose.popPose();

    }

}

