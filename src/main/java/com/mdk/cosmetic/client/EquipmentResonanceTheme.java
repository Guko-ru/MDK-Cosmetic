package com.mdk.cosmetic.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;




/** Shared by equipment, backpacks and memory. One occupied armor slot is one color vote. */

public final class EquipmentResonanceTheme {

    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};

    private final ItemStack[] previous={ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY};

    private final int[] nameColors={0,0,0,0};

    private int[] colors={0x86AFC4},weights={1};

    private int total=1;

    private String language="";

    private final boolean honorArmorDye;

    private boolean armored;

    public EquipmentResonanceTheme(){this(false);}

    EquipmentResonanceTheme(boolean honorArmorDye){this.honorArmorDye=honorArmorDye;}

    public void update(LivingEntity wearer){

        if(wearer==null)return;

        var mc=Minecraft.getInstance();boolean changed=false,locale=!language.equals(mc.options.languageCode);language=mc.options.languageCode;

        for(int i=0;i<4;i++){

            // A hidden armor layer is still equipped. Its color remains visible on held shards.

            var stack=honorArmorDye && wearer instanceof net.minecraft.world.entity.player.Player player

                    ? player.getInventory().armor.get(SLOTS[i].getIndex()) : wearer.getItemBySlot(SLOTS[i]);

            if(locale||!ItemStack.isSameItemSameComponents(previous[i],stack)){

                previous[i]=stack.copy();nameColors[i]=stack.isEmpty()?0:slotColor(stack);changed=true;

            }

        }

        if(!changed)return;

        Map<Integer,Integer> votes=new HashMap<>();

        for(int i=0;i<4;i++)if(!previous[i].isEmpty())votes.merge(nameColors[i],1,Integer::sum);

        armored=!votes.isEmpty();

        if(!armored)votes.put(0x86AFC4,1);

        var sorted=new ArrayList<>(votes.entrySet());sorted.sort(Comparator.<Map.Entry<Integer,Integer>>comparingInt(Map.Entry::getValue).reversed().thenComparingInt(Map.Entry::getKey));

        colors=new int[sorted.size()];weights=new int[sorted.size()];total=0;

        for(int i=0;i<colors.length;i++){colors[i]=sorted.get(i).getKey();weights[i]=sorted.get(i).getValue();total+=weights[i];}

    }

    private int slotColor(ItemStack stack){

        if(honorArmorDye){

            var dye=stack.get(net.minecraft.core.component.DataComponents.DYED_COLOR);

            if(dye!=null)return dye.rgb()&0xffffff;

            var trim=stack.get(net.minecraft.core.component.DataComponents.TRIM);

            if(trim!=null){

                var accent=trim.material().value().description().getStyle().getColor();

                if(accent!=null)return accent.getValue();

            }

        }

        return displayNameColor(stack);

    }

    public static int displayNameColor(ItemStack stack){

        var mc=Minecraft.getInstance();var lines=stack.getTooltipLines(Item.TooltipContext.of(mc.level),mc.player,TooltipFlag.NORMAL);

        int[] result={-1};

        if(!lines.isEmpty())lines.getFirst().getVisualOrderText().accept((index,style,codepoint)->{

            if(!Character.isWhitespace(codepoint)&&style.getColor()!=null){result[0]=style.getColor().getValue();return false;}return true;

        });

        if(result[0]>=0)return result[0];

        var color=Style.EMPTY.applyFormat(stack.getRarity().color()).getColor();return color==null?0xFFFFFF:color.getValue();

    }

    public int dominantColor(){return colors[0];}

    boolean hasArmor(){return armored;}

    public double weight(int rgb){for(int i=0;i<colors.length;i++)if(colors[i]==(rgb&0xFFFFFF))return weights[i]/(double)total;return 0;}

    public int colorCount(){return colors.length;}

    public int accent(){return mix(0xFF000000|dominantColor(),0xFFFFFFFF,.32);}

    public static int mix(int a,int b,double amount){double t=Math.clamp(amount,0,1);int c=0;for(int shift=0;shift<=24;shift+=8)c|=((int)Math.round(((a>>>shift)&255)*(1-t)+((b>>>shift)&255)*t))<<shift;return c;}

    public int palette(double phase){

        if(colors.length==1)return 0xFF000000|colors[0];

        double position=(phase-Math.floor(phase))*total;

        for(int i=0;i<colors.length;i++){

            if(position<weights[i]||i==colors.length-1){

                double t=Math.clamp((position/weights[i]-.40)/.60,0,1);t=t*t*(3-2*t);

                return mix(0xFF000000|colors[i],0xFF000000|colors[(i+1)%colors.length],t);

            }

            position-=weights[i];

        }

        return accent();

    }

    /** Moving two-dimensional color bands. Weight changes their width, not their opacity. */

    public void background(GuiGraphics g,int x,int y,int w,int h,double time){

        g.fill(x+3,y+4,x+w+3,y+h+4,0x80000000);

        var out=((com.mdk.cosmetic.mixin.GuiGraphicsBuffers) g).mdk$buffers().getBuffer(net.minecraft.client.renderer.RenderType.gui());var matrix=g.pose().last().pose();

        // Four corner colors interpolate on the GPU, avoiding flat color tiles and excess draw calls.

        for(int yy=0;yy<h;yy+=24)for(int xx=0;xx<w;xx+=24){

            int right=Math.min(w,xx+24),bottom=Math.min(h,yy+24);

            out.addVertex(matrix,x+xx,y+yy,0).setColor(backgroundColor(xx/(double)w,yy/(double)h,time));

            out.addVertex(matrix,x+xx,y+bottom,0).setColor(backgroundColor(xx/(double)w,bottom/(double)h,time));

            out.addVertex(matrix,x+right,y+bottom,0).setColor(backgroundColor(right/(double)w,bottom/(double)h,time));

            out.addVertex(matrix,x+right,y+yy,0).setColor(backgroundColor(right/(double)w,yy/(double)h,time));

        }

        // Thin aurora threads stay behind the slots and text, with no moving hit targets.

        for(int strand=0;strand<3;strand++)for(int xx=0;xx<w-2;xx+=4){

            int yy=8+(int)((h-18)*(.5+.32*Math.sin(xx/(double)w*3.5+time*.16+strand*1.9)));

            int c=mix(0xFF080D15,palette(xx/(double)w*.5+strand*.23+time*.027),.28);

            g.fill(x+xx+1,y+yy,x+Math.min(w-1,xx+5),y+yy+1,c);

        }

        frame(g,x,y,w,h,mix(0xFF172530,accent(),.44));

        int trace=(int)(time*24)%Math.max(1,w-40);g.fill(x+12+trace,y,x+Math.min(w-1,32+trace),y+1,accent());

    }

    private int backgroundColor(double u,double v,double time){

        double phase=u*.60+v*.28+Math.sin(u*4+v*3+time*.21)*.12+time*.027;

        double light=.17+.09*(.5+.5*Math.sin(u*5-v*3+time*.32));return mix(0xFF080D15,palette(phase),light);

    }

    public void panel(GuiGraphics g,int x,int y,int w,int h){

        g.fillGradient(x,y,x+w,y+h,mix(0xB00B111A,accent(),.07),0xBA080D14);

        frame(g,x,y,w,h,mix(0xFF253443,accent(),.20));

        g.fill(x,y,x+Math.min(14,w),y+1,accent());g.fill(x+w-14,y+h-1,x+w,y+h,accent());

    }

    public void button(GuiGraphics g,int x,int y,int w,int h,boolean active,boolean hovered,double time){

        double light=active?.22:hovered?.17:.08;

        g.fillGradient(x,y,x+w,y+h,mix(0xFF14202D,accent(),light),mix(0xFF0D1521,accent(),light*.5));

        frame(g,x,y,w,h,mix(0xFF354656,accent(),active?.78:hovered?.58:.22));

        if(active){int n=Math.max(3,(int)((w-6)*(.55+.3*Math.sin(time*1.6))));g.fill(x+3,y+h-1,x+3+n,y+h,accent());}

    }

    public void slot(GuiGraphics g,int x,int y){

        g.fill(x-1,y-1,x+17,y+17,mix(0xFF354654,accent(),.25));g.fill(x,y,x+16,y+16,0xF5080D15);

        g.fill(x,y,x+16,y+1,0xFF17202C);

    }

    public int tint(int original){

        int r=(original>>>16)&255,b=original&255,green=(original>>>8)&255;

        // Preserve warning red, currency gold, and semantic white/gray text.

        if(r>green*1.30&&r>b*1.15||green>b*1.25||b<r*.66)return original;

        double l=(r*.2126+green*.7152+b*.0722)/255;

        int out=l>.55?mix(0xFFBAC9D8,accent(),.20):mix(0xFF080D16,accent(),Math.min(.45,l*.95));

        return (original&0xFF000000)|(out&0xFFFFFF);

    }

    public static void frame(GuiGraphics g,int x,int y,int w,int h,int c){g.fill(x,y,x+w,y+1,c);g.fill(x,y+h-1,x+w,y+h,c);g.fill(x,y,x+1,y+h,c);g.fill(x+w-1,y,x+w,y+h,c);}

    /** Monochrome slot silhouette denotes equipment without a tier control, rather than an enabled item. */

    public static void unsupportedIcon(GuiGraphics g,EquipmentSlot slot,int x,int y){

        int c=0xFF7D8793,light=0xFFACB2BA;

        switch(slot){

            case HEAD->{g.fill(x+2,y+3,x+14,y+11,c);g.fill(x+4,y+1,x+12,y+4,light);g.fill(x+5,y+7,x+11,y+12,0xFF28323E);}

            case CHEST->{g.fill(x+4,y+4,x+12,y+15,c);g.fill(x+1,y+2,x+15,y+8,light);g.fill(x+6,y+1,x+10,y+5,0xFF28323E);}

            case LEGS->{g.fill(x+3,y+2,x+13,y+6,light);g.fill(x+3,y+6,x+7,y+15,c);g.fill(x+9,y+6,x+13,y+15,c);}

            case FEET->{g.fill(x+3,y+3,x+7,y+13,c);g.fill(x+10,y+3,x+14,y+13,c);g.fill(x+1,y+11,x+7,y+15,light);g.fill(x+8,y+11,x+14,y+15,light);}

            default->{}

        }

    }

}

