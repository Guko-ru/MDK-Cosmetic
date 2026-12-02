package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.eyes.*;
import com.mdk.cosmetic.client.*;
import com.mdk.cosmetic.client.eyes.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import io.netty.buffer.Unpooled;
import java.util.*;

/** Pixel preservation, all size rigs, native editor input, real texture swap and server persistence. */
public final class ExpressionsClientTest implements LegacyClientContext.Fixture {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final ResourceLocation GUKO=ResourceLocation.fromNamespaceAndPath("mdkcosmetic_validation","textures/guko.png");
    private static final class Person extends RemotePlayer {
        boolean inWater,asleep,usingFood,climbing;
        final ItemStack food=new ItemStack(net.minecraft.world.item.Items.APPLE);
        Person(Minecraft mc){super(mc.level,new GameProfile(UUID.randomUUID(),"_Guko"));moveTo(mc.player.getX()+5,mc.player.getY(),mc.player.getZ());setId(-22345);setNoGravity(true);getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION,(byte)127);}
        @Override public PlayerSkin getSkin(){return new PlayerSkin(GUKO,null,null,null,PlayerSkin.Model.SLIM,true);}
        @Override public boolean isInWater(){return inWater;}
        @Override public boolean isSleeping(){return asleep;}
        @Override public boolean onClimbable(){return climbing;}
        @Override public boolean isUsingItem(){return usingFood;}
        @Override public ItemStack getUseItem(){return usingFood?food:ItemStack.EMPTY;}
    }
    private static void bodyRig(Minecraft mc, Person player) {
        var renderer = (net.minecraft.client.renderer.entity.player.PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(player);
        var model = renderer.getModel();
        String joint = "mdk_lower_limb";
        check(model.leftArm.hasChild(joint) && model.rightArm.hasChild(joint)
                        && model.leftLeg.hasChild(joint) && model.rightPants.hasChild(joint), "Player rig has no elbow/knee geometry");
        var armor = new net.minecraft.client.model.HumanoidModel<net.minecraft.world.entity.LivingEntity>(
                mc.getEntityModels().bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER_INNER_ARMOR));
        check(armor.leftLeg.hasChild(joint), "Vanilla armor has no matching articulation");
        player.setOnGround(true);
        model.attackTime = 0;
        float walkKnee = 0;
        for (int sample = 0; sample < 12; sample++) {
            model.setupAnim(player, sample * .85f, .9f, player.tickCount + .5f, 0, 0);
            float knee = model.leftLeg.getChild(joint).xRot;
            check(knee == model.leftPants.getChild(joint).xRot, "The outer skin tracks each sampled knee position");
            walkKnee = Math.max(walkKnee, knee);
        }
        check(walkKnee > .25f, "Walking cycle articulates a knee");
        player.setSprinting(true);
        for (int tick = 0; tick < 12; tick++) {
            player.tickCount++;
            model.setupAnim(player, 1, .9f, player.tickCount + .5f, 0, 0);
        }
        float sprintKnee = 0, sprintLean = 0;
        for (int sample = 0; sample < 12; sample++) {
            model.setupAnim(player, sample * .85f, .9f, player.tickCount + .5f, 0, 0);
            sprintKnee = Math.max(sprintKnee, model.leftLeg.getChild(joint).xRot);
            sprintLean = Math.max(sprintLean, model.body.xRot);
        }
        check(sprintLean > .05f && sprintKnee > walkKnee, "Sprint has its forward lean and longer stride");
        player.setSprinting(false);
        player.climbing = true;
        model.setupAnim(player, 1, .9f, player.tickCount + .5f, 0, 0);
        check(model.leftArm.xRot < -.9f && model.leftArm.getChild(joint).xRot < -.2f, "Climb is missing arms reaching above the head");
        player.climbing = false;
        player.asleep = true;
        model.setupAnim(player, 0, 0, player.tickCount + .5f, 0, 0);
        check(model.leftLeg.getChild(joint).xRot > .1, "Sleep did not pose the legs");
        player.asleep = false;
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        player.swinging = true;
        player.swingTime = 0;
        player.tickCount++;
        model.setupAnim(player, 1, .25f, player.tickCount + .5f, 0, 0);
        player.tickCount += 4;
        model.setupAnim(player, 1, .25f, player.tickCount + .5f, 0, 0);
        float sword = model.rightArm.xRot;
        player.swinging = false;
        player.tickCount++;
        model.setupAnim(player, 1, .25f, player.tickCount + .5f, 0, 0);
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_AXE));
        player.swinging = true;
        player.swingTime = 0;
        player.tickCount++;
        model.setupAnim(player, 1, .25f, player.tickCount + .5f, 0, 0);
        player.tickCount += 4;
        model.setupAnim(player, 1, .25f, player.tickCount + .5f, 0, 0);
        check(Math.abs(model.rightArm.xRot - sword) > .25f, "Sword and axe reused an identical pose");
        player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        player.swinging = false;
        try (var ignored = new AutoCloseable() {
            @Override public void close() { BodyClient.receive(new BodyNetwork.Sync(player.getUUID(), BodyNetwork.ALL)); }
        }) {
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), mc.level.registryAccess());
            try {
                BodyNetwork.Sync.CODEC.encode(buffer, new BodyNetwork.Sync(player.getUUID(), 0));
                BodyClient.receive(BodyNetwork.Sync.CODEC.decode(buffer));
                model.setupAnim(player, 1, .9f, player.tickCount + .5f, 0, 0);
                check(model.leftLeg.getChild(joint).xRot == 0 && model.rightArm.getChild(joint).xRot == 0,
                        "Tracked player opt-out did not reset the pose");
            } finally {
                buffer.release();
            }
        }
    }
    private static NativeImage synthetic(int w,int h){
        NativeImage image=new NativeImage(64,64,false);for(int y=0;y<64;y++)for(int x=0;x<64;x++)image.setPixelRGBA(x,y,EyeTexturePainter.rgba(0xFF000000|((x*3+21)<<16)|((y*3+17)<<8)|((x+y+50)&255)));
        int skin=0xFFC49976;for(int y=0;y<8;y++)for(int x=0;x<8;x++){image.setPixelRGBA(8+x,8+y,EyeTexturePainter.rgba(skin));image.setPixelRGBA(40+x,8+y,0);}
        int lx=w==3?0:1,rx=w==1?6:5,y0=h==3?3:4;
        for(int start:new int[]{lx,rx})for(int y=0;y<h;y++)for(int x=0;x<w;x++){int color=w*h==1?0xFF183649:((x==w/2&&y==h/2)?0xFF183649:0xFFF4F7FA);image.setPixelRGBA(8+start+x,8+y0+y,EyeTexturePainter.rgba(color));}
        image.setPixelRGBA(41,10,EyeTexturePainter.rgba(0xFF806344));return image;
    }
    private static void pixels(){
        for(int w=1;w<=3;w++)for(int h=1;h<=3;h++)try(var input=synthetic(w,h)){
            var painter=new EyeTexturePainter(input);var detection=EyeDetector.detect(painter.base(),painter.outer());check(detection.found(),"No eye proposal "+w+"x"+h);
            int lx=w==3?0:1,rx=w==1?6:5,y0=h==3?3:4;long left=EyeProfile.rectangle(lx,y0,w,h),right=EyeProfile.rectangle(rx,y0,w,h);
            check(detection.candidates().stream().anyMatch(c->c.left()==left&&c.right()==right),"Correct eye regions absent from proposals "+w+"x"+h+": "+detection.candidates());
            var p=new EyeProfile(true,false,"a".repeat(64),left,right,0,0,EyeProfile.bit(lx,y0),0,-1,-1,1,1,EyeProfile.ALL);
            check(EyeProfile.parse(p.json()).equals(p)&&EyeProfile.load(p.save()).equals(p),"Profile JSON/NBT round trip");
            try(var image=painter.image()){
                int[] original=image.getPixelsRGBA();int factor=image.getWidth()/64;
                for(var motion:EyeAnimation.values()){
                    var clip=EyeAnimationLibrary.clip(motion,w,h);check(clip!=null&&clip.keys().length>=3,"Incomplete animation "+motion+" "+w+"x"+h);
                    for(float fraction:new float[]{0,.07f,.25f,.5f,.75f,1}){
                        var pose=EyeAnimationLibrary.sample(motion,w,h,clip.seconds()*fraction,false);check(Float.isFinite(pose.open())&&pose.open()>=0&&pose.open()<=1,"Unbounded opening");
                        painter.paint(image,p,pose,pose);
                        for(int y=0;y<8*factor;y++)for(int x=0;x<8*factor;x++){
                            int cellX=x/factor,cellY=y/factor;boolean editable=((p.left()|p.right())&EyeProfile.bit(cellX,cellY))!=0;
                            if(!editable){int px=8*factor+x,py=8*factor+y;check(image.getPixelRGBA(px,py)==original[py*image.getWidth()+px],"Paint escaped mask "+w+"x"+h+" "+motion);}
                            int px=40*factor+x,py=8*factor+y;check(image.getPixelRGBA(px,py)==original[py*image.getWidth()+px],"Outer hair layer changed");
                        }
                        check(image.getPixelRGBA(17,171)==original[171*image.getWidth()+17],"Body texture changed");
                    }
                }
                painter.paint(image,p,EyeAnimationLibrary.Pose.OPEN,EyeAnimationLibrary.Pose.OPEN);check(Arrays.equals(original,image.getPixelsRGBA()),"Neutral frame must be pixel-identical to the original skin");
            }
        }
        var dark=new int[64];Arrays.fill(dark,0xFF111111);check(!EyeDetector.detect(dark,new int[64]).confident(),"Blank masked faces must not auto-enable");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_EYES_PIXELS_OK: 9 sizes x 14 animations; protected pixels, outer layer, body and neutral frame preserved");
    }
    private static double[] point(CollectorEquipmentScreen screen,Minecraft mc,int x,int y){
        int sw=mc.getWindow().getGuiScaledWidth(),sh=mc.getWindow().getGuiScaledHeight();float scale=Math.max(.25f,Math.min(1f,Math.min((sw-12f)/500,(sh-12f)/308)));int left=Math.round((sw/scale-500)/2),top=Math.round((sh/scale-308)/2);return new double[]{(left+x)*scale,(top+y)*scale};
    }
    private static void click(Minecraft mc,CollectorEquipmentScreen s,int x,int y,int b){var p=point(s,mc,x,y);s.mouseClicked(p[0],p[1],b);s.mouseReleased(p[0],p[1],b);}
    private static void expect(EyeAnimationController clock,Person p,boolean busy,EyeAnimation expected){
        clock.tick(p,EyeProfile.defaults(),busy);var selected=clock.select(p.tickCount);
        check(selected!=null&&selected.animation()==expected,"Expected "+expected+", got "+selected);
    }
    private static void reactions(Minecraft mc){
        Person p=new Person(mc);p.tickCount=1;p.xo=p.getX();p.zo=p.getZ();p.setOnGround(true);
        var clock=new EyeAnimationController(p.getUUID());
        p.setDeltaMovement(.16,0,0);expect(clock,p,false,EyeAnimation.WALK_SCAN);
        p.tickCount++;p.setSprinting(true);expect(clock,p,false,EyeAnimation.RUN_FOCUS);
        p.tickCount++;expect(clock,p,true,EyeAnimation.BUSY_FOCUS);
        p.tickCount++;p.hurtTime=10;expect(clock,p,true,EyeAnimation.HURT_STARTLE);
        p.tickCount+=20;p.hurtTime=0;p.setSprinting(false);p.inWater=true;expect(clock,p,false,EyeAnimation.SWIM_FOCUS);
        p.tickCount++;p.inWater=false;p.usingFood=true;expect(clock,p,false,EyeAnimation.EAT_CONTENT);
        p.tickCount++;p.usingFood=false;p.swinging=true;expect(clock,p,false,EyeAnimation.ATTACK_FOCUS);
        p.tickCount++;p.swinging=false;p.asleep=true;expect(clock,p,false,EyeAnimation.SLEEP_CLOSED);
        p.tickCount++;p.asleep=false;expect(clock,p,false,EyeAnimation.WAKE_UP);
        p.tickCount+=40;p.setDeltaMovement(0,0,0);p.setOnGround(false);p.fallDistance=4;clock.tick(p,EyeProfile.defaults(),false);
        p.tickCount++;p.setOnGround(true);expect(clock,p,false,EyeAnimation.LAND_BLINK);
        p.tickCount+=20;p.setPose(net.minecraft.world.entity.Pose.CROUCHING);expect(clock,p,false,EyeAnimation.SNEAK_PEEK);
        p.setPose(net.minecraft.world.entity.Pose.STANDING);var idle=new EyeAnimationController(p.getUUID());var seen=EnumSet.noneOf(EyeAnimation.class);
        for(int tick=0;tick<14000;tick++){p.tickCount=tick;idle.tick(p,EyeProfile.defaults(),false);var selected=idle.select(tick);if(selected!=null)seen.add(selected.animation());}
        check(seen.equals(EnumSet.of(EyeAnimation.IDLE_BLINK,EyeAnimation.IDLE_DOUBLE,EyeAnimation.IDLE_SOFT_LOOK)),"Idle variants missing or wrong: "+seen);
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_EYES_REACTIONS_OK: all 14 contextual and idle states selected by the game controller");
    }
    private static void shot(LegacyClientContext c,String name){c.runOnClient(mc->mc.getToasts().clear());c.takeScreenshot(name);}
    @Override public void runTest(LegacyClientContext c){
        if (DualGuardClientTest.runIfRequested(c)) return;
        if ("true".equalsIgnoreCase(System.getenv("MDK_AIR_MOVEMENT_LAN")) && AirMovementLanTest.run(c)) return;
        if (BodyMotionPlaybackTest.runIfRequested(c)) return;
        boolean armor = ArmorFitClientTest.runIfRequested(c);
        if (BodyModelCompatClientTest.runIfRequested(c)) return;
        boolean score = BodyScoreClientTest.runIfRequested(c);
        boolean load = BodyLoadClientTest.runIfRequested(c);
        if (armor || score || load) return;
        if (RegistryBlockClientTest.runIfRequested(c)) return;
        if (BodyContextLanTest.runIfRequested(c)) return;
        if (BodyLanClientTest.runIfRequested(c)) return;
        c.runOnClient(mc->{mc.options.languageCode="ru_ru";mc.getLanguageManager().setSelected("ru_ru");});
        c.computeOnClient(Minecraft::reloadResourcePacks).join();
        try(var world=c.worldBuilder().create()){
            c.getInput().resizeWindow(1280,800);final Person[] actor=new Person[1];final CollectorEquipmentScreen[] screen=new CollectorEquipmentScreen[1];
            c.runOnClient(mc->{mc.options.guiScale().set(2);mc.resizeDisplay();pixels();reactions(mc);actor[0]=new Person(mc);mc.level.addEntity(actor[0]);mc.getTextureManager().register(GUKO,new net.minecraft.client.renderer.texture.SimpleTexture(GUKO));screen[0]=new CollectorEquipmentScreen(new CollectorEquipmentMenu(0,mc.player.getInventory()),mc.player.getInventory(),Component.empty());mc.setScreen(screen[0]);});
            c.waitTicks(8);shot(c,"eyes-equipment-entry");
            c.runOnClient(mc->{click(mc,screen[0],149,74,0);check(screen[0].emotions().open,"Emotions button did not open");check(mc.screen==screen[0],"Editor replaced the inventory screen");screen[0].emotions().open(actor[0]);var src=EyeClient.source(GUKO);check(src!=null,"Unable to read loaded skin texture");var p=screen[0].emotions().draft();check(p.left()==EyeProfile.rectangle(1,5,2,2)&&p.right()==EyeProfile.rectangle(5,5,2,2),"Guko hair or different-colour eyes incorrectly detected");var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),mc.level.registryAccess());EyeNetwork.Update.CODEC.encode(buf,new EyeNetwork.Update(p));check(EyeNetwork.Update.CODEC.decode(buf).profile().equals(p),"Profile network codec round trip");buf.release();});
            c.waitTicks(5);shot(c,"eyes-quick-setup");
            c.runOnClient(mc->{click(mc,screen[0],13+168,14+50,0);var editor=screen[0].emotions();var before=editor.draft();screen[0].keyPressed(32,0,0);check(!editor.draft().equals(before),"Keyboard pixel edit did not change profile");screen[0].keyPressed(90,0,2);check(editor.draft().equals(before),"Undo failed");});
            c.waitTicks(3);shot(c,"eyes-regions-colour");
            c.runOnClient(mc->{click(mc,screen[0],13+320,14+50,0);});c.waitTicks(3);shot(c,"eyes-animation-library");
            for(int i:new int[]{3,4,5,6,10}){
                final int index=i;c.runOnClient(mc->click(mc,screen[0],13+290,14+92+index*11,0));c.waitTicks(i==5?2:8);shot(c,"eyes-animation-"+EyeAnimation.values()[i].key());
            }
            c.runOnClient(mc->{var p=screen[0].emotions().draft();EyeClient.preview(actor[0].getUUID(),p,EyeAnimation.SLEEP_CLOSED);var tex=EyeClient.texture(actor[0],GUKO);check(!tex.equals(GUKO),"Native player skin was not replaced by animated copy");var renderer=(net.minecraft.client.renderer.entity.player.PlayerRenderer)mc.getEntityRenderDispatcher().getRenderer(actor[0]);check(renderer.getTextureLocation(actor[0]).equals(tex),"PlayerRenderer texture mixin not active");screen[0].keyPressed(256,0,0);check(!screen[0].emotions().open&&mc.screen==screen[0],"Escape should close only the modal");check(EyeClient.texture(actor[0],GUKO).equals(GUKO)||EyeClient.stored(actor[0].getUUID()).automatic(),"Cancel leaked draft settings");});
            // Exercise the real Save button, local storage and the packet to the integrated server.
            final EyeProfile[] saved=new EyeProfile[1];
            c.runOnClient(mc->{
                click(mc,screen[0],149,74,0);
                click(mc,screen[0],172,153,0);
                var editor=screen[0].emotions();
                check(editor.open&&editor.draft().skinHash().length()==64,"Own skin was not loaded in the editor");
                if(editor.draft().enabled())click(mc,screen[0],13+243,14+159,0);
                click(mc,screen[0],13+397,14+186,0);
                saved[0]=editor.draft();
                click(mc,screen[0],13+420,14+259,0);
                check(!editor.open&&editor.savedNotice(),"Save button did not finish the editor flow");
            });
            c.waitTicks(20);
            world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();check(EyeNetwork.profile(p).equals(saved[0]),"Saved profile did not reach the server");check(p.getPersistentData().contains("MDKExpressionEyes"),"Server profile not persisted");});
            world.getServer().runOnServer(server->{var player=server.getPlayerList().getPlayers().getFirst();player.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inventory,owner)->new net.minecraft.world.inventory.CraftingMenu(id,inventory),Component.translatable("container.crafting")));});
            c.waitForScreen(net.minecraft.client.gui.screens.inventory.CraftingScreen.class);c.waitTicks(6);
            c.runOnClient(mc->{try{
                var field=EyeClient.class.getDeclaredField("CLOCKS");field.setAccessible(true);
                var clock=(EyeAnimationController)((Map<?,?>)field.get(null)).get(mc.player.getUUID());
                check(clock.select(mc.player.tickCount).animation()==EyeAnimation.BUSY_FOCUS,"Opening a vanilla workbench did not start the busy look");
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}});
            world.getServer().runOnServer(server->server.getPlayerList().getPlayers().getFirst().closeContainer());c.waitForScreen(null);
            c.runOnClient(mc->{mc.options.guiScale().set(3);mc.resizeDisplay();mc.setScreen(screen[0]);click(mc,screen[0],149,74,0);check(screen[0].emotions().open,"Scaled Emotions hitbox failed");screen[0].emotions().open(actor[0]);});c.waitTicks(4);shot(c,"eyes-scaled-interface");
            final int[] selected = new int[1];
            c.runOnClient(mc -> {
                bodyRig(mc, actor[0]);
                screen[0].emotions().close();
                selected[0] = BodyClient.flags(mc.player) ^ BodyNetwork.Feature.BREATHING.bit();
                click(mc, screen[0], 149, 74, 0);
            });
            c.waitTicks(4); shot(c, "body-emotions-choice");
            c.runOnClient(mc -> click(mc, screen[0], 320, 149, 0));
            c.waitTicks(3); shot(c, "body-motion-settings");
            c.runOnClient(mc -> {
                screen[0].keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_DOWN, 0, 0);
                screen[0].keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT, 0, 0);
                click(mc, screen[0], 13 + 113, 14 + 199, 0);
            });
            c.waitTicks(3); shot(c, "body-studio-sleep-at-selected-frame");
            c.runOnClient(mc -> {
                screen[0].keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_UP, 0, 0);
                click(mc, screen[0], 13 + 262, 14 + 89, 0);
                click(mc, screen[0], 13 + 375, 14 + 52, 0);
                click(mc, screen[0], 13 + 275, 14 + 259, 0);
                click(mc, screen[0], 13 + 420, 14 + 145, 0);
            });
            c.waitTicks(4); shot(c, "body-camera-settings");
            c.runOnClient(mc -> {
                click(mc, screen[0], 13 + 403, 14 + 259, 0);
                check(!screen[0].emotions().open && screen[0].emotions().savedNotice(), "Body profile did not save through its UI");
            });
            c.waitTicks(12);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                check(player.getPersistentData().getInt("MDKExpressionBody") == selected[0], "Body settings were not delivered to the server");
            });
            c.runOnClient(mc -> {
                check(BodyClient.flags(mc.player) == selected[0], "Server did not return the accepted body preferences");
                check(BodyClient.view().amount() >= 80, "Slider position was not saved");
                mc.setScreen(null);
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            });
            c.waitTicks(10); shot(c, "body-shoulder-camera");
            c.runOnClient(mc -> {
                var old = new com.google.gson.Gson().fromJson(
                        "{\"sway\":true,\"shoulder\":true,\"amount\":54,\"side\":57,\"height\":17,\"distance\":39}",
                        BodyClient.View.class);
                check(old.firstPersonBody() && old.skin3d(), "New appearance defaults must be enabled in existing camera files");
                var original = BodyClient.view();
                mc.setScreen(screen[0]);
                Runnable toggleAppearance = () -> {
                    click(mc, screen[0], 149, 74, 0);
                    click(mc, screen[0], 320, 149, 0);
                    click(mc, screen[0], 13 + 375, 14 + 52, 0);
                    click(mc, screen[0], 13 + 273, 14 + 94, 0);
                    click(mc, screen[0], 13 + 390, 14 + 94, 0);
                    click(mc, screen[0], 13 + 390, 14 + 74, 0);
                    click(mc, screen[0], 13 + 403, 14 + 259, 0);
                };
                toggleAppearance.run();
                var settings = BodyClient.view();
                check(settings.firstPersonBody() != original.firstPersonBody()
                        && settings.skin3d() != original.skin3d() && settings.shoulder() != original.shoulder()
                        && settings.sway() == original.sway(), "Three appearance buttons control independent settings");
                toggleAppearance.run();
                check(BodyClient.view().equals(original), "Resetting these three switches must preserve the rest of the profile");
                mc.setScreen(null);
            });
            BodyCameraClientChecks.run(c, world, enabled -> c.runOnClient(mc -> {
                mc.setScreen(screen[0]);
                click(mc, screen[0], 149, 74, 0);
                click(mc, screen[0], 320, 149, 0);
                click(mc, screen[0], 13 + 375, 14 + 52, 0);
                if (BodyClient.view().sway() != enabled) click(mc, screen[0], 13 + 278, 14 + 74, 0);
                click(mc, screen[0], 13 + 403, 14 + 259, 0);
                check(!screen[0].emotions().open && BodyClient.view().sway() == enabled,
                        "Camera toggle did not save through the real Body editor");
                mc.setScreen(null);
            }));
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_CLIENT_OK: joints, skin overlays, walk/sprint/climb/sleep, weapons, tracked profile and settings UI");
            c.runOnClient(mc->{screen[0].emotions().close();mc.options.guiScale().set(2);mc.resizeDisplay();mc.setScreen(null);mc.level.removeEntity(actor[0].getId(),net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);});
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_EYES_CLIENT_OK: 126 tracks, masks, two skin layers, original texture preserved, renderer mixin, modal input, undo, scale, network round-trip and persistent server save passed");
        }
    }
}
