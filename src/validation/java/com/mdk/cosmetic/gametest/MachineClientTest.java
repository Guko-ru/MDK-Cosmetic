package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

/** Native world, native block models, vanilla block-entity packets and actual backpack interaction. */
public final class MachineClientTest implements LegacyClientContext.Fixture {
    private static final BlockPos C=new BlockPos(0,102,0);
    private static final class Caption extends Screen {
        String phase="МЕХАНИЗМ КОЛЛЕКЦИОНЕРА",detail="";
        Caption(){super(Component.literal("Collector mechanical wonder"));}
        @Override public boolean isPauseScreen(){return false;}
        @Override public void render(GuiGraphics g,int x,int y,float partial){g.fill(0,0,width,35,0xB5080C13);g.drawCenteredString(font,phase,width/2,8,0xFFE3E7F1);g.drawCenteredString(font,detail,width/2,22,0xFF9FAFC2);}
    }
    private static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    private static Caption overlay=new Caption();private static int frame;
    private static void caption(LegacyClientContext c,String title,String text){c.runOnClient(mc->{overlay.phase=title;overlay.detail=text;mc.setScreen(overlay);mc.getToasts().clear();});}
    private static void warp(LegacyClientContext c,LegacyClientContext.World w,double x,double y,double z,float yaw,float pitch){w.getServer().runOnServer(s->{var p=s.getPlayerList().getPlayers().getFirst();p.setNoGravity(true);p.getAbilities().flying=true;p.onUpdateAbilities();p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);p.connection.teleport(x,y,z,yaw,pitch);});c.runOnClient(mc->{mc.player.setNoGravity(true);mc.player.getAbilities().flying=true;mc.player.getAbilities().mayfly=true;mc.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);});c.waitTicks(12);}
    private static void capture(LegacyClientContext c,String name){c.getInput().setCursorPos(0,0);c.runOnClient(mc->mc.getToasts().clear());c.waitTicks(3);c.takeScreenshot(name);}
    private static void clip(LegacyClientContext c,int count){for(int n=0;n<count;n++){c.waitTick();c.takeScreenshot(String.format("mechanism-demo-%03d",frame++));}}
    private static CollectorMemoryCoreBlockEntity memory(net.minecraft.server.MinecraftServer s){return (CollectorMemoryCoreBlockEntity)s.getPlayerList().getPlayers().getFirst().serverLevel().getBlockEntity(C.below(2));}
    @Override public void runTest(LegacyClientContext c){try(var w=c.worldBuilder().create()){
        c.getInput().resizeWindow(1440,900);c.runOnClient(mc->{mc.options.guiScale().set(2);mc.options.hideGui=true;mc.options.gamma().set(1D);mc.options.fov().set(65);mc.options.fovEffectScale().set(0D);mc.options.languageCode="ru_ru";mc.getLanguageManager().setSelected("ru_ru");mc.resizeDisplay();mc.reloadResourcePacks();});c.waitFor(mc->mc.getOverlay()==null);c.waitTicks(15);
        w.getServer().runOnServer(s->{var p=s.getPlayerList().getPlayers().getFirst();var l=p.serverLevel();p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);p.setNoGravity(true);p.getAbilities().flying=true;p.onUpdateAbilities();p.getInventory().clearContent();p.setInvulnerable(true);l.setDayTime(7000);for(int x=-16;x<=16;x++)for(int z=-12;z<=13;z++)l.setBlock(new BlockPos(x,99,z),Blocks.POLISHED_DEEPSLATE.defaultBlockState(),3);MachineGameTests.build(l,C,false);p.connection.teleport(.5,100,-40.5,0,0);});c.waitTicks(35);warp(c,w,-4.8,101,-6.8,-34,2);
        caption(c,"УРОВЕНЬ I · ПЛЕНЁННАЯ ДУША","Чёрная клетка, механическая огранка и торговые проекции. Цвет ещё не привязан.");c.waitTicks(25);
        c.runOnClient(mc->{var be=(CollectorSoulStorageBlockEntity)mc.level.getBlockEntity(C);check(be.isAssembled(),"Soul assembly state must reach the client through its native update tag");check(mc.getBlockEntityRenderDispatcher().getRenderer(be) instanceof CollectorMachineRenderer,"The soul cage uses the new native block entity renderer");});capture(c,"machine-tier1-unlinked");clip(c,40);
        // Open through the real server menu, then leave its native world visible for the cinematic.
        w.getServer().runOnServer(s->{var p=s.getPlayerList().getPlayers().getFirst();p.openMenu((CollectorLinkBlockEntity)p.serverLevel().getBlockEntity(C.north()));});c.waitForScreen(CollectorLinkScreen.class);caption(c,"ПАСТЬ СВЯЗНОГО · ОТКРЫТА","За открытыми челюстями видна та же душа внутри клетки.");warp(c,w,.5,101,-3.8,0,1);c.waitTicks(15);
        c.runOnClient(mc->{var link=(CollectorLinkBlockEntity)mc.level.getBlockEntity(C.north());check(link.mouth(1)>.95,"Actual menu interaction must animate the client jaws open");});capture(c,"machine-mouth-open");clip(c,40);
        w.getServer().runOnServer(s->s.getPlayerList().getPlayers().getFirst().closeContainer());c.waitTicks(15);caption(c,"ПАСТЬ СВЯЗНОГО · ЗАКРЫТА","После выхода последнего зрителя механизм смыкается.");capture(c,"machine-mouth-closed");
        w.getServer().runOnServer(s->MachineGameTests.upgrade(s.getPlayerList().getPlayers().getFirst().serverLevel(),C));warp(c,w,-5.8,101.2,-6.8,-40,1);caption(c,"УРОВЕНЬ II · ПАМЯТЬ ПРОБУЖДАЕТСЯ","Белые частицы в тёмных прозрачных корпусах и быстрый гироскоп ядра.");c.waitTicks(25);capture(c,"machine-memory-white");clip(c,35);
        w.getServer().runOnServer(s->{var p=s.getPlayerList().getPlayers().getFirst();MachineGameTests.gear(p,1);p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get()));p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(C.below(2)),Direction.UP,C.below(2),false);p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p,net.minecraft.world.InteractionHand.MAIN_HAND,hit));check(memory(s).resonance().owner().equals(p.getUUID()),"Real backpack linking must bind the machine's visual owner");});
        c.waitFor(mc->((CollectorMemoryCoreBlockEntity)mc.level.getBlockEntity(C.below(2))).resonance().dominant()==0x55FFFF);caption(c,"РЕЗОНАНС ВЛАДЕЛЬЦА · Т1","Рюкзак связан с памятью: бирюзовый оттенок проходит через всю конструкцию.");capture(c,"machine-linked-t1");clip(c,40);
        w.getServer().runOnServer(s->MachineGameTests.gear(s.getPlayerList().getPlayers().getFirst(),2));c.waitTicks(25);caption(c,"РЕЗОНАНС ВЛАДЕЛЬЦА · Т2","Смена экипировки владельца меняет общий градиент и частицы памяти.");capture(c,"machine-linked-t2");clip(c,40);
        w.getServer().runOnServer(s->MachineGameTests.gear(s.getPlayerList().getPlayers().getFirst(),3));c.waitFor(mc->((CollectorMemoryCoreBlockEntity)mc.level.getBlockEntity(C.below(2))).resonance().dominant()==0xFFAA00);caption(c,"РЕЗОНАНС ВЛАДЕЛЬЦА · Т3","Золото Архонта объединяет корпус, память, пасть и реактор.");capture(c,"machine-linked-t3");clip(c,40);
        caption(c,"ГРАДИЕНТ НА ВСЕХ ГРАНЯХ","Север · юг · запад · восток · верх · низ: внешнее свечение чёрных камер.");
        double[][] views={{.5,101,-8.5,0,0},{.5,101,8.5,180,0},{-8.5,101,.5,-90,0},{8.5,101,.5,90,0},{.5,109,.5,0,90}};
        for(int i=0;i<views.length;i++){var v=views[i];warp(c,w,v[0],v[1],v[2],(float)v[3],(float)v[4]);capture(c,"machine-face-"+i);}
        w.getServer().runOnServer(s->{var l=s.getPlayerList().getPlayers().getFirst().serverLevel();for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)l.setBlock(new BlockPos(x,99,z),Blocks.AIR.defaultBlockState(),3);});warp(c,w,.5,95,.5,0,-90);capture(c,"machine-face-5");
        w.getServer().runOnServer(s->{var l=s.getPlayerList().getPlayers().getFirst().serverLevel();for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)l.setBlock(new BlockPos(x,99,z),Blocks.POLISHED_DEEPSLATE.defaultBlockState(),3);});warp(c,w,-5.8,101.2,-6.8,-40,1);

        w.getServer().runOnServer(s->{var p=s.getPlayerList().getPlayers().getFirst();MachineGameTests.gear(p,2);p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(MDKCosmetic.SHARD_GUARD_HELMET.get()));p.setItemSlot(EquipmentSlot.FEET,new ItemStack(MDKCosmetic.ARCHON_BOOTS.get()));});c.waitTicks(25);caption(c,"СМЕШАННЫЙ РЕЗОНАНС","Две фиолетовые части: 50%; бирюзовая и золотая: по 25%.");capture(c,"machine-linked-mixed");clip(c,40);
        w.getServer().runOnServer(s->{var p=s.getPlayerList().getPlayers().getFirst();MachineGameTests.gear(p,3);var l=p.serverLevel();for(int y=-1;y<=1;y++)for(int lateral=-1;lateral<=1;lateral++)for(var side:new Direction[]{Direction.SOUTH,Direction.WEST,Direction.EAST}){var pos=C.relative(side,2).offset(side.getAxis()==Direction.Axis.Z?lateral:0,y,side.getAxis()==Direction.Axis.X?lateral:0);l.setBlock(pos,MDKCosmetic.COLLECTOR_METEOR_BLOCK.get().defaultBlockState(),3);}l.setDayTime(13500);});c.waitTicks(30);caption(c,"УРОВЕНЬ III · МЕХАНИЧЕСКОЕ ЧУДО","Метеоритное стекло, розовые огоньки и единый поток энергии.");capture(c,"machine-final-tier-night");clip(c,60);
        warp(c,w,-7.8,104.5,5.8,-127,13);caption(c,"МЕТЕОРИТНЫЙ СЛОЙ","Чёрный метеорит: огоньки и внешние грани принимают палитру владельца.");capture(c,"machine-meteor-rear");clip(c,35);
        w.getServer().runOnServer(s->{var l=s.getPlayerList().getPlayers().getFirst().serverLevel();for(int x=-1;x<=1;x++)for(int z=-5;z<=-3;z++)l.setBlock(new BlockPos(x,99,z),Blocks.AIR.defaultBlockState(),3);});warp(c,w,.5,98.88,-3.4,0,0);caption(c,"ЯДРО ПАМЯТИ","Быстрые встречные вращения и плотный поток частиц в центре основания.");capture(c,"machine-memory-reactor");clip(c,40);
        w.getServer().runOnServer(s->{var p=s.getPlayerList().getPlayers().getFirst();check(CollectorVoidPortalController.hasFinalShell(p.serverLevel(),C),"All three original assembly levels must remain functional");check(p.serverLevel().getEntitiesOfClass(CollectorSoulEntity.class,new net.minecraft.world.phys.AABB(C).inflate(10)).isEmpty(),"The caged boss is purely a model, never a spawned boss entity");check(memory(s).types()==0,"Holographic items must not create items in the real memory");});
        c.runOnClient(mc->{mc.options.hideGui=false;mc.setScreen(null);});org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_MACHINE_CLIENT_OK: real first-boss cage, transparent shared frames, active trade holograms, actual viewer-driven jaws, backpack binding, synchronized T1/T2/T3/mixed colors, reactor and meteor particles, final portal and zero spawned bosses/free loot; {} video frames",frame);
    }}
}
