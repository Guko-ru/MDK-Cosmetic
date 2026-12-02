package com.mdk.cosmetic.client;



import com.mdk.cosmetic.*;

import com.mdk.cosmetic.CollectorWeaponUpgrades.Branch;

import com.mdk.cosmetic.PedestalSkills.Skill;

import java.util.ArrayList;

import java.util.List;

import java.util.Locale;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import net.minecraft.network.chat.Component;

import net.minecraft.resources.Identifier;

import net.minecraft.world.entity.player.Inventory;

import net.minecraft.world.item.ItemStack;



public final class CollectorPedestalScreen extends AbstractContainerScreen<CollectorPedestalMenu> {

    private static final int W=584,H=324,ROOT_X=382,ROOT_Y=287;

    private static final Identifier CANOPY=Identifier.fromNamespaceAndPath("mdkcosmetic","textures/gui/pedestal/canopy.png");

    private static final int PAPER=0xfff5eadd,MUTED=0xffb1a7b4,COPPER=0xffb18a69,LOCK=0xfff09a94;

    private static final int[] COLOR={0xffd69977,0xff87b6a7,0xffbb9bcb,0xff8daacb};

    private final EquipmentResonanceTheme theme=new EquipmentResonanceTheme(true);

    private record Node(int id,int x,int y) {

        boolean stat(){return id<PedestalSkills.FIRST_BUTTON;}

        boolean calibrates(){return id==PedestalSkills.CALIBRATE_BUTTON;}

        Skill skill(){return Skill.values()[id-PedestalSkills.FIRST_BUTTON];}

        Branch branch(){return Branch.values()[id];}

    }

    private List<Node> nodes=List.of();

    private net.minecraft.world.item.Item model;

    private int selected;

    private float scale;

    public CollectorPedestalScreen(CollectorPedestalMenu menu, Inventory inv, Component name) {

        super(menu,inv,name, W, H);

    }

    @Override protected void init() {

        super.init();

        scale=Math.min(1.0f, Math.min((width-6f)/W,(height-6f)/H));

        leftPos=Math.round((width/scale-W)/2);topPos=Math.round((height/scale-H)/2);

    }

    private ItemStack gear(){return menu.weapon();}

    private static Component tr(String key,Object...args){return Component.translatable("pedestal.mdkcosmetic."+key,args);}

    private void rebuild(){

        var item=gear().getItem();

        if(model==item)return;

        model=item;

        var ids=new ArrayList<Integer>();

        if(CollectorWeaponUpgrades.accepts(gear()))for(var b:Branch.values())ids.add(b.ordinal());

        for(var s:PedestalSkills.branches(gear()))ids.add(PedestalSkills.FIRST_BUTTON+s.ordinal());

        if(PedestalSkills.isTool(gear()))ids.add(PedestalSkills.CALIBRATE_BUTTON);

        var next=new ArrayList<Node>();

        int rows=(ids.size()+4)/5, index=0;

        for(int row=0;row<rows;row++) {

            int count=(ids.size()-index+rows-row-1)/(rows-row);

            int spread=count<=3?82:69;

            for(int col=0;col<count;col++) {

                int x=ROOT_X+(2*col-count+1)*spread/2;

                int y=rows==1?147:rows==2?100+row*100:63+row*181/(rows-1);

                next.add(new Node(ids.get(index++),x,y));

            }

        }

        nodes=List.copyOf(next);selected=0;

    }

    private int current(Node n){

        return n.calibrates()?PedestalSkills.tier(gear()):n.stat()?CollectorWeaponUpgrades.level(gear(),n.branch()):PedestalSkills.level(gear(),n.skill());

    }

    private int require(Node n){

        if(n.calibrates())return 1;

        int next=(int)Math.min(Integer.MAX_VALUE,1L+current(n));

        return n.stat()?RunicProgression.required(next):PedestalSkills.requiredTier(next,n.skill());

    }

    private boolean blocked(Node n){

        return n.calibrates()?current(n)>=4:current(n)==Integer.MAX_VALUE||PedestalSkills.tier(gear())<require(n);

    }

    private Component name(Node n,boolean abbreviated){

        if(n.calibrates())return tr("calibrate");

        if(n.stat())return Component.translatable(n.branch().key());

        return abbreviated?Component.translatable("skill.mdkcosmetic."+n.skill().key()+".short"):n.skill().title();

    }

    private void glyph(GuiGraphicsExtractor g,Node n,int x,int y,int size){

        if(n.calibrates())PedestalGlyphs.draw(g,16,x,y,size);

        else if(n.stat())PedestalGlyphs.draw(g,9+n.id(),x,y,size);

        else PedestalGlyphs.draw(g,n.skill(),x,y,size);

    }

    private List<ItemStack> costs(Node n){

        if(n.calibrates())return PedestalSkills.calibrationPrice(gear());

        return n.stat()?CollectorWeaponUpgrades.costs(gear(),n.branch()):PedestalSkills.price(gear(),n.skill());

    }

    private Component value(Node n,int level){

        if(n.stat())return n.branch().effect()?tr("proc",Math.min(100,level),String.format(Locale.ROOT,"%.1f",level*.1)):tr("stat",level);

        String key="skill.mdkcosmetic."+n.skill().key()+".value";

        return switch(n.skill()){

            case ECHO -> Component.translatable(key,SwordSkillValues.echoCount(level),SwordSkillValues.echoPercent(level),SwordSkillValues.echoHealth(level),SwordSkillValues.echoTicks(level)/20f);

            case PUSH -> Component.translatable(key,String.format(Locale.ROOT,"%.1f",SwordSkillValues.pushDistance(level)),SwordSkillValues.pushWaves(level));

            case STORM -> Component.translatable(key,SwordSkillValues.stormTicks(level)/20f,SwordSkillValues.stormDamage(level));

            case WAVE_RADIUS -> Component.translatable(key,String.format(Locale.ROOT,"%.2f",SwordSkillValues.radius(level)));

            case WAVE_REACH -> Component.translatable(key,String.format(Locale.ROOT,"%.2f",SwordSkillValues.reach(level)));

            case WAVE_COUNT -> Component.translatable(key,SwordSkillValues.waves(level),SwordSkillValues.extraWaveChance(level));

            case EXCAVATION -> Component.translatable(key,MultitoolExcavation.maxSize(level),MultitoolExcavation.maxSize(level));

            case GEO_SCAN -> Component.translatable(key,MultitoolGeology.radius(level),level>=50?24:1);

            case DRILL_SPEED -> Component.translatable(key,level>=100?"3":level>=50?"2":level>=25?"1.5":"1.25");

            case FEAR -> Component.translatable(key,CollectorArmorFear.fearRadius(level),CollectorArmorFear.fearTicks(level)/20f);

            case TAUNT -> Component.translatable(key,CollectorArmorFear.tauntRadius(level),CollectorArmorFear.tauntTicks(level)/20f);

            default -> PedestalCombatPowers.preview(n.skill(),level);

        };

    }

    private void wire(GuiGraphicsExtractor g,int x,int y,int xx,int yy,int color) {

        int steps=Math.max(Math.abs(xx-x),Math.abs(yy-y));if(steps==0)return;

        for(int i=0;i<=steps;i++) {

            int px=x+(xx-x)*i/steps,py=y+(yy-y)*i/steps;g.fill(px,py,px+1,py+1,color);

        }

    }

    private void socket(GuiGraphicsExtractor g,int x,int y,int r,int color){

        int c=Math.max(2,r/3);

        g.fill(x-r,y-r+c,x+r+1,y+r-c+1,color);

        for(int i=0;i<c;i++) {

            int half=r-c+i;g.fill(x-half,y-r+i,x+half+1,y-r+i+1,color);

            g.fill(x-half,y+r-i,x+half+1,y+r-i+1,color);

        }

    }

    private void wrapped(GuiGraphicsExtractor g,Component text,int x,int y,int width,int maxLines,int color){

        var lines=font.split(text,width);

        for(int i=0;i<Math.min(lines.size(),maxLines);i++)g.text(font,lines.get(i),x,y+i*10,color,false);

    }

    private void details(GuiGraphicsExtractor g,int x,int y,int mx,int my){

        if(nodes.isEmpty()){wrapped(g,tr("insert"),x+20,y+67,149,6,MUTED);return;}

        var n=nodes.get(selected);int level=current(n),tier=PedestalSkills.tier(gear());

        socket(g,x+32,y+56,16,theme.accent());socket(g,x+32,y+56,15,0xff29222c);

        glyph(g,n,x+19,y+43,26);wrapped(g,name(n,false),x+55,y+45,118,2,PAPER);

        g.text(font,n.calibrates()?"T"+tier:tr("level",level).getString(),x+55,y+67,theme.accent(),false);

        var desc=n.calibrates()?tr("calibration_info"):n.stat()?tr(n.branch().effect()?"held_proc":"held_stat"):

                Component.translatable("skill.mdkcosmetic."+n.skill().key()+".tip");

        wrapped(g,desc,x+16,y+83,157,4,MUTED);

        if(n.calibrates()) {

            if(tier<4) g.text(font,tr("next_calibration",tier+1),x+16,y+130,PAPER,false);

        } else if(level<Integer.MAX_VALUE)wrapped(g,tr("next",value(n,level+1)),x+16,y+128,156,3,PAPER);

        var price=costs(n);

        int cx=x+16;

        for(var entry:price) {

            g.fakeItem(entry,cx,y+162);

            g.text(font,"×"+entry.getCount(),cx+17,y+166,

                    minecraft.player.getInventory().countItem(entry.getItem())>=entry.getCount()?0xffa8d5b5:LOCK,false);cx+=52;

        }

        boolean locked=blocked(n), funded=price.stream().allMatch(s->minecraft.player.getInventory().countItem(s.getItem())>=s.getCount());

        int bx=x+15,by=y+185;boolean over=mx>=bx&&mx<bx+158&&my>=by&&my<by+23;

        theme.button(g,bx,by,158,23,!locked&&funded,over,net.minecraft.util.Util.getMillis()/1000.0);

        var caption=locked?(n.calibrates()||level==Integer.MAX_VALUE?tr("complete"):tr("lock",require(n))):funded?tr("buy"):tr("missing");

        g.centeredText(font,caption,bx+79,by+8,locked?LOCK:funded?PAPER:MUTED);

    }

    private void renderMachineBackground(GuiGraphicsExtractor g,float partial,int mx,int my){

        rebuild();theme.update(minecraft.player);

        int x=leftPos,y=topPos,a=theme.accent();

        g.fillGradient(x,y,x+W,y+H,theme.tint(0xff24212b),theme.tint(0xff171620));

        EquipmentResonanceTheme.frame(g,x,y,W,H,COPPER);

        g.fill(x+8,y+25,x+W-8,y+26,0xff62515b);

        g.text(font,title,x+15,y+9,PAPER,false);

        if(!gear().isEmpty())g.text(font,gear().getHoverName(),x+200,y+9,a,false);

        theme.panel(g,x+8,y+31,172,183);

        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, CANOPY, x+186, y+31, 0, 0, 390, 283, 390, 283);

        EquipmentResonanceTheme.frame(g,x+186,y+31,390,283,0xff645257);

        theme.panel(g,x+8,y+218,172,97);g.text(font,Component.translatable("container.inventory"),x+16,y+224,MUTED,false);

        for(int i=1;i<menu.slots.size();i++){var slot=menu.slots.get(i);theme.slot(g,x+slot.x,y+slot.y);}

        int hovered=nodeAt(mx-x,my-y);

        for(int i=0;i<nodes.size();i++) {

            var n=nodes.get(i);int side=Integer.signum(n.x-ROOT_X),knee=n.y+21;

            wire(g,x+ROOT_X,y+knee+8,x+n.x-side*9,y+knee+8,0xff65545e);

            wire(g,x+n.x-side*9,y+knee+8,x+n.x,y+knee,0xff65545e);

            wire(g,x+n.x,y+knee,x+n.x,y+n.y,0xff65545e);

        }

        for(int i=0;i<nodes.size();i++){

            var n=nodes.get(i);int nx=x+n.x,ny=y+n.y;boolean focus=i==selected,locked=blocked(n);

            int color=focus?a:hovered==i?PAPER:locked?0xff716777:COLOR[i%COLOR.length];

            socket(g,nx,ny,focus?16:14,color);socket(g,nx,ny,focus?14:13,focus?theme.tint(0xff393142):0xff27252e);

            glyph(g,n,nx-11,ny-11,22);

            if(locked)g.fill(nx-9,ny-9,nx+10,ny+10,0x77323640);

            String badge=locked&&!n.calibrates()&&current(n)<Integer.MAX_VALUE?"T"+require(n):""+current(n);

            if(font.width(badge)>26)badge="99+";

            g.fill(nx+5,ny+6,nx+9+font.width(badge),ny+16,locked?0xff51343e:0xff473e4a);

            g.text(font,badge,nx+7,ny+7,locked?LOCK:PAPER,false);

            String caption=name(n,true).getString();if(font.width(caption)>65)caption=font.plainSubstrByWidth(caption,58)+"…";

            g.centeredText(font,caption,nx,ny+18,focus?PAPER:locked?MUTED:0xffded0c3);

        }

        socket(g,x+ROOT_X,y+ROOT_Y,19,COPPER);socket(g,x+ROOT_X,y+ROOT_Y,17,theme.tint(0xff302935));

        theme.slot(g,x+ROOT_X-8,y+ROOT_Y-8);

        details(g,x,y,mx,my);

    }

    private int nodeAt(double x,double y){

        for(int i=0;i<nodes.size();i++){var n=nodes.get(i);if(Math.abs(x-n.x)<=30&&y>=n.y-15&&y<=n.y+27)return i;}

        return -1;

    }

    @Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my){}

    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float p){}

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float p){

        extractTransparentBackground(g);g.pose().pushMatrix();g.pose().scale(scale, scale);

        int lx=(int)(mx/scale),ly=(int)(my/scale);

        renderMachineBackground(g,p,lx,ly);super.extractRenderState(g,lx,ly,p);g.pose().popMatrix();

        if(hoveredSlot!=null&&hoveredSlot.hasItem()&&menu.getCarried().isEmpty())g.setTooltipForNextFrame(font,hoveredSlot.getItem(),mx,my);

        if(!nodes.isEmpty()&&ly>=topPos+160&&ly<topPos+180){

            int pos=lx-leftPos-16,idx=pos/52;

            var cost=costs(nodes.get(selected));if(pos>=0&&pos%52<=40&&idx<cost.size())g.setTooltipForNextFrame(font,cost.get(idx),mx,my);

        }

    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble){
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button();

        double lx=x/scale,ly=y/scale;

        if(b==0){

            int i=nodeAt(lx-leftPos,ly-topPos);

            if(i>=0){selected=i;sound();return true;}

            if(!nodes.isEmpty()&&lx>=leftPos+15&&lx<leftPos+173&&ly>=topPos+185&&ly<topPos+208){

                var n=nodes.get(selected);

                if(!blocked(n)&&costs(n).stream().allMatch(c->minecraft.player.getInventory().countItem(c.getItem())>=c.getCount())){

                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId,n.id());sound();

                }

                return true;

            }

        }

        return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(lx, ly, mdkMouse.buttonInfo()), mdkDouble);

    }

    private void sound(){minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK,1));}

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse){
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button();return super.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()));}

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy){
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button();return super.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()), dx/scale, dy/scale);}

}

