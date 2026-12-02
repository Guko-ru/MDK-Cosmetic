package com.mdk.cosmetic;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A grappling launcher shares the cannon's operator, aiming, damage and cooldown protocol. */
public final class CollectorShipHarpoonBlockEntity extends CollectorShipCannonBlockEntity {
    private UUID projectile,target;
    private Vec3 targetLocal=Vec3.ZERO;
    private double ropeLength;
    private int command;
    private long lastSync;
    public CollectorShipHarpoonBlockEntity(BlockPos at,BlockState state){super(CollectorShipHarpoon.ENTITY.get(),at,state);}
    @Override public String kind(){return "harpoon";}
    public static final double MUZZLE_DISTANCE = 10.4 / 16;
    @Override public boolean seatedOperator(){return true;}
    @Override public Vec3 operatorFeet(BlockPos relative){
        var direction=Vec3.directionFromRotation(0,facing().toYRot()+yaw());
        // The seated player model's pelvis is roughly twelve pixels above the entity's feet.
        return new Vec3(relative.getX(),relative.getY()+(7.75-12)/16-.5,relative.getZ()).subtract(direction.scale(6.0/16));
    }
    @Override public Vec3 localMuzzle(BlockPos relative){return new Vec3(relative.getX(),relative.getY()+.25,relative.getZ()).add(localDirection().scale(MUZZLE_DISTANCE));}
    public UUID linkedShip(){return target;}
    public Vec3 anchorLocal(){return targetLocal;}
    public UUID projectile(){return projectile;}
    public double ropeLength(){return ropeLength;}
    public boolean attached(){return target!=null && projectile!=null;}
    public boolean inFlight(){return projectile!=null;}
    public void command(int direction){command=CollectorShipMechanismDamage.disabled(this)?0:Integer.compare(direction,0);}
    @Override public String stateKey(){
        if(CollectorShipMechanismDamage.disabled(this))return CollectorShipMechanismDamage.repairing(this)?"repairing":"disabled";
        return attached()?command>0?"harpoon_reeling":command<0?"harpoon_slack":"harpoon_attached":inFlight()?"harpoon_flying":super.stateKey();
    }
    @Override public boolean tryFire(boolean manual,ServerPlayer actor){
        if(level==null || level.isClientSide() || !mayUse(actor) || CollectorShipMechanismDamage.disabled(this) || !manual && CollectorShipCannon.isBusy(this))return false;
        if(inFlight()){release();return true;}
        return ready() && CollectorShip.fireHarpoon(level,worldPosition,manual,actor);
    }
    public void launched(UUID id){projectile=id;target=null;command=0;ropeLength=0;sync();}
    public void attach(UUID id,UUID ship,Vec3 local,double distance){
        if(projectile==null || !projectile.equals(id))return;
        target=ship;targetLocal=local;ropeLength=Math.clamp(distance,2,CollectorShipHarpoon.MAX_CHAIN);command=0;sync();
    }
    public void release(){
        var id=projectile;projectile=null;target=null;targetLocal=Vec3.ZERO;ropeLength=0;command=0;sync();
        var world=world();if(id!=null && world!=null && world.getEntity(id) instanceof CollectorHarpoonProjectile hook)hook.discard();
    }
    public void lost(UUID id){if(projectile!=null && projectile.equals(id)){projectile=null;target=null;ropeLength=0;command=0;sync();}}
    private ServerLevel world(){
        if(!(level instanceof ServerLevel backing))return null;
        var workshop=CollectorShipWorkshop.at(backing,worldPosition);return workshop==null?backing:workshop.world();
    }
    @Override public void serverTick(){
        super.serverTick();
        var world=world();if(world==null)return;
        if(CollectorShipMechanismDamage.disabled(this) || !connected()){if(projectile!=null)release();return;}
        if(projectile!=null){
            var hook=world.getEntity(projectile);
            if(!(hook instanceof CollectorHarpoonProjectile) || hook.isRemoved() || target!=null && !CollectorShip.shipActive(world,target)){release();return;}
            if(attached()){
                double before=ropeLength;
                ropeLength=Math.clamp(ropeLength+(command>0?-.13:command<0?.17:0),2,CollectorShipHarpoon.MAX_CHAIN);
                if(before!=ropeLength && world.getGameTime()-lastSync>=4)sync();
            }
        }
    }
    private void sync(){setChanged();if(level!=null){lastSync=level.getGameTime();CollectorResonanceData.sync(this);}}
    private void writeHarpoon(CompoundTag tag){
        if(projectile!=null)tag.store("HarpoonProjectile", net.minecraft.core.UUIDUtil.CODEC,projectile);if(target!=null)tag.store("HarpoonTarget", net.minecraft.core.UUIDUtil.CODEC,target);
        tag.putDouble("HarpoonX",targetLocal.x);tag.putDouble("HarpoonY",targetLocal.y);tag.putDouble("HarpoonZ",targetLocal.z);tag.putDouble("RopeLength",ropeLength);
    }
    private void readHarpoon(CompoundTag tag){
        projectile=tag.read("HarpoonProjectile", net.minecraft.core.UUIDUtil.CODEC).isPresent()?tag.read("HarpoonProjectile", net.minecraft.core.UUIDUtil.CODEC).orElse(null):null;target=tag.read("HarpoonTarget", net.minecraft.core.UUIDUtil.CODEC).isPresent()?tag.read("HarpoonTarget", net.minecraft.core.UUIDUtil.CODEC).orElse(null):null;
        double x=tag.getDoubleOr("HarpoonX", 0D),y=tag.getDoubleOr("HarpoonY", 0D),z=tag.getDoubleOr("HarpoonZ", 0D);
        targetLocal=Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(z)?new Vec3(x,y,z):Vec3.ZERO;
        double length=tag.getDoubleOr("RopeLength", 0D);ropeLength=Double.isFinite(length)?Math.clamp(length,0,CollectorShipHarpoon.MAX_CHAIN):0;command=0;
    }
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider access = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();
super.saveAdditional(output);writeHarpoon(tag);
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider access = input.lookup();
super.loadAdditional(input);readHarpoon(tag);}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider access){var tag=super.getUpdateTag(access);writeHarpoon(tag);return tag;}
    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input){
        HolderLookup.Provider access = input.lookup();
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);super.handleUpdateTag(input);readHarpoon(tag);}
}
