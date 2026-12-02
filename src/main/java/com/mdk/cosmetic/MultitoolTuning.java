package com.mdk.cosmetic;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;

@EventBusSubscriber(modid=MDKCosmetic.MOD_ID)
public final class MultitoolTuning {
    public static final int SCAN = 10, DRILL = 20;
    private static final int[] RANKS = {0,1,25,50,100};
    private static final int[] PERIODS = {0,200,100,50,20};
    private static final double[] SPEEDS = {1,1.25,1.5,2,3};
    private MultitoolTuning() {}
    public static int unlock(int mode) { return RANKS[mode]; }
    public static int period(int mode) { return PERIODS[mode]; }
    public static double speed(int mode) { return SPEEDS[mode]; }
    public static int rank(ItemStack stack,int setting) {
        return PedestalSkills.level(stack,setting==SCAN?PedestalSkills.Skill.GEO_SCAN:PedestalSkills.Skill.DRILL_SPEED);
    }
    public static int mode(ItemStack stack,int setting) {
        var data=stack.get(DataComponents.CUSTOM_DATA);
        if(data==null) return 0;
        int value=data.copyTag().getByteOr(setting==SCAN?"SurveyCadence":"DrillPace", (byte)0);
        if(value<1 || value>=RANKS.length || rank(stack,setting)<RANKS[value]) return 0;
        return value;
    }
    static boolean set(ItemStack stack,int key) {
        int setting=key>=DRILL?DRILL:SCAN, value=key-setting;
        if(!PedestalSkills.isTool(stack) || value<0 || value>=RANKS.length || rank(stack,setting)<RANKS[value]) return false;
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.putByte(setting==SCAN?"SurveyCadence":"DrillPace",(byte)value));
        return true;
    }
    @SubscribeEvent public static void mining(PlayerEvent.BreakSpeed e) {
        var tool=e.getEntity().getMainHandItem();
        if (!PedestalSkills.isTool(tool) || tool.getDestroySpeed(e.getState())<=1) return;
        e.setNewSpeed((float)(e.getNewSpeed()*speed(mode(tool,DRILL))));
    }
    @SubscribeEvent public static void autoScan(PlayerTickEvent.Post e) {
        if (!(e.player() instanceof ServerPlayer p) || p.isSpectator() || !p.isAlive() || p.tickCount%10!=0) return;
        var stack=p.getMainHandItem();
        if(!PedestalSkills.isTool(stack)) return;
        int mode=mode(stack,SCAN);
        if(mode>0) MultitoolGeology.scan(p,rank(stack,SCAN),period(mode),true);
    }
}
