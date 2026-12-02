package com.mdk.cosmetic;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;

/** One durable repair protocol shared by every ship installation. A broken component never self-heals. */
public final class CollectorShipMechanismDamage {
    public static final int REPAIR_TICKS=100;
    private static final String KEY="ShipMechanismDamage";
    private static boolean registered;
    private CollectorShipMechanismDamage(){}
    public static void register(){
        if(registered)return;registered=true;
        com.mdk.cosmetic.platform.ForgeGameplayEvents.BlockDropsEvent.BUS.addListener((com.mdk.cosmetic.platform.ForgeGameplayEvents.BlockDropsEvent event)->{
            var mechanism=event.getBlockEntity();if(!(mechanism instanceof CollectorShipMechanism))return;
            var tag=mechanism.saveWithoutMetadata(event.getLevel().registryAccess());
            for(var drop:event.getDrops()){var stack=drop.getItem();
                if(stack.getItem() instanceof net.minecraft.world.item.BlockItem block && block.getBlock()==event.getState().getBlock())
                    stack.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA,net.minecraft.world.item.component.TypedEntityData.of(mechanism.getType(), tag.copy()));
            }
        });
    }
    private static CompoundTag data(BlockEntity mechanism){return com.mdk.cosmetic.platform.ForgeBlockData.of(mechanism).getCompoundOrEmpty(KEY);}
    public static boolean disabled(BlockEntity mechanism){return mechanism!=null && data(mechanism).getBooleanOr("Disabled", false);}
    public static boolean repairing(BlockEntity mechanism){return disabled(mechanism) && repairRemaining(mechanism)>0;}
    public static int repairRemaining(BlockEntity mechanism){return mechanism==null?0:Math.clamp(data(mechanism).getIntOr("Repair", 0),0,REPAIR_TICKS);}
    public static void disable(BlockEntity mechanism){
        if(mechanism==null || mechanism.getLevel()==null || mechanism.getLevel().isClientSide() || disabled(mechanism))return;
        var tag=new CompoundTag();tag.putBoolean("Disabled",true);tag.putInt("Repair",0);put(mechanism,tag,true);
        if(mechanism instanceof CollectorShipLadderBlockEntity ladder)ladder.command(0);
        CollectorShipCannon.closeFor(mechanism);
    }
    /** Payment is performed by the caller before this method, including worker assistants. */
    public static boolean startRepair(BlockEntity mechanism,UUID owner){
        if(mechanism==null || !(mechanism.getLevel() instanceof ServerLevel) || !disabled(mechanism) || repairing(mechanism))return false;
        var tag=data(mechanism).copy();tag.putInt("Repair",REPAIR_TICKS);if(owner!=null)tag.store("RepairOwner", net.minecraft.core.UUIDUtil.CODEC,owner);put(mechanism,tag,true);return true;
    }
    /** Returns true whenever the broken component handled the click, without charging repeated clicks. */
    public static boolean useRepair(ServerPlayer actor,BlockEntity mechanism){
        if(!disabled(mechanism))return false;
        if(repairing(mechanism)){actor.displayClientMessage(Component.translatable("screen.mdkcosmetic.ship.repair_in_progress",(repairRemaining(mechanism)+19)/20),true);return true;}
        var stack=actor.getItemInHand(InteractionHand.MAIN_HAND);
        if(!stack.is(MDKCosmetic.POWER_ESSENCE.get())){actor.displayClientMessage(Component.translatable("screen.mdkcosmetic.ship.repair_need_shard"),true);return true;}
        if(startRepair(mechanism,actor.getUUID())){stack.shrink(1);actor.getInventory().setChanged();actor.displayClientMessage(Component.translatable("screen.mdkcosmetic.ship.repair_started"),true);}
        return true;
    }
    public static void tick(BlockEntity mechanism){
        if(!(mechanism.getLevel() instanceof ServerLevel backing) || !disabled(mechanism))return;
        var tag=data(mechanism).copy();int left=repairRemaining(mechanism);
        if(left>0){
            tag.putInt("Repair",--left);if(left==0){tag.putBoolean("Disabled",false);tag.remove("RepairOwner");}
            put(mechanism,tag,left==0 || left%20==0);
        }
        if(left==0 && !disabled(mechanism))return;
        if(backing.getGameTime()%10==0){
            var workshop=CollectorShipWorkshop.at(backing,mechanism.getBlockPos());
            var world=workshop==null?backing:workshop.world();if(world==null)return;
            var point=Vec3.atCenterOf(mechanism.getBlockPos());if(workshop!=null)point=workshop.worldPosition(point);
            world.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE,point.x,point.y+.35,point.z,2,.12,.12,.12,.015);
            world.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,point.x,point.y+.2,point.z,2,.22,.12,.22,.02);
        }
    }
    public static void writeUpdate(CompoundTag update,BlockEntity mechanism){if(com.mdk.cosmetic.platform.ForgeBlockData.of(mechanism).contains(KEY))update.put(KEY,data(mechanism).copy());}
    public static void readUpdate(CompoundTag update,BlockEntity mechanism){
        if((update.get(KEY) instanceof net.minecraft.nbt.CompoundTag)){var tag=update.getCompoundOrEmpty(KEY).copy();tag.putInt("Repair",Math.clamp(tag.getIntOr("Repair", 0),0,REPAIR_TICKS));com.mdk.cosmetic.platform.ForgeBlockData.of(mechanism).put(KEY,tag);}
        else com.mdk.cosmetic.platform.ForgeBlockData.of(mechanism).remove(KEY);
    }
    private static void put(BlockEntity mechanism,CompoundTag state,boolean sync){com.mdk.cosmetic.platform.ForgeBlockData.of(mechanism).put(KEY,state);mechanism.setChanged();if(sync)CollectorResonanceData.sync(mechanism);}
}
