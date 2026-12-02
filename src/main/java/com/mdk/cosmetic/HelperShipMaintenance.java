package com.mdk.cosmetic;

import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

/** The worker services nearby owned installations; payment always comes from the owner's linked memory. */
public final class HelperShipMaintenance {
    private static final int STRESS_SKILL=91,REPAIR_SKILL=92,TRAVEL_TICKS=10;
    private static final double RANGE=16;
    private static final Map<MinecraftServer,Map<UUID,Session>> SERVERS=new IdentityHashMap<>();
    private HelperShipMaintenance(){}

    private static final class Session {
        final int ownerEntity;
        BlockEntity target;
        boolean repair,paid;
        long arrive,nextScan,lastVisual=Long.MIN_VALUE;
        Session(ServerPlayer player){ownerEntity=player.getId();}
    }
    static {
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event)->{
            if(event.getEntity() instanceof ServerPlayer player)clear(player);
        });
        net.minecraftforge.event.server.ServerStoppedEvent.BUS.addListener((ServerStoppedEvent event)->SERVERS.remove(event.getServer()));
    }

    public static void tick(ServerPlayer player){
        var tag=CollectorHelpers.data(player);
        boolean stress=HelperSkills.has(tag,0,STRESS_SKILL)&&tag.getBooleanOr("WorkerAutoStress", false);
        boolean repair=HelperSkills.has(tag,0,REPAIR_SKILL)&&tag.getBooleanOr("WorkerAutoRepair", false);
        if(!player.isAlive() || player.isSpectator() || !CollectorHelpers.enabled(player,0) || !stress&&!repair
                || CollectorBuildJobs.running(player) || HelperWorker.busy(player)){
            clear(player);return;
        }
        var sessions=SERVERS.computeIfAbsent(player.level().getServer(),unused->new HashMap<>());
        var session=sessions.computeIfAbsent(player.getUUID(),unused->new Session(player));
        if(session.ownerEntity!=player.getId()){
            sessions.remove(player.getUUID());publish(player,null);return;
        }
        long now=player.level().getGameTime();
        if(session.target==null){
            if(now<session.nextScan){if(tag.getBooleanOr("MaintenanceWorking", false))publish(player,null);return;}
            session.nextScan=now+20;
            var memory=funding(player);
            if(memory==null||!hasShard(memory)){publish(player,null);return;}
            var candidates=CollectorShip.maintenanceTargets(player,RANGE);
            var chosen=choose(player,candidates,stress,repair);
            if(chosen==null){publish(player,null);return;}
            session.target=chosen.entity();session.repair=chosen.entity() instanceof CollectorShipMechanism;
            session.paid=false;session.arrive=now+TRAVEL_TICKS;session.lastVisual=now;
            publish(player,chosen.point());return;
        }
        if(session.repair?!repair:!stress){finish(player,session,now);return;}
        if(session.paid && now-session.lastVisual<10)return;
        // This revalidates ownership, dimension, range and block identity after a ship moves or docks.
        if(now<session.arrive && now-session.lastVisual<10)return;
        var target=CollectorShip.maintenanceTargets(player,RANGE).stream().filter(candidate->candidate.entity()==session.target).findFirst().orElse(null);
        if(target==null || session.target.isRemoved()) {finish(player,session,now);return;}
        if(session.repair&&session.paid){
            if(!CollectorShipMechanismDamage.disabled(session.target)||!CollectorShipMechanismDamage.repairing(session.target)){
                finish(player,session,now);return;
            }
            if(now-session.lastVisual>=10){session.lastVisual=now;publish(player,target.point());}
            return;
        }
        if(now<session.arrive){session.lastVisual=now;publish(player,target.point());return;}
        var memory=funding(player);
        if(memory==null){finish(player,session,now);return;}
        if(session.repair){
            if(!CollectorShipMechanismDamage.disabled(session.target)||CollectorShipMechanismDamage.repairing(session.target)){
                finish(player,session,now);return;
            }
            var paid=withdraw(memory,1);
            if(paid.isEmpty()){finish(player,session,now);return;}
            if(!CollectorShipMechanismDamage.startRepair(session.target,player.getUUID())){
                // The withdrawal itself made this exact space in storage; no inventory or free-item fallback.
                memory.deposit(paid);finish(player,session,now);return;
            }
            session.paid=true;session.lastVisual=now;publish(player,target.point());
        }else{
            int stressAmount=recoverableStress(player,session.target);
            var paid=withdraw(memory,Math.min(16,stressAmount));
            if(!paid.isEmpty()){
                if(session.target instanceof CollectorLinkBlockEntity link){link.setItem(2,paid);link.setChanged();}
                else if(session.target instanceof CollectorShipStationBlockEntity console)console.reduceStress(paid.getCount());
            }
            finish(player,session,now);
        }
    }

    private static CollectorShip.MaintenanceTarget choose(ServerPlayer player,List<CollectorShip.MaintenanceTarget> candidates,boolean stress,boolean repair){
        var ordered=candidates.stream().sorted(Comparator.comparingDouble(candidate->candidate.point().distanceToSqr(player.position()))).toList();
        if(stress)for(var target:ordered)if(recoverableStress(player,target.entity())>0)return target;
        if(repair)for(var target:ordered)if(target.entity() instanceof CollectorShipMechanism
                &&CollectorShipMechanismDamage.disabled(target.entity())&&!CollectorShipMechanismDamage.repairing(target.entity()))return target;
        return null;
    }
    private static int recoverableStress(ServerPlayer owner,BlockEntity target){
        if(target instanceof CollectorLinkBlockEntity link) {
            var memory=link.memoryCore();
            return link.isActive() && link.getItem(2).isEmpty() && memory!=null
                    && owner.getUUID().equals(memory.resonance().owner()) ? link.currentStress() : 0;
        }
        if(target instanceof CollectorShipStationBlockEntity console && !console.wrecked() && owner.getUUID().equals(console.owner()))
            return console.currentStress();
        return 0;
    }
    private static CollectorMemoryCoreBlockEntity funding(ServerPlayer owner){
        var backpack=CollectorEquipmentData.backpack(owner);
        if(backpack.isEmpty()||!(backpack.getItem() instanceof CollectorBackpackItem)||!CollectorBackpackData.linked(backpack))return null;
        var memory=CollectorBackpackData.accessibleCore(backpack,owner);
        return memory!=null&&owner.getUUID().equals(memory.resonance().owner())?memory:null;
    }
    private static ItemStack withdraw(CollectorMemoryCoreBlockEntity memory,int amount){
        if(amount<=0)return ItemStack.EMPTY;
        for(int slot=0;slot<memory.types();slot++)if(memory.view(slot).is(MDKCosmetic.POWER_ESSENCE.get()))return memory.withdraw(slot,amount);
        return ItemStack.EMPTY;
    }
    private static boolean hasShard(CollectorMemoryCoreBlockEntity memory){
        for(int slot=0;slot<memory.types();slot++)if(memory.view(slot).is(MDKCosmetic.POWER_ESSENCE.get()))return true;
        return false;
    }
    private static void finish(ServerPlayer player,Session session,long now){
        session.target=null;session.paid=false;session.nextScan=now+10;publish(player,null);
    }
    private static void publish(ServerPlayer player,Vec3 point){
        var tag=CollectorHelpers.data(player);boolean was=tag.getBooleanOr("MaintenanceWorking", false);
        if(point==null){
            if(!was)return;
            tag.putBoolean("MaintenanceWorking",false);tag.remove("MaintenanceX");tag.remove("MaintenanceY");tag.remove("MaintenanceZ");
        }else{
            tag.putBoolean("MaintenanceWorking",true);tag.putDouble("MaintenanceX",point.x);tag.putDouble("MaintenanceY",point.y);tag.putDouble("MaintenanceZ",point.z);
        }
        CollectorHelpers.sync(player);
    }
    public static void clear(ServerPlayer player){
        var sessions=SERVERS.get(player.level().getServer());
        if(sessions!=null){sessions.remove(player.getUUID());if(sessions.isEmpty())SERVERS.remove(player.level().getServer());}
        publish(player,null);
    }
}
