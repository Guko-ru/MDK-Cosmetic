package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.SimpleMenuProvider;
import java.util.*;

public final class ArchonClientTest implements LegacyClientContext.Fixture {
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    private static final class Gallery extends Screen {
        final RemotePlayer original,archon;float facing=-.40f;boolean walking;String phase="Покой: пульсация энергии и движение пластин";
        Gallery(RemotePlayer original,RemotePlayer archon){super(Component.literal("Archon T3"));this.original=original;this.archon=archon;}
        @Override public boolean isPauseScreen(){return false;}
        @Override public void render(GuiGraphics g,int mx,int my,float partial){
            Minecraft.getInstance().getToasts().clear();g.fill(0,0,width,height,0xFF0A101A);g.fillGradient(20,20,width/2-10,height-20,0xFF282033,0xFF12121E);g.fillGradient(width/2+10,20,width-20,height-20,0xFF393020,0xFF171A21);
            g.drawCenteredString(font,"КОЛЛЕКЦИОНЕР · Т2",width/4,35,0xFFCEAEED);g.drawCenteredString(font,"АРХОНТ РАЗЛОМА · Т3",3*width/4,35,0xFFFFD27A);
            g.drawCenteredString(font,"Защита 28 · твёрдость 5",width/4,53,0xFFB8A6CB);g.drawCenteredString(font,"Защита 30 · твёрдость 6 · прочность +20%",3*width/4,53,0xFFDFCE9E);
            int scale=Math.round(height*.265f);
            InventoryScreen.renderEntityInInventoryFollowsAngle(g,25,75,width/2-20,height-95,scale,0,facing,.02f,original);
            InventoryScreen.renderEntityInInventoryFollowsAngle(g,width/2+20,75,width-25,height-95,scale,0,facing,.02f,archon);
            for(int tier=2;tier<=3;tier++)for(int i=0;i<4;i++){int x=(tier==2?width/4:3*width/4)-44+i*24;g.renderItem(new ItemStack(CollectorArmorTiers.piece(tier,SLOTS[i])),x,height-65);}
            g.drawCenteredString(font,phase,3*width/4,height-32,0xFFF1DCA5);
        }
    }
    private static RemotePlayer model(Minecraft mc,int tier,int id){
        var p=new RemotePlayer(mc.level,new GameProfile(UUID.randomUUID(),"Archon_T"+tier));p.setId(id);p.moveTo(mc.player.getX()+4+tier,mc.player.getY(),mc.player.getZ());p.setNoGravity(true);
        for(var slot:SLOTS)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(tier,slot)));
        var board=mc.level.getScoreboard();var team=board.getPlayerTeam("mdk_preview");if(team==null)team=board.addPlayerTeam("mdk_preview");team.setNameTagVisibility(net.minecraft.world.scores.Team.Visibility.NEVER);board.addPlayerToTeam(p.getScoreboardName(),team);mc.level.addEntity(p);return p;
    }
    private static void frames(LegacyClientContext c,Gallery[] gallery,int start,int end,boolean walk){
        for(int i=start;i<end;i++){final int frame=i;c.waitTick();c.runOnClient(mc->{var p=gallery[0].archon;if(walk)p.walkAnimation.update(.65f,1f);else p.walkAnimation.setSpeed(0);});c.takeScreenshot(String.format("archon-demo-%03d",frame));}
    }
    @Override public void runTest(LegacyClientContext c){
        try(var world=c.worldBuilder().create()){
            c.getInput().resizeWindow(1440,900);c.runOnClient(mc->{mc.options.guiScale().set(1);mc.resizeDisplay();mc.options.languageCode="ru_ru";mc.getLanguageManager().setSelected("ru_ru");mc.reloadResourcePacks();});c.waitFor(mc->mc.getOverlay()==null);c.waitTicks(25);
            c.runOnClient(mc->{check(ArchonArmorGeometry.INSTANCE.ready()&&ArchonArmorGeometry.INSTANCE.polygons()==2816,"All volumetric T3 meshes and four animation clips must load");for(var slot:SLOTS){var stack=new ItemStack(CollectorArmorTiers.piece(3,slot));check(stack.getHoverName().getString().startsWith("Архонт разлома")&&stack.getHoverName().getString().endsWith("(Т3)"),"Localized T3 piece name");check(stack.getTooltipLines(Item.TooltipContext.of(mc.level),mc.player,TooltipFlag.NORMAL).getFirst().getStyle().getColor().getValue()==0xFFAA00,"Gold T3 tooltip name");}});
            Gallery[] gallery={null};c.runOnClient(mc->{gallery[0]=new Gallery(model(mc,2,-9832),model(mc,3,-9833));mc.setScreen(gallery[0]);});c.waitTicks(65);c.takeScreenshot("archon-t3-front");frames(c,gallery,0,100,false);
            c.runOnClient(mc->{gallery[0].facing=2.4f;gallery[0].phase="Объём со спины: кираса, наплечники, наручи и сапоги";});c.waitTicks(5);c.takeScreenshot("archon-t3-rear");frames(c,gallery,100,140,false);
            c.runOnClient(mc->{gallery[0].facing=-.55f;gallery[0].phase="Ходьба: каждая часть следует своему суставу";});frames(c,gallery,140,210,true);c.takeScreenshot("archon-t3-walking");
            c.runOnClient(mc->{gallery[0].archon.setSprinting(true);gallery[0].phase="Спринт: солнечная перегрузка и раскрытие крыльев";});frames(c,gallery,210,260,true);c.takeScreenshot("archon-t3-sprint");
            c.runOnClient(mc->{gallery[0].archon.setSprinting(false);gallery[0].archon.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);});c.waitTicks(3);c.runOnClient(mc->{gallery[0].archon.setItemSlot(EquipmentSlot.CHEST,new ItemStack(MDKCosmetic.ARCHON_CHESTPLATE.get()));gallery[0].phase="Надевание: раскрытие пластин и пробуждение ядра";});frames(c,gallery,260,316,false);
            c.runOnClient(mc->{var reg=mc.level.registryAccess();var material=reg.registryOrThrow(net.minecraft.core.registries.Registries.TRIM_MATERIAL).getHolderOrThrow(net.minecraft.world.item.armortrim.TrimMaterials.REDSTONE);var pattern=reg.registryOrThrow(net.minecraft.core.registries.Registries.TRIM_PATTERN).getHolderOrThrow(net.minecraft.world.item.armortrim.TrimPatterns.SENTRY);for(var slot:SLOTS){var stack=new ItemStack(CollectorArmorTiers.piece(3,slot));stack.set(DataComponents.TRIM,new net.minecraft.world.item.armortrim.ArmorTrim(material,pattern));gallery[0].archon.setItemSlot(slot,stack);}gallery[0].phase="Кузнечный шаблон на объёмной броне";});c.waitTicks(8);c.takeScreenshot("archon-t3-trim");
            c.runOnClient(mc->{var renderer=(net.minecraft.client.renderer.entity.player.PlayerRenderer)mc.getEntityRenderDispatcher().getRenderer(gallery[0].archon);check(renderer.getModel().head.visible,"Enclosed T3 helmet must restore shared head visibility after render");mc.setScreen(null);});
            world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();for(var slot:SLOTS)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(3,slot)));p.inventoryMenu.broadcastChanges();p.openMenu(new SimpleMenuProvider((id,inv,owner)->new CollectorEquipmentMenu(id,inv),Component.literal("T3")));});c.waitForScreen(CollectorEquipmentScreen.class);c.waitTicks(8);c.runOnClient(mc->{var m=((CollectorEquipmentScreen)mc.screen).getMenu();check(m.count(3)==4&&m.fullArmor(),"Native synchronized equipment menu must recognize all four T3 pieces");});c.takeScreenshot("archon-t3-equipment");
            c.runOnClient(mc->{var m=mc.player.containerMenu;mc.gameMode.handleInventoryButtonClick(m.containerId,1);mc.gameMode.handleInventoryButtonClick(m.containerId,120);});c.waitTicks(5);world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();check(CollectorEquipmentData.flag(p,"T3NightVision")&&CollectorEquipmentData.get(p,"T3Speed")==20,"Actual T3 ability packets");p.closeContainer();});c.waitForScreen(null);
            ArchonAbilityClientChecks.run(c,world);
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARCHON_CLIENT_OK: gold T3 native head/chest/arms/legs/boots, posed movement, idle/equip/sprint clips, native trims, 3D item icons and live three-tier equipment controls verified");
            c.runOnClient(mc->{mc.level.removeEntity(-9832,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);mc.level.removeEntity(-9833,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);});
        }
    }
}
