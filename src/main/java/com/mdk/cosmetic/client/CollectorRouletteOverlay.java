package com.mdk.cosmetic.client;

import com.mdk.cosmetic.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Modal view of server-awarded prizes. Its animation never mutates inventory or chooses a reward. */
public final class CollectorRouletteOverlay {
    private static final int X=53,Y=33,W=500,H=242,PITCH=62,STOP=49;
    private final CollectorLinkMenu menu;
    private final RandomSource decorative=RandomSource.create();
    private final int[] strip=new int[58];
    private final float[] hover=new float[7];
    private boolean open,odds,pending;
    private int requestId,waitingId,lastAction,regular,boosted,oddsScroll,focused=-1,revealed;
    private long coins,startedAt,revealedAt,lastSoundAt;
    private int lastCell=-1,shown=-1;
    private List<CollectorRoulette.Prize> batch=List.of();
    private Component message=Component.empty();
    private int messageColor=0xFFCCB8E6;

    public CollectorRouletteOverlay(CollectorLinkMenu menu){this.menu=menu;}
    public boolean isOpen(){return open;}
    public int regular(){return regular;}
    public int boosted(){return boosted;}
    public int revealed(){return revealed;}
    public boolean animating(){return shown>=0&&revealed<batch.size();}
    public static void receive(CollectorRouletteStatePayload payload){
        var mc=Minecraft.getInstance();
        if(mc.gui.screen() instanceof CollectorLinkScreen screen&&screen.getMenu().containerId==payload.menuId())screen.roulette().accept(payload);
    }
    public void open(){open=true;odds=false;focused=-1;message=tr("loading");send(CollectorRoulette.QUERY);}
    public void close(){if(animating())skipAnimation();open=false;pending=false;sendWithoutWait(CollectorRoulette.CLOSE);}
    private void sendWithoutWait(int action){net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorRouletteActionPayload(menu.containerId,++requestId,action));}
    private void send(int action){
        if(pending)return;
        pending=true;lastAction=action;waitingId=++requestId;
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorRouletteActionPayload(menu.containerId,requestId,action));
    }
    private void accept(CollectorRouletteStatePayload state){
        if(!open)return;
        regular=state.regular();boosted=state.boosted();coins=state.coins();
        if(state.requestId()<0)return;
        if(state.requestId()!=waitingId)return;
        pending=false;
        if(state.status()!=CollectorRoulette.OK){
            message=tr(switch(state.status()){
                case CollectorRoulette.MEMORY_REQUIRED->"memory_required";
                case CollectorRoulette.NO_COINS->"no_coins";
                case CollectorRoulette.NO_SPINS->"no_spins";
                case CollectorRoulette.MEMORY_FULL->"memory_full";
                case CollectorRoulette.BUSY->"busy";
                case CollectorRoulette.CREDIT_LIMIT->"credit_limit";
                default->"invalid";
            });messageColor=0xFFFF96AA;return;
        }
        messageColor=0xFFBCEBD3;
        if(!state.prizes().isEmpty()){
            batch=state.prizes();revealed=0;shown=0;odds=false;begin(0);
        }else message=tr(lastAction==CollectorRoulette.BUY_ONE?"bought_one":lastAction==CollectorRoulette.BUY_TEN?"bought_ten":"ready");
    }
    private void begin(int index){
        shown=index;lastCell=-1;startedAt=Util.getMillis();revealedAt=0;
        var prize=batch.get(index);
        for(int i=0;i<strip.length;i++)strip[i]=CollectorRoulette.rollOffer(decorative,prize.boosted());
        strip[STOP]=prize.offer();
        message=tr("rolling",index+1,batch.size());messageColor=0xFFD5C0ED;
    }
    private long duration(){return shown<=0?4600L:1400L;}
    private double progress(){return Math.clamp((Util.getMillis()-startedAt)/(double)duration(),0,1);}
    private double offset(){double t=progress();return (STOP*PITCH+28-(W-36)/2.0)*(1-Math.pow(1-t,4));}
    public void tick(){
        if(!open||!animating())return;
        long now=Util.getMillis();
        if(revealedAt==0){
            int cell=(int)(offset()/PITCH);
            if(cell!=lastCell&&now-lastSoundAt>38){lastCell=cell;lastSoundAt=now;Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(),(float)(1.6-.7*progress()),.16F));}
            if(progress()>=1){
                revealed=shown+1;revealedAt=now;
                var prize=batch.get(shown);message=tr(prize.multiplier()==2?"won_double":"won",prize.stack().getHoverName(),prize.stack().getCount());
                messageColor=prize.multiplier()==2?0xFFFFD573:CollectorRoulette.color(prize.offer());
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(prize.multiplier()==2?SoundEvents.AMETHYST_BLOCK_CHIME:SoundEvents.PLAYER_LEVELUP,1.25F,.45F));
            }
        }else if(now-revealedAt>=550&&revealed<batch.size())begin(revealed);
    }
    private boolean enabled(int index){
        if(index>=4)return true;
        if(pending||animating()||!menu.isMemoryReady()||!menu.isActive())return false;
        return switch(index){case 0->coins>=1&&regular+boosted<CollectorRoulette.MAX_CREDITS;case 1->coins>=10&&regular+boosted<=CollectorRoulette.MAX_CREDITS-10;case 2->regular+boosted>=1;default->regular+boosted>=10;};
    }
    private int bx(int i){return X+16+i*119;}
    private static boolean inside(double x,double y,int a,int b,int w,int h){return x>=a&&x<a+w&&y>=b&&y<b+h;}
    private int hit(double x,double y){
        for(int i=0;i<4;i++)if(inside(x,y,bx(i),Y+196,111,28))return i;
        if(inside(x,y,X+W-27,Y+9,17,17))return 4;
        if(inside(x,y,X+W-102,Y+10,66,16))return 5;
        if(animating()&&inside(x,y,X+W-96,Y+177,80,13))return 6;
        return -1;
    }
    private void activate(int index){
        if(index<0)return;
        if(!enabled(index)){
            if(!pending&&!animating()){
                message=tr(!menu.isMemoryReady()?"memory_required":index<2?(coins<(index==0?1:10)?"no_coins":"credit_limit"):"no_spins");messageColor=0xFFFF96AA;
            }
            return;
        }
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK,1F));
        switch(index){
            case 0->send(CollectorRoulette.BUY_ONE);
            case 1->send(CollectorRoulette.BUY_TEN);
            case 2->{odds=false;send(CollectorRoulette.SPIN_ONE);}
            case 3->{odds=false;send(CollectorRoulette.SPIN_TEN);}
            case 4->close();
            case 5->{odds=!odds;oddsScroll=0;}
            case 6->skipAnimation();
            default->{}
        }
    }
    private void skipAnimation(){if(batch.isEmpty())return;begin(batch.size()-1);startedAt=Util.getMillis()-duration();revealed=batch.size();revealedAt=Util.getMillis();message=tr("stored_all",batch.size());messageColor=0xFFBCEBD3;}
    public boolean mouseClicked(double x,double y,int button){if(button==0){focused=hit(x,y);activate(focused);}return true;}
    public boolean mouseScrolled(double amount){if(odds)oddsScroll=Math.clamp(oddsScroll-(int)Math.signum(amount)*2,0,Math.max(0,CollectorRoulette.prizeCount()-10));return true;}
    public boolean keyPressed(int key,int modifiers){
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE){close();return true;}
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_TAB){for(int n=0;n<7;n++){focused=Math.floorMod(focused+((modifiers&com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT)!=0?-1:1),7);if(enabled(focused)&&(focused!=6||animating()))break;}return true;}
        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN||key==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER||key==com.mojang.blaze3d.platform.InputConstants.KEY_SPACE){if(key==com.mojang.blaze3d.platform.InputConstants.KEY_SPACE&&animating())activate(6);else activate(focused);}
        return true;
    }
    private static Component tr(String key,Object... args){return Component.translatable("roulette.mdkcosmetic."+key,args);}
    private static int alpha(int color,int alpha){return color&0xFFFFFF|Math.clamp(alpha,0,255)<<24;}
    private static void border(GuiGraphicsExtractor g,int x,int y,int w,int h,int c){g.fill(x,y,x+w,y+1,c);g.fill(x,y+h-1,x+w,y+h,c);g.fill(x,y,x+1,y+h,c);g.fill(x+w-1,y,x+w,y+h,c);}
    private static void text(GuiGraphicsExtractor g,Font f,Component text,int x,int y,int max,int color){g.text(f,f.plainSubstrByWidth(text.getString(),max),x,y,color,false);}
    private void clip(GuiGraphicsExtractor g,int left,int top,float scale,int x,int y,int w,int h){int a=Math.round((left+x)*scale),b=Math.round((top+y)*scale);g.enableScissor(a,b,Math.max(a+1,Math.round((left+x+w)*scale)),Math.max(b+1,Math.round((top+y+h)*scale)));}
    public void render(GuiGraphicsExtractor g,int left,int top,float scale,int mouseX,int mouseY){
        Font f=Minecraft.getInstance().font;
        g.pose().pushMatrix();g.nextStratum(); g.pose().translate(left, top);
        for(int i=8;i>0;i--)border(g,X-i,Y-i,W+2*i,H+2*i,alpha(0x9F65DA,(9-i)*3));
        g.fillGradient(X,Y,X+W,Y+H,0xFF241B36,0xFF110D1D);border(g,X,Y,W,H,0xFF8C64B4);border(g,X+2,Y+2,W-4,H-4,0xFF3E2C54);
        g.fillGradient(X+2,Y+2,X+W-2,Y+35,0xFF47315B,0xFF251A36);
        long now=Util.getMillis();
        for(int i=0;i<14;i++){int px=X+6+(i*71)%488,py=Y+5+(int)((i*31+now/85)%225);int a=35+(int)(30*Math.sin(now/650.0+i));g.fill(px,py,px+1,py+2,alpha(0xC19BEA,a));}
        g.item(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get()),X+13,Y+10);
        g.text(f,tr("title"),X+36,Y+9,0xFFF1DFFF,false);g.text(f,tr("subtitle"),X+36,Y+23,0xFFB6A1CE,false);
        int hit=hit(mouseX-left,mouseY-top);
        for(int i=0;i<hover.length;i++)hover[i]+=(hit==i?1-hover[i]:-hover[i])*.22F;
        small(g,f,X+W-102,Y+10,66,16,tr("odds"),hit==5||odds||focused==5);
        small(g,f,X+W-27,Y+9,17,17,Component.literal("×"),hit==4||focused==4);
        if(odds)renderOdds(g,f,left,top,scale);else renderReel(g,f,left,top,scale);
        if(!odds){
            text(g,f,pending?tr("waiting"):message,X+16,Y+116,W-32,messageColor);
            renderHistory(g,f,left,top,scale,mouseX-left,mouseY-top);
        }
        g.text(f,tr("credits",regular+boosted),X+16,Y+178,0xFFF2DDFB,false);
        if(boosted>0)g.text(f,tr("bonus_count",boosted),X+132,Y+178,0xFFC59AF3,false);
        if(animating())text(g,f,tr("skip"),X+W-94,Y+178,80,hit==6?0xFFFFFFFF:0xFFB6A1CE);
        else text(g,f,tr("coins",compact(coins)),X+W-182,Y+178,166,0xFFE8C17B);
        for(int i=0;i<4;i++)button(g,f,i,hit==i||focused==i);
        g.centeredText(f,tr("footer"),X+W/2,Y+230,0xFFAD98C1);
        if(hit==0||hit==1){g.pose().pushMatrix();g.nextStratum();g.setTooltipForNextFrame(f,tr(hit==0?"buy_one_tip":"buy_ten_tip"),mouseX-left,mouseY-top);g.pose().popMatrix();}
        g.pose().popMatrix();
    }
    private static String compact(long n){return n>=1_000_000_000?n/1_000_000_000+"G":n>=1_000_000?n/1_000_000+"M":n>=1000?n/1000+"k":Long.toString(n);}
    private void small(GuiGraphicsExtractor g,Font f,int x,int y,int w,int h,Component label,boolean hover){g.fill(x,y,x+w,y+h,hover?0xFF654684:0xFF372743);border(g,x,y,w,h,hover?0xFFDEC4F8:0xFF715383);g.centeredText(f,label,x+w/2,y+(h-8)/2,0xFFEFDFFA);}
    private void button(GuiGraphicsExtractor g,Font f,int i,boolean over){
        int x=bx(i),y=Y+196;boolean enabled=enabled(i);int color=i<2?0xFF8062A4:0xFFAD76DB;
        g.fillGradient(x,y,x+111,y+28,enabled?(over?0xFF785392:0xFF513963):0xFF292333,enabled?0xFF30213F:0xFF211C2A);
        border(g,x,y,111,28,enabled?(over?0xFFF0CAFF:color):0xFF4D4059);
        if(enabled)g.fill(x+2,y+2,x+109,y+3,alpha(color,100+(int)(hover[i]*130)));
        g.centeredText(f,tr(switch(i){case 0->"buy_one";case 1->"buy_ten";case 2->"spin_one";default->"spin_ten";}),x+55,y+5,enabled?0xFFF8E7FF:0xFF897A98);
        g.centeredText(f,tr(i==0?"price_one":i==1?"price_ten":i==2?"single_hint":"ten_hint"),x+55,y+17,enabled?0xFFC7ABD9:0xFF6F627E);
    }
    private void renderReel(GuiGraphicsExtractor g,Font f,int left,int top,float scale){
        int x=X+18,y=Y+45,width=W-36;
        g.fill(x-2,y-2,x+width+2,y+68,0xFF0B0912);border(g,x-2,y-2,width+4,70,0xFF533C69);
        clip(g,left,top,scale,x,y,width,64);
        double move=shown<0?(Util.getMillis()%250_000)/110.0:offset();
        int first=(int)(move/PITCH)-1;
        for(int i=Math.max(0,first);i<=first+10;i++){
            int offer=shown<0?CollectorRoulette.offerAt(Math.floorMod(i*13+7,CollectorRoulette.prizeCount())):strip[Math.min(strip.length-1,i)];
            int cx=x+(int)Math.round(i*PITCH-move);boolean winner=shown>=0&&i==STOP&&revealed>shown;
            int c=CollectorRoulette.color(offer);
            g.fillGradient(cx,y,cx+56,y+64,alpha(c,winner?95:36),0xFF181222);border(g,cx,y,56,64,winner?c:0xFF4C3C5D);
            g.fill(cx+2,y+2,cx+54,y+4,c);
            clip(g,left,top,scale,Math.max(x,cx+10),y+11,Math.max(1,Math.min(x+width,cx+46)-Math.max(x,cx+10)),36);
            g.pose().pushMatrix();g.pose().translate(cx+12,y+12);g.pose().scale(2,2);g.item(CollectorOffers.preview(offer),0,0);g.pose().popMatrix();g.disableScissor();
            int quantity=CollectorOffers.prizes(offer,1).getFirst().getCount();
            boolean doubled=winner&&batch.get(shown).multiplier()==2;
            if(doubled)quantity*=2;
            g.centeredText(f,Component.literal("×"+quantity),cx+28,y+50,doubled?0xFFFFCE72:0xFFD7C6E8);
        }
        g.disableScissor();
        int center=x+width/2;
        g.fillGradient(center-1,y,center+1,y+64,0xA0FFD390,0x20FFD390);
        for(int n=0;n<6;n++){g.fill(center-5+n,y-6+n,center+6-n,y-5+n,0xFFFFD998);g.fill(center-n,y+64+n,center+n+1,y+65+n,0xFFFFD998);}
        if(shown>=0&&revealed>shown){
            float pulse=(float)(.5+.5*Math.sin((Util.getMillis()-revealedAt)/110.0));int color=CollectorRoulette.color(batch.get(shown).offer());
            for(int i=3;i>=0;i--)border(g,center-30-i,y-2-i,60+2*i,68+2*i,alpha(color,i==0?150+(int)(pulse*105):35));
            double t=Math.clamp((Util.getMillis()-revealedAt)/900.0,0,1);
            if(t<1)for(int i=0;i<12;i++){double angle=i*Math.PI/6;int px=center+(int)(Math.cos(angle)*(15+t*62)),py=y+31+(int)(Math.sin(angle)*(8+t*37));g.fill(px,py,px+2,py+2,alpha(color,(int)((1-t)*230)));}
        }
    }
    private void renderHistory(GuiGraphicsExtractor g,Font f,int left,int top,float scale,int mouseX,int mouseY){
        if(batch.isEmpty()){g.centeredText(f,tr("empty_history"),X+W/2,Y+146,0xFF8D799F);return;}
        for(int i=0;i<batch.size();i++){
            int x=X+16+i%5*95,y=Y+131+i/5*21;
            boolean known=i<revealed;var prize=batch.get(i);int color=known?CollectorRoulette.color(prize.offer()):0xFF4E405E;
            g.fill(x,y,x+88,y+19,known?alpha(color,37):0xFF211A2C);border(g,x,y,88,19,color);
            if(known){
                clip(g,left,top,scale,x+2,y+1,16,16);g.item(prize.stack(),x+2,y+1);g.disableScissor();
                g.text(f,"×"+prize.stack().getCount(),x+22,y+6,0xFFF0E4F9,false);
                if(prize.multiplier()==2)g.text(f,"×2",x+66,y+6,0xFFFFCE72,false);
                if(inside(mouseX,mouseY,x,y,88,19)){g.pose().pushMatrix();g.nextStratum();g.setTooltipForNextFrame(f,prize.stack().getHoverName(),mouseX,mouseY);g.pose().popMatrix();}
            }else g.centeredText(f,Component.literal("?"),x+44,y+6,0xFF8B769F);
        }
    }
    private void renderOdds(GuiGraphicsExtractor g,Font f,int left,int top,float scale){
        g.text(f,tr("prize"),X+17,Y+39,0xFFB8A0CE,false);g.text(f,tr("ordinary"),X+318,Y+39,0xFFB8A0CE,false);g.text(f,tr("pack"),X+397,Y+39,0xFFD7B6F7,false);
        clip(g,left,top,scale,X+15,Y+50,W-31,122);
        for(int row=0;row<10&&row+oddsScroll<CollectorRoulette.prizeCount();row++){
            int offer=CollectorRoulette.offerAt(row+oddsScroll),y=Y+51+row*12;
            if(row%2==0)g.fill(X+15,y-1,X+W-23,y+11,0x443E2D50);
            g.fill(X+17,y+1,X+19,y+9,CollectorRoulette.color(offer));
            text(g,f,CollectorOffers.preview(offer).getHoverName(),X+24,y+1,276,0xFFDDCEE9);
            g.text(f,percent(CollectorRoulette.chance(offer,false)),X+325,y+1,0xFFD7C4E5,false);
            g.text(f,percent(CollectorRoulette.chance(offer,true)),X+411,y+1,0xFFE4C4FE,false);
        }
        g.disableScissor();
        int max=Math.max(1,CollectorRoulette.prizeCount()-10);g.fill(X+W-17,Y+51,X+W-13,Y+171,0xFF1B1425);g.fill(X+W-17,Y+51+92*oddsScroll/max,X+W-13,Y+79+92*oddsScroll/max,0xFFA67ACE);
    }
    private static String percent(double p){return String.format(Locale.ROOT,p<.1?"%.5f%%":"%.2f%%",p);}
}
