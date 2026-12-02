package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorShip;
import com.mdk.cosmetic.CollectorShipSeat;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.IEventBus;




public final class CollectorShipScreen extends Screen {

    private static final int WIDTH=552,HEIGHT=326;

    private static final Map<UUID,List<CollectorShip.Installation>> INSTALLATIONS=new HashMap<>();

    private static final Map<UUID,CollectorShip.CombatState> COMBAT=new HashMap<>();

    private static int salvoMask;

    private static int steeringBlocks;

    public static void combat(CollectorShip.CombatState state){COMBAT.put(state.ship(),state);CollectorShipRenderer.impact(state.ship(),state.shake());}

    private boolean wrecked(){return panel.ship()!=null && COMBAT.containsKey(panel.ship()) && COMBAT.get(panel.ship()).wrecked();}

    private final EquipmentResonanceTheme theme=new EquipmentResonanceTheme();

    private static final EquipmentResonanceTheme flightTheme=new EquipmentResonanceTheme();

    private static final int[] KEYS={com.mojang.blaze3d.platform.InputConstants.KEY_A,com.mojang.blaze3d.platform.InputConstants.KEY_D,
            com.mojang.blaze3d.platform.InputConstants.KEY_SPACE,com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT};

    private static boolean steering;

    private static int gear,ticks,seatId,selectedSlot=1;

    private static UUID steeringShip;

    private CollectorShip.Panel panel;



    private CollectorShipScreen(CollectorShip.Panel panel) {

        super(tr("title"));

        this.panel=panel;

        remember(panel);

    }

    public static void open(CollectorShip.Panel panel) {

        var game=Minecraft.getInstance();

        remember(panel);

        if(panel.steering()){

            steeringBlocks=panel.blocks();salvoMask=0;

            steering=true;gear=panel.gear();ticks=0;seatId=-1;

            steeringShip=panel.ship();

            if(find(panel.installations(),selectedSlot)==null && !panel.installations().isEmpty())selectedSlot=panel.installations().getFirst().slot();

            if(game.gui.screen()!=null)game.gui.setScreen(null);

            CollectorShipRenderer.faceHelm(panel.ship(),panel.pos());

        } else if(game.gui.screen() instanceof CollectorShipScreen screen)screen.panel=panel;

        else game.gui.setScreen(new CollectorShipScreen(panel));

    }

    public static void exitFlight(){

        steering=false;steeringShip=null;

        var game=Minecraft.getInstance();

        if(game.gui.screen() instanceof CollectorShipScreen)game.gui.setScreen(null);

    }

    public static boolean steering(){return steering;}

    public static void register(IEventBus modBus){

        modBus.addListener((EntityRenderersEvent.RegisterRenderers e)->e.registerEntityRenderer(

                CollectorShipSeat.TYPE.get(),net.minecraft.client.renderer.entity.NoopRenderer::new));

        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures.class, CollectorShipRenderer::render);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterTranslucentBlocks.class, CollectorShipRenderer::render);

        NeoForge.EVENT_BUS.addListener(CollectorShipRenderer::beginRenderFrame);

        NeoForge.EVENT_BUS.addListener(CollectorShipScreen::hud);

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e)->{tickFlight();CollectorShipRenderer.tick();});

        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent.class, com.mdk.cosmetic.platform.CancellableListeners.listener(CollectorShipScreen::scroll));

        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class, com.mdk.cosmetic.platform.CancellableListeners.listener(CollectorShipScreen::interaction));

        NeoForge.EVENT_BUS.addListener(CollectorShipScreen::movement);

        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e)->{steering=false;steeringShip=null;INSTALLATIONS.clear();CollectorShipRenderer.clear();});

    }

    private static Component tr(String key,Object... args){return Component.translatable("screen.mdkcosmetic.ship."+key,args);}

    private static void remember(CollectorShip.Panel panel){if(panel.ship()!=null)INSTALLATIONS.put(panel.ship(),List.copyOf(panel.installations()));}

    public static void mechanisms(CollectorShip.MechanismState packet){

        var old=find(INSTALLATIONS.getOrDefault(packet.ship(),List.of()),selectedSlot);

        var next=find(packet.installations(),selectedSlot);

        INSTALLATIONS.put(packet.ship(),List.copyOf(packet.installations()));

        var player=Minecraft.getInstance().player;

        if(steering && packet.ship().equals(steeringShip) && player!=null && old!=null && next!=null && !old.state().equals(next.state())){

            String notice=switch(next.state()){case "rolled"->"mechanism_notice_rolled";case "grounded"->"mechanism_notice_grounded";case "releasing"->old.state().equals("rolled") ? "mechanism_notice_released" : "";default->"";};

            if(!notice.isEmpty())player.sendOverlayMessage(tr(notice,next.slot()));

        }

    }

    private float scale(){return Math.max(.2F,Math.min(1F,Math.min((width-12F)/WIDTH,(height-12F)/HEIGHT)));}

    private int left(){return Math.round((width/scale()-WIDTH)/2);}

    private int top(){return Math.round((height/scale()-HEIGHT)/2);}

    private List<CollectorShip.Installation> installations(){return panel.ship()==null ? panel.installations() : INSTALLATIONS.getOrDefault(panel.ship(),panel.installations());}

    private static CollectorShip.Installation find(List<CollectorShip.Installation> all,int slot){return all.stream().filter(i->i.slot()==slot).findFirst().orElse(null);}

    private static Component name(CollectorShip.Installation i){return tr("mechanism_kind_"+i.kind());}

    private static Component state(CollectorShip.Installation i){return tr("mechanism_"+i.state());}

    private static boolean launcher(CollectorShip.Installation item){return item!=null&&(item.kind().equals("cannon")||item.kind().equals("harpoon"));}

    private static ItemStack icon(CollectorShip.Installation i){return i==null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("mdkcosmetic","collector_ship_"+i.kind())).map(ItemStack::new).orElse(ItemStack.EMPTY);}

    private void label(GuiGraphicsExtractor g,Component text,int x,int y,int w,int color){g.text(font,font.plainSubstrByWidth(text.getString(),w),x,y,color,false);}



    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {

        theme.update(minecraft.player);

        extractTransparentBackground(g);

        var now=Util.getMillis()/1000D;float scale=scale();

        int x=left(),y=top();double mouseX=mx/scale,mouseY=my/scale;

        g.pose().pushMatrix();g.pose().scale(scale,scale);

        theme.background(g,x,y,WIDTH,HEIGHT,now);

        g.text(font,title,x+16,y+14,0xFFEAF6FF,false);

        label(g,tr("console_subtitle"),x+286,y+15,244,theme.accent());

        theme.panel(g,x+14,y+35,252,266);

        label(g,tr("mechanisms_title"),x+24,y+45,232,0xFFEAF6FF);

        var list=installations();var chosen=find(list,selectedSlot);

        theme.panel(g,x+22,y+61,236,55);

        if(chosen!=null){

            g.pose().pushMatrix();g.pose().translate(x+29,y+68);g.pose().scale(2.4F,2.4F);g.item(icon(chosen),0,0);g.pose().popMatrix();

            label(g,tr("mechanism_selected",chosen.slot(),name(chosen)),x+77,y+70,174,theme.accent());

            label(g,state(chosen),x+77,y+84,174,0xFFE8F4FF);

            label(g,tr(launcher(chosen)?"cannon_cooldown":chosen.kind().equals("view")?"view_hint":"mechanism_length",String.format(Locale.ROOT,"%.1f",chosen.extension())),x+77,y+99,174,0xFF9CB5C6);

        }else{

            label(g,tr("mechanisms_empty"),x+33,y+72,213,0xFFA8BDCB);

            label(g,tr("mechanisms_attach"),x+33,y+89,213,0xFF829BAB);

        }

        for(int slot=1;slot<=9;slot++){

            int rowY=y+121+(slot-1)*19;var i=find(list,slot);

            theme.button(g,x+22,rowY,236,18,slot==selectedSlot,mouseX>=x+22 && mouseX<x+258 && mouseY>=rowY && mouseY<rowY+18,now);

            g.text(font,Integer.toString(slot),x+28,rowY+5,i==null ? 0xFF546C7D : theme.accent(),false);

            if(i==null)label(g,tr("mechanism_empty_slot"),x+48,rowY+5,199,0xFF617A8B);

            else{g.item(icon(i),x+43,rowY+1);label(g,name(i),x+63,rowY+1,183,0xFFE8F4FF);label(g,state(i),x+63,rowY+10,183,0xFF9CB5C6);}

        }

        theme.panel(g,x+278,y+35,260,111);

        var weight=tr("weight_"+CollectorShip.weight(minecraft.level,panel.blocks()));

        label(g,tr("blocks",panel.blocks(),weight),x+289,y+46,238,0xFFCEDFEA);

        var fuel=font.split(tr("fuel_amount",panel.fuel(),CollectorShip.cost(panel.cargo()),com.mdk.cosmetic.CollectorGameSettings.shipFuelSeconds(minecraft.level)/60D),238);

        for(int i=0;i<Math.min(2,fuel.size());i++)g.text(font,fuel.get(i),x+289,y+63+i*10,0xFFB7CDDA,false);

        boolean loadWarning=panel.error().isEmpty() && panel.blocks()>1024;

        var status=tr(wrecked() ? "wrecked" : panel.error().isEmpty() ? panel.active() ? "on" : panel.ship()!=null ? "parked" : "ready" : panel.error());

        var lines=font.split(status,238);

        for(int i=0;i<Math.min(2,lines.size());i++)g.text(font,lines.get(i),x+289,y+88+i*10,panel.error().isEmpty() ? theme.accent() : 0xFFF7B6AA,false);

        if(loadWarning){var warning=font.split(tr("limit"),238);for(int i=0;i<Math.min(2,warning.size());i++)g.text(font,warning.get(i),x+289,y+118+i*10,0xFFFFCF87,false);}

        button(g,tr(panel.active() ? "deactivate" : "activate"),x+286,y+156,244,panel.error().isEmpty(),mouseX,mouseY,now);

        button(g,tr(panel.bound() ? "unbind" : "bind"),x+286,y+182,244,panel.bound() || panel.error().isEmpty(),mouseX,mouseY,now);

        button(g,tr("refuel"),x+286,y+208,244,panel.error().isEmpty(),mouseX,mouseY,now);

        if(panel.ship()!=null && COMBAT.containsKey(panel.ship()))g.text(font,tr("stress",COMBAT.get(panel.ship()).stress()),x+289,y+108,0xFFFFC286,false);

        button(g,tr(wrecked() ? "recover" : "dock"),x+286,y+234,244,panel.ship()!=null && (!panel.active() || wrecked()),mouseX,mouseY,now);

        theme.panel(g,x+278,y+267,260,34);

        var help=font.split(tr("mechanisms_controls"),238);

        for(int i=0;i<Math.min(2,help.size());i++)g.text(font,help.get(i),x+289,y+274+i*10,0xFFA4BDCC,false);

        g.centeredText(font,tr("leave"),x+WIDTH/2,y+312,0xFF9CB5C6);

        g.pose().popMatrix();

        if(mouseX>=x+286 && mouseX<x+530 && mouseY>=y+208 && mouseY<y+228)

            g.setComponentTooltipForNextFrame(font,List.of(tr("refuel_hint"),tr("remote_hint"),tr("stabilize_hint")),mx,my);

        for(var i:list){int rowY=y+121+(i.slot()-1)*19;if(mouseX>=x+22 && mouseX<x+258 && mouseY>=rowY && mouseY<rowY+18){

            g.setComponentTooltipForNextFrame(font,List.of(name(i),tr("mechanism_identifier",i.identity().toString()),tr("mechanism_position",i.relative().getX(),i.relative().getY(),i.relative().getZ()),state(i),tr("mechanism_climb")),mx,my);break;

        }}

    }



    private void button(GuiGraphicsExtractor g,Component text,int x,int y,int w,boolean enabled,double mx,double my,double time) {

        theme.button(g,x,y,w,20,false,enabled && mx>=x && mx<x+w && my>=y && my<y+20,time);

        g.centeredText(font,text,x+w/2,y+6,enabled ? 0xFFE8F4FF : 0xFF607686);

    }



    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();

        double px=x/scale()-left(),py=y/scale()-top();

        if(button==0){

            if(px>=22 && px<258 && py>=121 && py<292){selectedSlot=Math.clamp(1+(int)((py-121)/19),1,9);return true;}

            if(px>=286 && px<530){

                if(py>=156 && py<176 && panel.error().isEmpty()){send(0);return true;}

                if(py>=182 && py<202 && (panel.bound() || panel.error().isEmpty())){send(panel.bound() ? 2 : 1);return true;}

                if(py>=208 && py<228 && panel.error().isEmpty()){send(4);return true;}

                if(py>=234 && py<254 && panel.ship()!=null && (!panel.active() || wrecked())){send(3);return true;}

            }

        }

        return super.mouseClicked(mdkMouse, mdkDouble);

    }

    private void send(int action){

        if(panel.ship()==null)net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShip.Command(panel.pos(),action));

        else net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShip.AirCommand(panel.ship(),panel.pos(),action));

    }

    private static int keys() {

        long window=Minecraft.getInstance().getWindow().handle();

        int bits=0;

        for(int i=0;i<KEYS.length;i++)if(InputConstants.isKeyDown(KEYS[i]))bits|=1<<(i+2);
        if(InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RSHIFT))bits|=32;

        return bits;

    }

    /** Consumes hotbar numbers and arrows only while the player is piloting. */

    public static boolean mechanismKey(int key,int action){

        if(!steering || Minecraft.getInstance().gui.screen()!=null)return false;

        if(key>=com.mojang.blaze3d.platform.InputConstants.KEY_1 && key<=com.mojang.blaze3d.platform.InputConstants.KEY_9){
            if(action==com.mojang.blaze3d.platform.InputConstants.PRESS){

                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShip.MechanismInput(selectedSlot,0));

                int next=key-com.mojang.blaze3d.platform.InputConstants.KEY_1+1;

                var item=find(INSTALLATIONS.getOrDefault(steeringShip,List.of()),next);

                boolean add=Minecraft.getInstance().mouseHandler.isRightPressed();

                if(add && launcher(item))salvoMask^=1<<(next-1);

                else{selectedSlot=next;salvoMask=launcher(item)?1<<(next-1):0;}

            }

            return true;

        }

        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER){
            if(action==com.mojang.blaze3d.platform.InputConstants.PRESS){int mask=salvoMask;var item=find(INSTALLATIONS.getOrDefault(steeringShip,List.of()),selectedSlot);

                if(mask==0 && launcher(item))mask=1<<(selectedSlot-1);

                if(mask!=0)net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShip.Salvo(mask));}

            return true;

        }

        if(key==com.mojang.blaze3d.platform.InputConstants.KEY_UP || key==com.mojang.blaze3d.platform.InputConstants.KEY_DOWN){

            if(action==0)net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShip.MechanismInput(selectedSlot,0));

            return true;

        }

        return false;

    }

    private static boolean scroll(InputEvent.MouseScrollingEvent event) {
        boolean canceled = false;
        listener: {
            if(steering && event.getScrollDeltaY()!=0){
    
                changeGear(event.getScrollDeltaY());
    
                canceled = true;
    
            }
    
        
        }
        return canceled;
    }

    public static void changeGear(double dy){

        if(!steering || dy==0)return;

        int delta=dy>0 ? 1 : -1;

        gear=Math.clamp(gear+delta,-3,CollectorShip.maxGear(Minecraft.getInstance().level,steeringBlocks));

        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShip.Input(keys(),delta,false));

    }

    private static void tickFlight(){

        if(!steering)return;

        var mc=Minecraft.getInstance();

        if(mc.player==null || mc.getConnection()==null){steering=false;return;}

        if(mc.gui.screen()!=null){leave();return;}

        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShip.Input(keys(),0,false));

        long window=mc.getWindow().handle();

        int direction=(InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_DOWN) ? 1 : 0)-(InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_UP) ? 1 : 0);

        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShip.MechanismInput(selectedSlot,direction));

        ticks++;

        if(mc.player.getVehicle() instanceof CollectorShipSeat seat){

            if(seatId!=seat.getId()){

                seatId=seat.getId();

                mc.gui.hud.setOverlayMessage(Component.empty(),false);

            }

        } else if(ticks>20)leave();

    }

    public static void leave(){

        if(!steering)return;

        steering=false;

        if(Minecraft.getInstance().getConnection()!=null){

            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShip.MechanismInput(selectedSlot,0));

            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShip.Input(0,0,true));

        }

        steeringShip=null;

    }

    private static void movement(MovementInputUpdateEvent event) {

        if(!steering)return;

        var input=event.getInput();

        ((com.mdk.cosmetic.mixin.NativeClientInputAccess)input).mdk$setMoveVector(net.minecraft.world.phys.Vec2.ZERO);

        input.keyPresses = net.minecraft.world.entity.player.Input.EMPTY;

    }

    private static boolean interaction(InputEvent.InteractionKeyMappingTriggered event){
        boolean canceled = false;
        listener: {
            if(canceled || !event.isUseItem() || event.getHand()!=InteractionHand.MAIN_HAND)break listener;
    
            var game=Minecraft.getInstance();
    
            if(game.player==null || game.gui.screen()!=null)break listener;
    
            if(steering && game.player.getVehicle() instanceof CollectorShipSeat){canceled = true;event.setSwingHand(false);break listener;}
    
            if(steering)leave();
    
            var eye=game.player.getEyePosition();
    
            var offset = CollectorShipRenderer.cameraOffset(game.player, 1);
    
            if(offset!=null)eye=eye.add(offset);
    
            var end=eye.add(game.player.getLookAngle().scale(game.player.blockInteractionRange()));
    
            var ship=CollectorShipRenderer.pickVisible(eye,end);
    
            if(ship==null)break listener;
    
            var wall=game.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,game.player));
    
            if(wall.getType()!=HitResult.Type.MISS && wall.getLocation().distanceToSqr(eye)+1.0E-5<ship.hit().distanceToSqr(eye))break listener;
    
            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorShip.AirUse(ship.id(),ship.relative(),event.getHand(),ship.face(),ship.localHit()));
    
            canceled = true;event.setSwingHand(false);
    
        
        }
        return canceled;
    }

    private static void hud(RenderGuiEvent.Post event){

        var mc=Minecraft.getInstance();

        if(!steering || mc.player==null || mc.gui.hud.isHidden())return;

        var g=event.getGuiGraphics();

        int center=g.guiWidth()/2;

        int heartRows=Math.max(1,(int)Math.ceil((Math.max(mc.player.getMaxHealth(),mc.player.getHealth())+mc.player.getAbsorptionAmount())/20));

        int healthTop=50+(heartRows-1)*Math.max(3,11-heartRows);

        // Leave room for the vanilla action bar, stacked health and armour.

        int barsTop=g.guiHeight()-Math.max(73,healthTop+7);

        boolean compact=mc.getWindow().getWidth()<1000 || g.guiWidth()<360 || barsTop<112;

        int flightWidth=Math.min(g.guiWidth()-12,compact?226:254);

        int flightHeight=compact?35:53;

        flightTheme.update(mc.player);

        flightTheme.panel(g,center-flightWidth/2,5,flightWidth,flightHeight);

        var gearText=tr("gear",gear>0?"+"+gear:Integer.toString(gear));

        var combat=COMBAT.get(steeringShip);

        var heading=compact && combat!=null?gearText.copy().append(" · ").append(tr("stress",combat.stress())):gearText;

        hudLine(g,heading,center,10,flightWidth,flightTheme.accent());

        hudLine(g,tr(compact?"hud_flight_compact":gear==0?"hover_controls":gear<0?"reverse_controls":"fly_controls"),center,21,flightWidth,0xFFE8F4FF);

        hudLine(g,tr("scroll"),center,32,flightWidth,0xFFA4BDCC);

        if(!compact && combat!=null)hudLine(g,tr("stress",combat.stress()),center,43,flightWidth,0xFFFFC286);



        var installations=INSTALLATIONS.getOrDefault(steeringShip,List.of());

        var selected=find(installations,selectedSlot);

        var perspective=mc.options.keyTogglePerspective.getTranslatedKeyMessage();

        var headingLine=selected==null?tr("mechanisms_select"):tr("mechanism_hud",selected.slot(),name(selected),state(selected));

        var hint=hudMechanismHint(selected,perspective);

        var view=CollectorShipViewClient.selectedView();

        if(view!=null){

            var points=CollectorShipRenderer.viewPoints(steeringShip).stream().filter(com.mdk.cosmetic.CollectorShipView.CameraPoint::active).toList();

            for(int i=0;i<points.size();i++)if(view.equals(points.get(i).identity())){

                headingLine=tr("hud_view_active",i+1,points.size(),tr("mechanism_observing"));

                hint=tr(i+1==points.size()?"hud_view_exit":"hud_view_next",perspective);

                break;

            }

        }

        int barWidth=Math.min(g.guiWidth()-12,compact?228:282);

        int slotWidth=Math.max(1,(barWidth-28)/9),slotHeight=compact?22:26;

        int barHeight=slotHeight+(hint==null?17:27);

        int barY=Math.max(5+flightHeight+3,barsTop-barHeight);

        int slotsLeft=center-(9*slotWidth+16)/2;

        flightTheme.panel(g,center-barWidth/2,barY,barWidth,barHeight);

        double time=Util.getMillis()/1000D;

        for(int slot=1;slot<=9;slot++){

            int at=slotsLeft+(slot-1)*(slotWidth+2),top=barY+3;

            var installation=find(installations,slot);

            flightTheme.button(g,at,top,slotWidth,slotHeight,slot==selectedSlot || (salvoMask&(1<<(slot-1)))!=0,false,time);

            if(installation!=null){

                g.pose().pushMatrix();

                g.pose().translate(at+slotWidth-(compact?15:17), top+7);

                if(compact)g.pose().scale(.875F,.875F);

                g.item(icon(installation),0,0);

                g.pose().popMatrix();

            }

            g.text(mc.font,Integer.toString(slot),at+2,top+1,installation==null?0xFF8296A4:0xFFE8F4FF,false);

        }

        int titleY=barY+slotHeight+6;

        hudLine(g,headingLine,center,titleY,barWidth,selected==null&&view==null?0xFF9CB5C6:flightTheme.accent());

        if(hint!=null)hudLine(g,hint,center,titleY+10,barWidth,0xFFB7CDDA);

    }



    private static Component hudMechanismHint(CollectorShip.Installation item,Component perspective){

        if(item==null)return null;

        return switch(item.state()){

            case "disabled","damaged"->tr("hud_repair");

            case "repairing"->null;

            case "disconnected"->tr("hud_engine_required");

            default->switch(item.kind()){

                case "view"->tr("hud_view_cycle",perspective);

                case "ladder"->tr("mechanisms_arrows");

                case "cannon"->tr("salvo_help");

                case "harpoon"->tr("harpoon_help");

                default->null;

            };

        };

    }



    private static void hudLine(GuiGraphicsExtractor g,Component text,int center,int y,int panelWidth,int colour){

        var font=Minecraft.getInstance().font;

        float scale=Math.min(1F,(panelWidth-12F)/Math.max(1,font.width(text)));

        g.pose().pushMatrix();

        g.pose().translate(center,y);

        g.pose().scale(scale,scale);

        g.centeredText(font,text,0,0,colour);

        g.pose().popMatrix();

    }

    @Override public boolean isPauseScreen(){return false;}

}



