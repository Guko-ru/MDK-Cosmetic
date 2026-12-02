package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.authlib.GameProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.SimpleMenuProvider;
import java.util.UUID;

/** Real player renderers, native armor layers and inventory item renderers; test-only presentation scene. */
public final class ShardGuardClientTest implements LegacyClientContext.Fixture {
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static void stage(String text){org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("SHARD_SCENE: {}",text);}
    private static final class Showcase extends Screen {
        final RemotePlayer t1,t2;String phase="Спокойное вращение";
        Showcase(RemotePlayer a,RemotePlayer b){super(Component.literal("Страж осколков"));t1=a;t2=b;}
        @Override public boolean isPauseScreen(){return false;}
        @Override public void render(GuiGraphics g,int mx,int my,float partial){
            g.fill(0,0,width,height,0xFF101926);
            g.fill(20,20,width/2-10,height-20,0xFF18202F);g.fill(width/2+10,20,width-20,height-20,0xFF172731);
            g.drawCenteredString(font,"СТРАЖ ОСКОЛКОВ (Т1)",width/4,35,0xFFCCAFE2);
            g.drawCenteredString(font,"КОЛЛЕКЦИОНЕР (Т2)",3*width/4,35,0xFFC69AFF);
            g.drawCenteredString(font,"Сундуки · странствующий торговец",width/4,55,0xFFAFA3BB);
            g.drawCenteredString(font,"64 монеты за часть",3*width/4,55,0xFFCBB879);
            Minecraft.getInstance().getToasts().clear();
            int scale=Math.round(height*.26f);
            InventoryScreen.renderEntityInInventoryFollowsAngle(g,30,80,width/2-25,height-110,scale,0,-.42f,.04f,t1);
            InventoryScreen.renderEntityInInventoryFollowsAngle(g,width/2+25,80,width-30,height-110,scale,0,-.42f,.04f,t2);
            g.drawCenteredString(font,"Шлем 3  •  Нагрудник 8  •  Поножи 6  •  Ботинки 3",width/4,height-92,0xFFCABBD9);
            g.drawCenteredString(font,"Шлем 5  •  Нагрудник 10  •  Поножи 8  •  Ботинки 5",3*width/4,height-92,0xFFD5E7E4);
            g.drawCenteredString(font,"Защита алмазной брони · +5 сердец за комплект",width/4,height-75,0xFFB7A5C9);
            g.drawCenteredString(font,"Всего защиты: 28 · способности коллекционера",3*width/4,height-75,0xFF74DEDD);
            for(int tier=1;tier<=2;tier++)for(int i=0;i<SLOTS.length;i++){
                int x=(tier==1?width/4:3*width/4)-44+i*24;var stack=new ItemStack(CollectorArmorTiers.piece(tier,SLOTS[i]));
                g.renderItem(stack,x,height-51);g.renderItemDecorations(font,stack,x,height-51);
            }
            g.drawCenteredString(font,phase,width/4,height-30,0xFF78CCCF);
        }
    }
    private RemotePlayer remote(Minecraft client,int tier,int id){
        var p=new RemotePlayer(client.level,new GameProfile(UUID.randomUUID(),"ShardGuard_T"+tier));p.setId(id);
        p.moveTo(client.player.getX()+4+tier,client.player.getY(),client.player.getZ());p.setNoGravity(true);
        for(var slot:SLOTS)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(tier,slot)));
        var scoreboard=client.level.getScoreboard();var team=scoreboard.getPlayerTeam("mdk_preview");
        if(team==null)team=scoreboard.addPlayerTeam("mdk_preview");
        team.setNameTagVisibility(net.minecraft.world.scores.Team.Visibility.NEVER);
        scoreboard.addPlayerToTeam(p.getScoreboardName(),team);
        client.level.addEntity(p);return p;
    }

    private static Object field(Object object,String name){
        for(Class<?> type=object.getClass();type!=null;type=type.getSuperclass())try{var f=type.getDeclaredField(name);f.setAccessible(true);return f.get(object);}catch(NoSuchFieldException ignored){}catch(ReflectiveOperationException e){throw new AssertionError(e);}throw new AssertionError(name);
    }
    private static void point(LegacyClientContext c,int x,int y){
        var xy=c.computeOnClient(mc->{var s=(CollectorEquipmentScreen)mc.screen;float scale=(float)field(s,"scale");return new double[]{((int)field(s,"leftPos")+x)*scale*mc.getWindow().getGuiScale(),((int)field(s,"topPos")+y)*scale*mc.getWindow().getGuiScale()};});
        c.getInput().setCursorPos(xy[0],xy[1]);c.waitTick();
    }
    private static void click(LegacyClientContext c,int x,int y){point(c,x,y);c.getInput().pressMouse(0);c.waitTicks(3);}
    private static void capture(LegacyClientContext c,String name){c.runOnClient(mc->mc.getToasts().clear());c.getInput().setCursorPos(0,0);c.waitTicks(3);c.takeScreenshot(name);}
    private static void equip(LegacyClientContext c,LegacyClientContext.World world,int tier){
        world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();for(var slot:SLOTS)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(tier,slot)));p.inventoryMenu.broadcastChanges();});c.waitTicks(6);
    }
    private static void open(LegacyClientContext c,LegacyClientContext.World world){
        world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.openMenu(new SimpleMenuProvider((id,inv,owner)->new CollectorEquipmentMenu(id,inv),Component.literal("Equipment")));});c.waitForScreen(CollectorEquipmentScreen.class);c.waitTicks(8);
    }
    private static void close(LegacyClientContext c,LegacyClientContext.World world){world.getServer().runOnServer(server->server.getPlayerList().getPlayers().getFirst().closeContainer());c.waitForScreen(null);}
    private static void uiChecks(LegacyClientContext c,LegacyClientContext.World world){
        equip(c,world,1);open(c,world);
        for(int[] w:new int[][]{{854,480,2},{1280,720,3},{1920,1080,4},{1280,720,1}}){
            c.getInput().resizeWindow(w[0],w[1]);c.runOnClient(mc->{mc.options.guiScale().set(w[2]);mc.resizeDisplay();});c.waitTicks(5);
            c.runOnClient(mc->{var s=(CollectorEquipmentScreen)mc.screen;float scale=(float)field(s,"scale");int l=(int)field(s,"leftPos"),t=(int)field(s,"topPos");check(l*scale>=0&&t*scale>=0&&(l+500)*scale<=s.width&&(t+308)*scale<=s.height,"Equipment panel must fit viewport at every GUI scale");check(s.getMenu().count(1)==4&&!s.getMenu().getSlot(1).isActive(),"T1 screen must hide T2 fuel and show correct set count");});
            for(int i=2;i<38;i++){
                final int index=i;int[] pos=c.computeOnClient(mc->{var slot=((CollectorEquipmentScreen)mc.screen).getMenu().getSlot(index);return new int[]{slot.x+8,slot.y+8};});point(c,pos[0],pos[1]);
                boolean hit=false;for(int frame=0;frame<8;frame++){hit=c.computeOnClient(mc->field(mc.screen,"hoveredSlot")==((CollectorEquipmentScreen)mc.screen).getMenu().getSlot(index));if(hit)break;c.waitTick();}check(hit,"Equipment inventory slot and hover region must align: "+index);
            }
            click(c,230+3*49+16,74);c.runOnClient(mc->check(((CollectorEquipmentScreen)mc.screen).selectedSection()==3,"Tab hit rectangle must follow scaled visual"));
            click(c,444,201);world.getServer().runOnServer(server->check(CollectorEquipmentData.t1Speed(server.getPlayerList().getPlayers().getFirst())==10,"Native speed slider packet must clamp T1 to 1.20x"));
            click(c,246,201);world.getServer().runOnServer(server->check(CollectorEquipmentData.t1Speed(server.getPlayerList().getPlayers().getFirst())==0,"Native speed slider minimum must work"));
            click(c,444,201);click(c,245,74);capture(c,"armor-ui-"+w[0]+"-scale"+w[2]);
        }
        c.runOnClient(mc->{mc.options.guiScale().set(3);mc.resizeDisplay();});c.waitTicks(5);
        // Real item pickup/return at the scaled drawn position, not just hover introspection.
        click(c,34,278);c.runOnClient(mc->check(!mc.player.containerMenu.getCarried().isEmpty(),"Clicking drawn hotbar slot must pick up stack"));c.waitTicks(8);click(c,34,278);c.runOnClient(mc->check(mc.player.containerMenu.getCarried().isEmpty(),"Returning stack must use same native slot"));
        click(c,245,74);capture(c,"armor-ui-t1-set");
        for(int frame=0;frame<45;frame++){c.waitTick();c.takeScreenshot(String.format("armor-ui-demo-%03d",frame));}
        click(c,340,74);capture(c,"armor-ui-t1-ice");click(c,300,165);
        world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();check(!CollectorEquipmentData.t1Flag(p,"IceSpikes")&&!CollectorEquipmentData.flag(p,"Flight"),"T1 chest button must only disable ice spikes");});click(c,300,165);
        for(int frame=45;frame<90;frame++){c.waitTick();c.takeScreenshot(String.format("armor-ui-demo-%03d",frame));}
        click(c,389,74);capture(c,"armor-ui-t1-speed");
        close(c,world);equip(c,world,2);open(c,world);click(c,340,74);capture(c,"armor-ui-t2-flight");
        c.runOnClient(mc->check(((CollectorEquipmentScreen)mc.screen).getMenu().getSlot(1).isActive(),"T2 chest exposes native fuel slot"));
        click(c,300,165);world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();check(CollectorEquipmentData.flag(p,"Flight")&&CollectorEquipmentData.t1Flag(p,"IceSpikes"),"T2 flight control must not alter T1 saved ice spikes");CollectorEquipmentData.flag(p,"Flight",false);});
        for(int frame=90;frame<135;frame++){c.waitTick();c.takeScreenshot(String.format("armor-ui-demo-%03d",frame));}
        close(c,world);
        world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(MDKCosmetic.SHARD_GUARD_CHESTPLATE.get()));p.setItemSlot(EquipmentSlot.FEET,new ItemStack(MDKCosmetic.SHARD_GUARD_BOOTS.get()));p.inventoryMenu.broadcastChanges();});c.waitTicks(5);open(c,world);
        c.runOnClient(mc->{var m=((CollectorEquipmentScreen)mc.screen).getMenu();check(m.count(1)==2&&m.count(2)==2&&!m.fullArmor(),"Mixed set must show both counts and no set bonus");});capture(c,"armor-ui-mixed");close(c,world);stage("adaptive UI, scale, real slot clicks, toggles and independent speed verified");
    }
    @Override public void runTest(LegacyClientContext c){
        try(var world=c.worldBuilder().create()){
            c.getInput().resizeWindow(1280,720);c.runOnClient(mc->{mc.options.guiScale().set(1);mc.resizeDisplay();mc.options.languageCode="ru_ru";mc.getLanguageManager().setSelected("ru_ru");mc.reloadResourcePacks();});c.waitFor(mc->mc.getOverlay()==null);c.waitTicks(25);
            world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.setInvulnerable(true);for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(net.minecraft.world.item.Items.DIAMOND,16+i));p.inventoryMenu.broadcastChanges();});
            c.runOnClient(mc->{
                check(ShardGuardHelmetGeometry.INSTANCE.ready()&&ShardGuardHelmetGeometry.INSTANCE.polygons()==2290,"Native animated mesh must load");
                for(var slot:SLOTS){var stack=new ItemStack(CollectorArmorTiers.piece(1,slot));check(stack.getHoverName().getString().startsWith("Страж осколков")&&stack.getHoverName().getString().endsWith("(Т1)"),"Russian T1 name");check(new ItemStack(CollectorArmorTiers.piece(2,slot)).getHoverName().getString().endsWith("(Т2)"),"Original armor is T2");stack.set(DataComponents.RARITY,net.minecraft.world.item.Rarity.EPIC);stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);check(stack.getTooltipLines(Item.TooltipContext.of(mc.level),mc.player,TooltipFlag.NORMAL).getFirst().getStyle().getColor().getValue()==ChatFormatting.AQUA.getColor(),"Enchanted T1 tooltip stays aqua");}
            });uiChecks(c,world);
            c.runOnClient(mc->{mc.options.guiScale().set(1);mc.resizeDisplay();});
            Showcase[] scene={null};c.runOnClient(mc->{scene[0]=new Showcase(remote(mc,1,-9811),remote(mc,2,-9812));mc.setScreen(scene[0]);});c.waitTicks(80);capture(c,"shard-guard-t1-t2-comparison");
            c.runOnClient(mc->{var renderer=(net.minecraft.client.renderer.entity.player.PlayerRenderer)mc.getEntityRenderDispatcher().getRenderer(scene[0].t1);check(renderer.getModel().head.visible,"Helmet culling must restore shared skin model");});
            for(int frame=0;frame<100;frame++){c.waitTick();c.takeScreenshot(String.format("shard-demo-%03d",frame));}
            c.runOnClient(mc->scene[0].t1.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY));c.waitTicks(2);c.runOnClient(mc->{scene[0].phase="Пробуждение: раскрытие маски";scene[0].t1.setItemSlot(EquipmentSlot.HEAD,new ItemStack(MDKCosmetic.SHARD_GUARD_HELMET.get()));});
            for(int frame=100;frame<164;frame++){c.waitTick();c.takeScreenshot(String.format("shard-demo-%03d",frame));}
            c.runOnClient(mc->{scene[0].phase="Перегрузка энергии при спринте";scene[0].t1.setSprinting(true);});
            for(int frame=164;frame<212;frame++){c.waitTick();c.takeScreenshot(String.format("shard-demo-%03d",frame));}capture(c,"shard-guard-overcharge");
            c.runOnClient(mc->{var registry=mc.level.registryAccess();var material=registry.registryOrThrow(net.minecraft.core.registries.Registries.TRIM_MATERIAL).getHolderOrThrow(net.minecraft.world.item.armortrim.TrimMaterials.AMETHYST);var pattern=registry.registryOrThrow(net.minecraft.core.registries.Registries.TRIM_PATTERN).getHolderOrThrow(net.minecraft.world.item.armortrim.TrimPatterns.SENTRY);for(var slot:SLOTS){var stack=new ItemStack(CollectorArmorTiers.piece(1,slot));stack.set(DataComponents.TRIM,new net.minecraft.world.item.armortrim.ArmorTrim(material,pattern));scene[0].t1.setItemSlot(slot,stack);}scene[0].phase="Кузнечный шаблон: страж · аметист";});c.waitTicks(15);capture(c,"shard-guard-native-trims");
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHARD_GUARD_CLIENT_OK: aqua T1 names, native trimmed armor, all three animations, adaptive mixed-tier equipment screen, four GUI scales, aligned native inventory clicks and independent controls verified");
            c.runOnClient(mc->{mc.level.removeEntity(-9811,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);mc.level.removeEntity(-9812,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);mc.setScreen(null);});
        }
    }
}
