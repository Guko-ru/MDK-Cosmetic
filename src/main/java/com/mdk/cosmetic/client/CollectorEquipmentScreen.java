package com.mdk.cosmetic.client;

import com.mdk.cosmetic.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import org.joml.Quaternionf;
import org.joml.Vector3f;




/** A single scaled canvas: animated light and preview, stable native slot and control coordinates. */

public final class CollectorEquipmentScreen extends AbstractContainerScreen<CollectorEquipmentMenu> {

    private static final int W=CollectorEquipmentMenu.WIDTH,H=CollectorEquipmentMenu.HEIGHT;

    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};

    private final EquipmentResonanceTheme theme=new EquipmentResonanceTheme();

    private final CollectorStyleOverlay style = new CollectorStyleOverlay(theme);

    private final CollectorHelpersOverlay helpers = new CollectorHelpersOverlay(theme);

    private final CollectorAdminOverlay admin = new CollectorAdminOverlay(theme);

    void receiveAdminReading(com.mdk.cosmetic.CollectorAdmin.Reading reading) { admin.load(reading); }

    void receiveAdminCatalogue(CollectorAdmin.CatalogSnapshot packet) { admin.load(packet); }

    public static final int FEAR_Y=213;

    private final CollectorBackpackAppearance appearance=new CollectorBackpackAppearance();

    private static final int EFFECTS_TOP=148, EFFECTS_BOTTOM=290, EXTRA_OFFSET=152;

    private static final int TRACK_X=474, THUMB_HEIGHT=29;

    private int section,effectsScroll;

    private boolean draggingEffects;

    private final com.mdk.cosmetic.client.eyes.EyeEditorOverlay emotions=new com.mdk.cosmetic.client.eyes.EyeEditorOverlay();

    public com.mdk.cosmetic.client.eyes.EyeEditorOverlay emotions(){return emotions;}

    private final net.minecraft.client.gui.components.EditBox[] cinderCoordinates=new net.minecraft.client.gui.components.EditBox[3];

    private boolean draggingSpeed;

    private int dragControl;

    private float scale=1;

    private final float[] hover=new float[5];

    private long lastFrame;

    public CollectorEquipmentScreen(CollectorEquipmentMenu menu,Inventory inv,Component title){super(menu,inv,title, W, H);}

    private Component tr(String key,Object... args){return Component.translatable("screen.mdkcosmetic.armor_"+key,args);}

    @Override protected void init(){scale=Math.max(.25f,Math.min(1f,Math.min((width-12f)/W,(height-12f)/H)));super.init();if(CollectorHelpersClient.quickBuilder){CollectorHelpersClient.quickBuilder=false;helpers.openBuild();}if(CollectorHelpersClient.quickWorker>=0){int mode=CollectorHelpersClient.quickWorker;CollectorHelpersClient.quickWorker=-1;helpers.openWorker(mode);}leftPos=Math.round((width/scale-W)/2);topPos=Math.round((height/scale-H)/2);

        int[] coords={minecraft.player.getBlockX(),minecraft.player.getBlockY(),minecraft.player.getBlockZ()};

        for(int i=0;i<3;i++){String value=cinderCoordinates[i]==null?Integer.toString(coords[i]):cinderCoordinates[i].getValue();var f=new net.minecraft.client.gui.components.EditBox(font,leftPos+239+i*75,topPos+193,64,19,Component.literal("XYZ".substring(i,i+1)));f.setMaxLength(10);com.mdk.cosmetic.client.EditBoxFilter.install(f, v->v.matches("-?[0-9]*"));f.setValue(value);cinderCoordinates[i]=addRenderableWidget(f);}refreshCinderCoordinates();

    }

    private void refreshCinderCoordinates(){

        int y=193+EXTRA_OFFSET-effectsScroll;

        boolean show=section==0&&menu.count(4)==4&&y>=EFFECTS_TOP&&y+19<=EFFECTS_BOTTOM

                && !helpers.open&&!style.open()&&!emotions.open&&!appearance.open&&!admin.isOpen();

        for(var field:cinderCoordinates)if(field!=null){

            field.setY(topPos+y);field.setVisible(show);field.active=show;

            if(!show)field.setFocused(false);

        }

    }

    private boolean scrollEffects(){return section==0?menu.count(4)==4:tier()==4&&section!=2;}

    private int maxEffectsScroll(){return section==4?124:EXTRA_OFFSET;}

    private void setEffectsScroll(int value){

        effectsScroll=Math.clamp(value,0,maxEffectsScroll());

        refreshCinderCoordinates();

    }

    private int thumbY(){return EFFECTS_TOP+(EFFECTS_BOTTOM-EFFECTS_TOP-THUMB_HEIGHT)*effectsScroll/maxEffectsScroll();}

    private void dragEffectsTo(double y){

        int span=EFFECTS_BOTTOM-EFFECTS_TOP-THUMB_HEIGHT;

        setEffectsScroll((int)Math.round((y-EFFECTS_TOP-THUMB_HEIGHT/2.0)*maxEffectsScroll()/span));

    }



    @Override protected void containerTick(){super.containerTick();if(admin.isOpen()&&!menu.isAdmin())admin.close();refreshCinderCoordinates();}

    private int fearY(){return menu.count(4)>0?222:FEAR_Y;}

    public int selectedSection(){return section;}

    private int tier(){if(section>0)return menu.tier(SLOTS[section-1]);int best=1;for(int i=2;i<=4;i++)if(menu.count(i)>menu.count(best))best=i;return best;}

    private int accent(){return theme.accent();}

    public EquipmentResonanceTheme resonanceTheme(){return theme;}

    private void rect(GuiGraphicsExtractor g,int x,int y,int w,int h,int c){g.fill(leftPos+x,topPos+y,leftPos+x+w,topPos+y+h,c);}

    private void frame(GuiGraphicsExtractor g,int x,int y,int w,int h,int c){rect(g,x,y,w,1,c);rect(g,x,y+h-1,w,1,c);rect(g,x,y,1,h,c);rect(g,x+w-1,y,1,h,c);}

    private void panel(GuiGraphicsExtractor g,int x,int y,int w,int h){theme.panel(g,leftPos+x,topPos+y,w,h);}

    private void text(GuiGraphicsExtractor g,Component text,int x,int y,int color){g.text(font,text,leftPos+x,topPos+y,color,false);}

    private void small(GuiGraphicsExtractor g,Component text,int x,int y,int max,int color){g.text(font,font.plainSubstrByWidth(text.getString(),max),leftPos+x,topPos+y,color,false);}

    private void center(GuiGraphicsExtractor g,Component text,int x,int y,int color){g.centeredText(font,text,leftPos+x,topPos+y,color);}

    private void wrap(GuiGraphicsExtractor g,Component text,int x,int y,int max,int color){for(var line:font.split(text,max)){g.text(font,line,leftPos+x,topPos+y,color,false);y+=12;}}

    private boolean inside(double x,double y,int a,int b,int w,int h){return x>=a&&x<a+w&&y>=b&&y<b+h;}

    private boolean available(){return section==0?menu.count(1)==4||menu.fullArmor():menu.tier(SLOTS[section-1])>0;}

    private boolean active(){return switch(section){case 0->menu.count(1)==4||menu.fullArmor();case 1->menu.nightVision();case 2->menu.flight();case 3->menu.speed()>0;default->menu.noFall();};}

    private void slot(GuiGraphicsExtractor g,int x,int y){theme.slot(g,leftPos+x,topPos+y);}

    private void renderMachineBackground(GuiGraphicsExtractor g,float pt,int mx,int my){

        double now=net.minecraft.util.Util.getMillis()/1000.0;long ms=net.minecraft.util.Util.getMillis();float dt=lastFrame==0?.016f:Math.min(.05f,(ms-lastFrame)/1000f);lastFrame=ms;

        theme.update(minecraft==null?null:minecraft.player);

        int mouseX=mx-leftPos,mouseY=my-topPos;int a=accent();

        theme.background(g,leftPos,topPos,W,H,now);

        g.fillGradient(leftPos+1,topPos+1,leftPos+W-1,topPos+44,EquipmentResonanceTheme.mix(0xD00B1420,a,.13),0xD00B1420);

        rect(g,12,42,476,1,0xFF2F4C5B);rect(g,12,42,58,1,a);

        text(g,tr("title"),18,13,0xFFEAF7FF);small(g,tr("subtitle"),18,28,370,0xFF7F9BAA);

        small(g,tr("live"),398,19,80,a);rect(g,386,21,3,3,(Math.sin(now*2.4)>-.4)?a:0xFF335765);

        panel(g,12,50,192,142);panel(g,12,197,192,99);panel(g,214,50,274,246);

        // Orbital field around the native equipped player. Only decorative geometry moves.

        for(int ring=0;ring<2;ring++)for(int i=0;i<100;i++){

            double angle=i*Math.PI*2/100;int x=108+(int)(Math.cos(angle)*(48+ring*14));int y=150+(int)(Math.sin(angle)*(10+ring*4));

            rect(g,x,y,1,1,EquipmentResonanceTheme.mix(0xFF12202E,a,ring==0?.38:.20));

        }

        for(int i=0;i<14;i++){

            double t=now*(.23+i*.005)+i*2.399;int x=108+(int)(Math.cos(t)*(55+i%3*9));int y=142-(int)((now*10+i*13)%70);

            rect(g,x,y,1,2,theme.palette(now*.025+i/14.0));

        }

        text(g,tr("loadout"),23,61,0xFF9BB8C8);

        com.mdk.cosmetic.client.eyes.EyeEditorOverlay.drawEntry(g,leftPos+131,topPos+65,accent(),now);

        CollectorStyleOverlay.button(g, leftPos + 131, topPos + 88, 65, 19, CollectorStyleOverlay.tr("effects"), a, false);

        CollectorStyleOverlay.button(g, leftPos + 131, topPos + 111, 65, 19, CollectorStyleOverlay.tr("weapon"), a, false);

        CollectorStyleOverlay.button(g,leftPos+131,topPos+134,65,19,CollectorHelpersOverlay.tr("overview_entry"),a,false);

        if(emotions.savedNotice())small(g,emotions.savedLabel(),23,84,83,accent());

        if(minecraft!=null&&minecraft.player!=null){

            var p=minecraft.player;float body=p.yBodyRot,y=p.getYRot(),head=p.yHeadRot,old=p.yHeadRotO,x=p.getXRot();

            p.yBodyRot=180;p.setYRot(180);p.yHeadRot=180;p.yHeadRotO=180;p.setXRot(0);

            com.mdk.cosmetic.client.EquipmentPortrait.render(g,leftPos+66,topPos+62,leftPos+150,topPos+176,45,new Vector3f(0,p.getBbHeight()/2,0),new Quaternionf().rotateZ((float)Math.PI).rotateY(-.30f),new Quaternionf(),p);

            p.yBodyRot=body;p.setYRot(y);p.yHeadRot=head;p.yHeadRotO=old;p.setXRot(x);

        }

        slot(g,CollectorEquipmentMenu.BAG_X,CollectorEquipmentMenu.SPECIAL_Y);small(g,tr("bag"),49,175,68,0xFF829EAF);if(!menu.equipped().isEmpty())CollectorBackpackAppearance.gear(g,leftPos+122,topPos+170,accent());

        if(menu.fuelSlotVisible()){

            slot(g,CollectorEquipmentMenu.FUEL_X,CollectorEquipmentMenu.SPECIAL_Y);

            small(g,tr("fuel_slot"),150,164,48,0xFFC1A2DD);

            int fuelTier=tier();

            if(fuelTier>0&&menu.count(fuelTier)>0){

                int seconds=menu.fuelSeconds(fuelTier);

                center(g,Component.literal(String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60)),

                        174,189,seconds>0?0xFFC3AF80:0xFFE59D90);

            }

        }

        small(g,Component.translatable("container.inventory"),26,201,150,0xFF96AEBD);

        for(int i=0;i<36;i++)slot(g,26+i%9*18,i<27?212+i/9*18:270);

        for(int i=0;i<5;i++){

            int nx=226+i*49;boolean hot=inside(mouseX,mouseY,nx,60,40,35);hover[i]+=( (hot?1f:0f)-hover[i])*Math.min(1,dt*12);

            int v=19+(int)(hover[i]*13)+(section==i?10:0);rect(g,nx,60,40,35,0xFF000000|(v<<16)|((v+15)<<8)|(v+24));

            frame(g,nx,60,40,35,section==i?a:0xFF2B4555);

            if(i==0){

                for(int k=0;k<4;k++){int tx=nx+11+(k%2)*10,ty=69+(k/2)*9;rect(g,tx,ty,7,6,k<menu.count(tier())?a:0xFF385465);}

            }else{var slot=SLOTS[i-1];var stack=menu.armorStack(slot);int itemTier=menu.tier(slot);

                if(!stack.isEmpty()){

                    if(itemTier>0)g.item(stack,leftPos+nx+12,topPos+66);else EquipmentResonanceTheme.unsupportedIcon(g,slot,leftPos+nx+12,topPos+66);

                    small(g,Component.literal(itemTier>0?"T"+itemTier:"—"),nx+14,85,28,itemTier==0?0xFF8A929C:itemTier==1?0xFF75E5FA:itemTier==4?0xFFFF783D:itemTier==3?0xFFFFD27A:0xFFC69AFF);

                    if(itemTier==0)frame(g,nx,60,40,35,0xFF59616B);

                }else center(g,Component.literal("·"),nx+20,73,0xFF506578);

            }

            if(section==i){int pulse=(int)(12+10*Math.sin(now*2));rect(g,nx+20-pulse/2,97,pulse,1,a);}

        }

        rect(g,226,104,250,1,0xFF2A4353);

        if(scrollEffects()){

            g.enableScissor(Math.round((leftPos+226)*scale),Math.round((topPos+EFFECTS_TOP)*scale),

                    Math.round((leftPos+TRACK_X)*scale),Math.round((topPos+EFFECTS_BOTTOM)*scale));

            g.pose().pushMatrix();

            g.pose().translate(0,-effectsScroll);

            if(section==0)renderSetEffects(g,now);else renderT3Ability(g);

            g.pose().translate(0,EXTRA_OFFSET);

            renderCinderExtras(g);

            g.pose().popMatrix();

            g.disableScissor();

            rect(g,TRACK_X,EFFECTS_TOP,7,EFFECTS_BOTTOM-EFFECTS_TOP,0xFF273743);

            rect(g,TRACK_X+1,thumbY(),5,THUMB_HEIGHT,accent());

            if(section==0)renderSetHeader(g);else renderAbilityHeader(g);

        }else if(section==0)renderSet(g,now);else renderAbility(g,mouseX,mouseY,now);

        if(menu.isAdmin()) {

            int x=CollectorAdminOverlay.ENTRY_X,y=CollectorAdminOverlay.ENTRY_Y;

            int w=CollectorAdminOverlay.ENTRY_W,h=CollectorAdminOverlay.ENTRY_H;

            theme.button(g,leftPos+x,topPos+y,w,h,false,inside(mouseX,mouseY,x,y,w,h),now);

            center(g,CollectorAdminOverlay.tr("title"),x+w/2,y+3,0xFFEAF5FF);

        }

        refreshCinderCoordinates();

        // Slowly travelling corner lights do not alter the layout or hit rectangles.

        int trace=(int)(now*29)%462;rect(g,18+trace,0,20,1,a);rect(g,W-38-trace,H-1,20,1,a);

    }

    private void renderSet(GuiGraphicsExtractor g,double time){

        renderSetHeader(g);

        renderSetEffects(g,time);

    }

    private void renderSetHeader(GuiGraphicsExtractor g){

        text(g,tr("set"),228,116,0xFFEAF6FC);

        small(g,tr(menu.count(4)==4?"t4_name":menu.count(1)==4?"t1_name":menu.count(2)==4?"t2_name":menu.count(3)==4?"t3_name":"mixed"),228,132,245,accent());

        for(int t=2;t<=4;t++)if(menu.count(t)==4){

            int hearts=ShardGuardEffects.bonusHearts(t);

            heart(g,394,130,accent());

            small(g,tr("health_bonus_amount",hearts),407,132,68,accent());

        }

    }

    private void renderSetEffects(GuiGraphicsExtractor g,double time){

        if(menu.count(3)==4||menu.count(4)==4){

            small(g,tr("progress",menu.count(4)==4?4:3,4),229,148,240,accent());rect(g,229,159,244,2,accent());

            wrap(g,CollectorCombatWheel.label("armor_hint"),239,166,225,0xFFC3AFDF);

            if(menu.count(4)==4) small(g,tr("warp_below"),239,226,225,0xFF9AB6CA);

            small(g,chargeTime(tier()),239,269,225,0xFFC3AF80);return;

        }

        int[] counts=menu.count(4)>0?new int[]{menu.count(1),menu.count(2),menu.count(3),menu.count(4)}:new int[]{menu.count(1),menu.count(2),menu.count(3)};

        for(int i=0;i<counts.length;i++){

            int y=menu.count(4)>0?144+i*18:148+i*22;small(g,tr("progress",i+1,counts[i]),229,y,240,i==0?0xFF75E5FA:i==3?0xFFFF783D:i==2?0xFFFFD27A:0xFFC69AFF);

            rect(g,229,y+13,244,3,0xFF243544);rect(g,229,y+13,counts[i]*61,3,i==0?0xFF59BDD7:i==3?0xFFE65E27:i==2?0xFFD8AA53:0xFF9A6FCF);

        }

        if(menu.count(1)==4){

            for(int i=0;i<5;i++){int x=239+i*16,y=222+(int)Math.round(Math.sin(time*2.6-i*.45));heart(g,x,y,0xFF7DDFFA);}

            small(g,tr("health_bonus"),333,225,139,0xFFC3F1FF);wrap(g,tr("health_desc"),229,247,242,0xFF92ACBC);

        }else if(menu.fullArmor()){

            wrap(g,CollectorCombatWheel.label("armor_hint"),229,224,242,0xFFBCA6DC);

        }else wrap(g,tr("set_hint"),229,224,242,0xFF92ACBC);

    }

    private void heart(GuiGraphicsExtractor g,int x,int y,int color){rect(g,x+1,y,3,2,color);rect(g,x+5,y,3,2,color);rect(g,x,y+2,9,3,color);rect(g,x+1,y+5,7,1,color);rect(g,x+2,y+6,5,1,color);rect(g,x+3,y+7,3,1,color);rect(g,x+4,y+8,1,1,color);}

    private void toggle(GuiGraphicsExtractor g,Component label,boolean enabled,boolean on,boolean hot){

        int y=section==0?fearY():154;rect(g,238,y,226,25,enabled?(hot?0xFF284655:0xFF1C3342):0xFF17232C);frame(g,238,y,226,25,enabled?accent():0xFF334653);

        small(g,label,248,y+9,177,enabled?0xFFE3F5FD:0xFF617B8A);rect(g,438,y+8,16,8,on?accent():0xFF405562);rect(g,on?448:439,y+9,5,6,0xFF0A1720);

    }

    private void toggleAt(GuiGraphicsExtractor g,Component label,int y,boolean on){

        rect(g,238,y,226,23,0xFF1C3342);frame(g,238,y,226,23,accent());small(g,label,248,y+8,177,0xFFE3F5FD);

        rect(g,438,y+7,16,8,on?accent():0xFF405562);rect(g,on?448:439,y+8,5,6,0xFF0A1720);

    }

    private void slider(GuiGraphicsExtractor g,int y,int value,int max){

        int pos=(int)Math.round(value*200D/max);rect(g,244,y,200,5,0xFF2A4050);rect(g,244,y,pos,5,accent());

        for(int i=0;i<=max;i++)rect(g,244+(int)Math.round(i*200D/max),y+8,1,i==0||i==max?4:2,0xFF4F6C7C);

        rect(g,242+pos,y-3,5,11,0xFFDFF8FF);

    }

    private boolean validCinderDestination(){try{int x=Integer.parseInt(cinderCoordinates[0].getValue()),y=Integer.parseInt(cinderCoordinates[1].getValue()),z=Integer.parseInt(cinderCoordinates[2].getValue());return Math.abs((long)x)<=29999984&&Math.abs((long)z)<=29999984&&y>=minecraft.level.getMinY()&&y+minecraft.player.getBbHeight()<minecraft.level.getMaxY();}catch(Exception ex){return false;}}

    private void renderCinderExtras(GuiGraphicsExtractor g){

        switch(section){

            case 0->{small(g,chargeTime(4),239,156,225,accent());for(int i=0;i<3;i++)small(g,Component.literal("XYZ".substring(i,i+1)),239+i*75,179,64,0xFFA5BAC9);

                boolean charged=menu.fuelSeconds(4)>0,valid=charged&&validCinderDestination();rect(g,238,224,226,24,valid?0xFF562D1D:0xFF24303B);frame(g,238,224,226,24,valid?accent():0xFF465566);center(g,tr("t4_teleport_go"),351,232,valid?0xFFFFE2C7:0xFF7E8D9A);wrap(g,tr(!charged?"fuel_empty":valid?"t4_teleport_desc":"t4_teleport_bounds"),239,260,225,valid?0xFF97AEBE:0xFFFF987F);}

            case 1->{toggleAt(g,tr("t4_lava_vision"),154,menu.lavaVision());small(g,tr("t4_reach",String.format(java.util.Locale.ROOT,"%.1f",menu.reach()/10D)),239,195,225,accent());slider(g,220,menu.reach()-10,90);wrap(g,tr("t4_reach_desc"),239,251,225,0xFF98ADBD);}

            case 3->{toggleAt(g,tr("t4_fire_immunity"),154,menu.fireImmunity());toggleAt(g,tr("t4_swim"),186,menu.swimBoost());small(g,tr("t4_swim_speed",String.format(java.util.Locale.ROOT,"%.1f",1+menu.swimSpeed()/10D)),239,222,225,accent());slider(g,243,menu.swimSpeed(),40);small(g,Component.literal("×1.0"),244,264,70,0xFF819BAB);small(g,Component.literal("×5.0"),417,264,70,0xFF819BAB);}

            case 4->{toggleAt(g,tr("t4_lava_walk"),154,menu.lavaWalk());toggleAt(g,tr("t4_water_walk"),186,menu.cinderWaterWalk());wrap(g,tr("t4_lava_walk_desc"),239,219,225,0xFF9DB1C1);}

        }

    }

    private void renderT3Ability(GuiGraphicsExtractor g){

        switch(section){

            case 1->{toggleAt(g,tr("t3_night"),154,menu.nightVision());toggleAt(g,tr("t3_water"),186,menu.waterBreathing());toggleAt(g,tr("t3_food"),218,menu.autoFeed());wrap(g,tr("t3_food_desc"),239,253,224,0xFF92ACBC);}

            case 2->{toggleAt(g,tr("t3_flight"),154,menu.flight());toggleAt(g,tr("t3_ice"),186,menu.iceSpikes());small(g,tr("t3_flight_speed",String.format(java.util.Locale.ROOT,"%.1f",1+menu.flightSpeed()/10D)),239,222,225,accent());slider(g,243,menu.flightSpeed(),tier()==4?40:20);small(g,chargeTime(tier()),239,274,225,0xFFC3AF80);}

            case 3->{small(g,tr("t3_walk_speed",String.format(java.util.Locale.ROOT,"%.1f",1+menu.speed()/10D)),239,159,225,accent());slider(g,199,menu.speed(),tier()==4?40:20);small(g,Component.literal("×1.0"),244,220,70,0xFF7899AA);small(g,Component.literal(tier()==4?"×5.0":"×3.0"),417,220,70,0xFF7899AA);toggleAt(g,tr("t3_slow"),247,menu.ignoreSlow());}

            case 4->{toggleAt(g,tr("t3_fall"),154,menu.noFall());small(g,tr("t3_jump",menu.jump()),239,199,225,accent());slider(g,225,menu.jump()-1,7);small(g,Component.literal("1"),244,245,70,0xFF7899AA);small(g,Component.literal("8"),439,245,25,0xFF7899AA);wrap(g,tr("t3_jump_desc"),239,267,225,0xFF92ACBC);}

        }

    }

    private void renderAbilityHeader(GuiGraphicsExtractor g){

        int t=tier();small(g,tr("part_"+section),228,116,247,0xFFEAF6FC);

        small(g,tr(t==1?"t1_name":t==2?"t2_name":t==3?"t3_name":t==4?"t4_name":"missing"),228,132,247,t==0?0xFF617C8C:accent());

    }

    private void renderAbility(GuiGraphicsExtractor g,int mx,int my,double time){

        renderAbilityHeader(g);

        int t=tier();

        if(t==0){

            var item=menu.armorStack(SLOTS[section-1]);

            if(!item.isEmpty())small(g,item.getHoverName(),228,132,247,0xFF9AA3AF);

            wrap(g,tr(item.isEmpty()?"equip_hint":"no_tier_controls"),229,166,240,0xFF90AABA);return;

        }

        if(t>=3){renderT3Ability(g);return;}

        String ability="ability_"+t+"_"+section;

        if(section==3){

            text(g,tr(ability),238,159,0xFFE3F5FD);

            small(g,Component.literal(String.format(java.util.Locale.ROOT,"×%.2f",1+menu.speed()/(t==1?50d:10d))),400,159,65,accent());

            rect(g,244,199,200,5,0xFF2A4050);rect(g,244,199,menu.speed()*20,5,accent());

            for(int i=0;i<=10;i++)rect(g,244+i*20,208,1,i%5==0?4:2,0xFF4F6C7C);

            rect(g,242+menu.speed()*20,196,5,11,0xFFDFF8FF);

            small(g,Component.literal("×1.00"),244,220,70,0xFF7899AA);small(g,Component.literal(t==1?"×1.20":"×2.00"),411,220,70,0xFF7899AA);

            wrap(g,tr(ability+"_desc"),238,244,225,0xFF92ACBC);

        }else{

            toggle(g,tr(ability),true,active(),inside(mx,my,238,154,226,25));

            small(g,tr(active()?"on":"off"),239,191,210,active()?accent():0xFF7995A6);

            String description=t==1&&section==1?"t1_breath_powered_desc":t==2&&section==2?"t2_flight_powered_desc":ability+"_desc";

            wrap(g,tr(description),238,211,226,0xFF92ACBC);

            small(g,chargeTime(t),238,270,225,0xFFB9A0D6);

        }

    }

    @Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my){}

    private void press(int action){if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);}

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble){
        double mx = mdkMouse.x(), my = mdkMouse.y(); int button = mdkMouse.button();

        double vx=mx/scale,vy=my/scale,x=vx-leftPos,y=vy-topPos;

        if(admin.isOpen())return admin.click(x,y,button,menu.containerId);

        if(helpers.open)return helpers.click(x,y,button);

        if(emotions.open)return emotions.click(x,y,button,W,H);

        if(style.open())return style.click(x,y,button);

        if(appearance.click(x,y,W,H,menu.containerId,button))return true;

        if(button==0&&menu.isAdmin()&&inside(x,y,CollectorAdminOverlay.ENTRY_X,CollectorAdminOverlay.ENTRY_Y,

                CollectorAdminOverlay.ENTRY_W,CollectorAdminOverlay.ENTRY_H)){

            admin.open();

            refreshCinderCoordinates();

            return true;

        }

        if(button==0&&inside(x,y,131,134,65,19)){helpers.choose();return true;}

        if(button==0&&inside(x,y,131,65,65,19)){emotions.choose(minecraft.player);return true;}

        if(button==0&&inside(x,y,131,88,65,19)){style.show(false);return true;}

        if(button==0&&inside(x,y,131,111,65,19)){style.show(true);return true;}

        if(button==0){

            if(!menu.equipped().isEmpty()&&inside(x,y,122,170,18,18)){appearance.open=true;return true;}

            for(int i=0;i<5;i++)if(inside(x,y,226+i*49,60,40,35)){

                section=i;setEffectsScroll(0);draggingSpeed=false;dragControl=0;return true;

            }

            if(scrollEffects()&&inside(x,y,TRACK_X-1,EFFECTS_TOP,12,EFFECTS_BOTTOM-EFFECTS_TOP)){

                draggingEffects=true;dragEffectsTo(y);return true;

            }

            if(scrollEffects()&&x>=226&&x<474&&!inside(x,y,226,EFFECTS_TOP,248,EFFECTS_BOTTOM-EFFECTS_TOP))return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(vx, vy, mdkMouse.buttonInfo()), mdkDouble);

            if(scrollEffects()&&inside(x,y,226,EFFECTS_TOP,248,EFFECTS_BOTTOM-EFFECTS_TOP)){

                y+=effectsScroll;

                if(y>=EFFECTS_TOP+EXTRA_OFFSET){

                    if(clickCinderExtra(x,y-EXTRA_OFFSET))return true;

                    return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(vx, vy, mdkMouse.buttonInfo()), mdkDouble);

                }

            }

            if(section>0&&tier()>=3){

                if(section==1){for(int i=0;i<3;i++)if(inside(x,y,238,154+i*32,226,23)){press(i==0?1:i==1?10:11);return true;}}

                if(section==2){if(inside(x,y,238,154,226,23)){press(2);return true;}if(inside(x,y,238,186,226,23)){press(12);return true;}if(inside(x,y,238,233,216,30)){dragControl=2;slide(x);return true;}}

                if(section==3){if(inside(x,y,238,189,216,30)){dragControl=1;slide(x);return true;}if(inside(x,y,238,247,226,23)){press(13);return true;}}

                if(section==4){if(inside(x,y,238,154,226,23)){press(5);return true;}if(inside(x,y,238,215,216,30)){dragControl=3;slide(x);return true;}}

                return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(vx, vy, mdkMouse.buttonInfo()), mdkDouble);

            }

            if(section==3&&available()&&inside(x,y,238,189,216,30)){draggingSpeed=true;press(100+Math.clamp((int)Math.round((x-244)/20),0,10));return true;}

            if(section>0&&section!=3&&available()&&inside(x,y,238,154,226,25)){

                press(section==4?5:section);return true;

            }

        }

        return super.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(vx, vy, mdkMouse.buttonInfo()), mdkDouble);

    }

    private boolean clickCinderExtra(double x,double y){

        if(section==0&&inside(x,y,238,224,226,24)){

            if(menu.fuelSeconds(4)>0&&validCinderDestination())net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CinderTeleportPayload(menu.containerId,

                    Integer.parseInt(cinderCoordinates[0].getValue()),Integer.parseInt(cinderCoordinates[1].getValue()),Integer.parseInt(cinderCoordinates[2].getValue())));

            return true;

        }

        int action=switch(section){

            case 1->inside(x,y,238,154,226,23)?20:-1;

            case 3->inside(x,y,238,154,226,23)?23:inside(x,y,238,186,226,23)?24:-1;

            case 4->inside(x,y,238,154,226,23)?25:inside(x,y,238,186,226,23)?26:-1;

            default->-1;

        };

        if(action>=0){press(action);return true;}

        if(section==1&&inside(x,y,238,210,216,30)){dragControl=5;slide(x);return true;}

        if(section==3&&inside(x,y,238,233,216,30)){dragControl=6;slide(x);return true;}

        return false;

    }

    private void slide(double x){double amount=Math.clamp((x-244)/200,0,1);switch(dragControl){case 1->press(100+(int)Math.round(amount*(tier()==4?40:20)));case 2->press(200+(int)Math.round(amount*(tier()==4?40:20)));case 3->press(301+(int)Math.round(amount*7));case 4->press(401+(int)Math.round(amount*19));case 5->press(500+(int)Math.round(amount*90));case 6->press(600+(int)Math.round(amount*40));}}

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse){
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button();if(admin.isOpen())return admin.release();if(helpers.open)return helpers.release();if(style.open())return style.release();if(emotions.open)return emotions.release();if(appearance.open)return true;draggingEffects=false;draggingSpeed=false;dragControl=0;return super.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()));}

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy){
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button();if(admin.isOpen())return admin.drag(y/scale-topPos);if(helpers.open){helpers.drag(b,dx/scale,dy/scale);return true;}if(style.open())return style.drag(dx/scale);if(emotions.open)return emotions.drag(x/scale-leftPos,y/scale-topPos,b,W,H);if(appearance.open)return true;if(b==0&&draggingEffects){dragEffectsTo(y/scale-topPos);return true;}if(b==0&&dragControl>0){slide(x/scale-leftPos);return true;}if(b==0&&draggingSpeed&&menu.legs()){int n=Math.clamp((int)Math.round((x/scale-leftPos-244)/20),0,10);if(n!=menu.speed())press(100+n);return true;}return super.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(x/scale, y/scale, mdkMouse.buttonInfo()), dx/scale, dy/scale);}

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent mdkKey){
        int key = mdkKey.key(), scan = mdkKey.keycode(), mods = mdkKey.modifiers();if(admin.isOpen())return admin.key(key,scan,mods);if(helpers.open)return helpers.key(key,mods);if(style.open()){if(key==256)style.close();return true;}if(emotions.open)return emotions.key(key,scan,mods);if(appearance.open){if(key==256)appearance.open=false;return true;}if(key!=256&&getFocused() instanceof net.minecraft.client.gui.components.EditBox field&&field.isVisible()&&field.isFocused()){field.keyPressed(mdkKey);return true;}return super.keyPressed(mdkKey);}

    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){

        if(admin.isOpen())return admin.scroll(dy);

        double mx=x/scale-leftPos,my=y/scale-topPos;

        if(helpers.open)return helpers.scroll(mx,my,dy);

        if(style.open())return style.scroll(mx,my,dy);

        if(emotions.open||appearance.open)return true;

        if(scrollEffects()&&inside(mx,my,226,EFFECTS_TOP,257,EFFECTS_BOTTOM-EFFECTS_TOP)){

            setEffectsScroll(effectsScroll-(int)Math.round(dy*22));return true;

        }

        return super.mouseScrolled(x/scale,y/scale,dx,dy);

    }

    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent mdkCharacter){
        char c = (char) mdkCharacter.codepoint(); int mods = 0;if(admin.isOpen())return admin.type(c,mods);if(helpers.open)return helpers.type(c);return style.open()|| (emotions.open?emotions.character(c,mods):super.charTyped(mdkCharacter));}

    @Override public void removed(){admin.close();emotions.close();super.removed();}

    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float pt){}

    private Component chargeTime(int tier) {

        return tr("charge_time", tier, menu.fuelSeconds(tier));

    }



    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float pt){

        extractTransparentBackground(g);int x=(int)(mx/scale),y=(int)(my/scale);

        g.pose().pushMatrix();g.pose().scale(scale,scale);renderMachineBackground(g,pt,x,y);super.extractRenderState(g,x,y,pt);appearance.render(g,leftPos,topPos,W,H,menu.backpackSkin(),menu.skinUnlocks(),accent(),menu.backpackSkinError());emotions.render(g,leftPos,topPos,W,H,x,y,accent());style.render(g,leftPos,topPos,x,y);helpers.render(g,leftPos,topPos,x,y);if(admin.isOpen())admin.render(g,leftPos,topPos,x,y);g.pose().popMatrix();

        // Native tooltip coordinates stay in screen space after leaving the scaled canvas.

        if(admin.isOpen()||helpers.open||style.open()||emotions.open||appearance.open||!menu.getCarried().isEmpty())return;

        if(menu.fuelSlotVisible()&&inside(x-leftPos,y-topPos,150,162,49,34)){

            var lines=new java.util.ArrayList<Component>();

            for(int tier=1;tier<=4;tier++){

                if(menu.count(tier)==0)continue;

                lines.add(tr("fuel_tip",tier,CollectorArmorFuel.currency(tier).getDefaultInstance().getHoverName(),CollectorArmorFuel.duration(tier)/1200));

                lines.add(chargeTime(tier));

            }

            if(!lines.isEmpty()){

                g.setComponentTooltipForNextFrame(font,lines,mx,my);

                return;

            }

        }

        if(hoveredSlot!=null&&hoveredSlot.isActive()&&hoveredSlot.hasItem())g.setTooltipForNextFrame(font,hoveredSlot.getItem(),mx,my);

    }

}

