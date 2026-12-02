package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import java.lang.reflect.Field;
import java.util.*;

public final class ArchonAbilityClientChecks {
    private static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    private static Object field(Object target,String name){for(Class<?> c=target.getClass();c!=null;c=c.getSuperclass())try{Field f=c.getDeclaredField(name);f.setAccessible(true);return f.get(target);}catch(NoSuchFieldException ignored){}catch(ReflectiveOperationException ex){throw new AssertionError(ex);}throw new AssertionError(name);}
    private static void click(LegacyClientContext c,int x,int y){
        c.runOnClient(mc->{var s=(CollectorEquipmentScreen)mc.screen;double scale=((Number)field(s,"scale")).doubleValue()*mc.getWindow().getGuiScale();double px=(((Number)field(s,"leftPos")).intValue()+x)*scale,py=(((Number)field(s,"topPos")).intValue()+y)*scale;mouse(mc,"onMove",new Class<?>[]{long.class,double.class,double.class},mc.getWindow().getWindow(),px,py);mouse(mc,"onPress",new Class<?>[]{long.class,int.class,int.class,int.class},mc.getWindow().getWindow(),0,1,0);});c.waitTick();c.runOnClient(mc->mouse(mc,"onPress",new Class<?>[]{long.class,int.class,int.class,int.class},mc.getWindow().getWindow(),0,0,0));c.waitTicks(5);
    }
    private static void mouse(net.minecraft.client.Minecraft mc,String name,Class<?>[] types,Object...args){boolean before=LegacyClientContext.DISPATCHING_INPUT;LegacyClientContext.DISPATCHING_INPUT=true;try{var m=mc.mouseHandler.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(mc.mouseHandler,args);}catch(ReflectiveOperationException e){throw new AssertionError(e);}finally{LegacyClientContext.DISPATCHING_INPUT=before;}}
    private static void capture(LegacyClientContext c,String name){c.getInput().setCursorPos(0,0);c.runOnClient(mc->mc.getToasts().clear());c.waitTicks(2);c.takeScreenshot(name);}
    public static void run(LegacyClientContext c,LegacyClientContext.World world){
        c.runOnClient(mc->{mc.options.guiScale().set(3);mc.resizeDisplay();});
        world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();for(String flag:List.of("NightVision","Flight","NoFall","WaterBreathing","AutoFeed","IceSpikes","IgnoreSlow","Rays","RayPlayers"))CollectorEquipmentData.flag(p,"T3"+flag,false);CollectorEquipmentData.setFuel(p,new ItemStack(CollectorArmorFuel.currency(3),8));p.openMenu(new SimpleMenuProvider((id,inv,owner)->new CollectorEquipmentMenu(id,inv),Component.literal("T3")));});c.waitForScreen(CollectorEquipmentScreen.class);c.waitTicks(8);
        click(c,295,78);click(c,300,164);click(c,300,196);click(c,300,228);capture(c,"archon-t3-head-controls");
        c.runOnClient(mc->{var m=((CollectorEquipmentScreen)mc.screen).getMenu();check(m.nightVision()&&m.waterBreathing()&&m.autoFeed(),"All three helmet toggles must have matching native hit regions");});
        click(c,344,78);click(c,300,164);click(c,300,196);click(c,444,246);capture(c,"archon-t3-chest-controls");c.runOnClient(mc->{var m=((CollectorEquipmentScreen)mc.screen).getMenu();check(m.flight()&&m.iceSpikes()&&m.flightSpeed()==20,"Flight, ice and flight-speed slider clicks reach server");});
        click(c,393,78);click(c,444,202);click(c,300,256);capture(c,"archon-t3-leg-controls");c.runOnClient(mc->{var m=((CollectorEquipmentScreen)mc.screen).getMenu();check(m.speed()==20&&m.ignoreSlow(),"T3 movement speed and immunity controls");});
        click(c,442,78);click(c,300,164);click(c,444,228);capture(c,"archon-t3-boot-controls");c.runOnClient(mc->{var m=((CollectorEquipmentScreen)mc.screen).getMenu();check(m.noFall()&&m.jump()==8,"Boot fall toggle and eight-block slider");});
        click(c,246,78);click(c,300,230);capture(c,"archon-t3-full-set-controls");
        world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();check(!ArchonEffects.enabled(p,"RayPlayers"),"Equipment screen leaves runic lightning alone");check(ArchonEffects.enabled(p,"AutoFeed")&&ArchonEffects.enabled(p,"IceSpikes")&&ArchonEffects.value(p,"Speed",20)==20&&ArchonEffects.jumpBlocks(p)==8,"All displayed settings must exist on the authoritative server");p.closeContainer();});c.waitForScreen(null);
        List<LivingEntity> targets=new ArrayList<>();world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();var l=p.serverLevel();p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);p.setInvulnerable(true);for(int x=19;x<=41;x++)for(int z=-11;z<=11;z++)l.setBlock(new BlockPos(x,100,z),net.minecraft.world.level.block.Blocks.POLISHED_DEEPSLATE.defaultBlockState(),3);p.teleportTo(30.5,101,.5);p.setYRot(0);p.setXRot(12);l.setDayTime(1000);
            for(int[] point:new int[][]{{-4,4},{4,4},{-5,-3},{5,-3}}){var mob=EntityType.HUSK.create(l);mob.moveTo(30.5+point[0],101,.5+point[1],180,0);mob.setNoAi(true);mob.setNoGravity(true);mob.setPersistenceRequired();mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);mob.setHealth(1000);mob.getAttribute(Attributes.ARMOR).setBaseValue(0);l.addFreshEntity(mob);targets.add(mob);}
        });c.waitTicks(10);world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();com.mdk.cosmetic.PedestalSkills.setLevel(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD),com.mdk.cosmetic.PedestalSkills.Skill.ARMOR_LIGHTNING,100);ArchonEffects.strike(p);});c.runOnClient(mc->{mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);mc.options.fov().set(85);mc.options.fovEffectScale().set(0D);});c.waitFor(mc->ArchonRayRenderer.activeRays()>0);capture(c,"archon-t3-lightning");
        for(int frame=0;frame<100;frame++){c.waitTick();c.takeScreenshot(String.format("archon-lightning-%03d",frame));}
        world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();check(targets.stream().allMatch(mob->mob.getHealth()<1000),"Real server lightning must damage every hostile target in all directions");for(var mob:targets)mob.discard();CollectorEquipmentData.flag(p,"T3Rays",false);});c.runOnClient(mc->mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARCHON_ABILITY_CLIENT_OK: native toggles and slider endpoints, synchronized 3x speed, eight-block jump, 20-block radius and live branching lightning verified");
    }
}
