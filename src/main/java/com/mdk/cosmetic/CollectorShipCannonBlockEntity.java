package com.mdk.cosmetic;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Persistent gun state; aiming, stress payment and all shots are decided by the server. */
public class CollectorShipCannonBlockEntity extends BlockEntity implements CollectorShipMechanism {
    private static final AtomicLong ORDER=new AtomicLong();
    private UUID identity=UUID.randomUUID(),owner;
    private long created;
    private int slot,cooldown,shotSequence,shotTicks;
    private float yaw,pitch,targetYaw,targetPitch,fromYaw,fromPitch;
    private long aimAt=-1,recoilAt=-100;
    private boolean connected;
    private int primary=0xAD63ED,secondary=0xDDA9FF;

    public CollectorShipCannonBlockEntity(BlockPos at,BlockState state){this(CollectorShipCannon.ENTITY.get(),at,state);}
    protected CollectorShipCannonBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type,BlockPos at,BlockState state){super(type,at,state);}
    public String kind(){return "cannon";}
    public boolean seatedOperator(){return false;}
    public Vec3 operatorFeet(BlockPos relative){
        var forward=localDirection().multiply(1,0,1).normalize();
        return new Vec3(relative.getX(),relative.getY()-.5,relative.getZ()).subtract(forward.scale(1.15));
    }
    public UUID identity(){return identity;}
    public long createdOrder(){return created;}
    public int slot(){return slot;}
    public void assignSlot(int value){value=Math.clamp(value,0,9);if(value!=slot){slot=value;changed();}}
    public Direction facing(){return getBlockState().getValue(CollectorShipCannon.FACING);}
    public boolean connected(){return connected && !CollectorShipMechanismDamage.disabled(this);}
    public int primary(){return primary;}
    public int secondary(){return secondary;}
    public int cooldownRemaining(){return cooldown;}
    public boolean ready(){return connected && cooldown==0 && !CollectorShipMechanismDamage.disabled(this);}
    public String stateKey(){return CollectorShipMechanismDamage.disabled(this) ? CollectorShipMechanismDamage.repairing(this)?"repairing":"disabled" : CollectorShipCannon.isBusy(this)?"occupied" : !connected ? "disconnected" : cooldown>0 ? "reloading" : "ready";}
    public float yaw(){return yaw;}
    public float pitch(){return pitch;}
    public float yaw(float partial){return level!=null && level.isClientSide() && aimAt>=0 ? Mth.lerp((float)Math.clamp((level.getGameTime()+partial-aimAt)/3D,0,1),fromYaw,yaw) : yaw;}
    public float pitch(float partial){if(CollectorShipMechanismDamage.disabled(this))return -35;return level!=null && level.isClientSide() && aimAt>=0 ? Mth.lerp((float)Math.clamp((level.getGameTime()+partial-aimAt)/3D,0,1),fromPitch,pitch) : pitch;}
    public float recoil(float partial){
        if(level==null)return 0;
        float progress=(float)Math.clamp((level.getGameTime()+partial-recoilAt)/10D,0,1);
        return (1-progress)*(1-progress);
    }
    public void setOwner(UUID value){ensureOrder();owner=value;changed();}
    public boolean mayUse(ServerPlayer actor){return owner==null || owner.equals(actor.getUUID()) || actor.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);}
    public void aim(float horizontal,float vertical){
        if(CollectorShipMechanismDamage.disabled(this) || !Float.isFinite(horizontal)||!Float.isFinite(vertical))return;
        targetYaw=Math.clamp(horizontal,-90,90);targetPitch=Math.clamp(vertical,-15,45);
        setChanged();
    }
    public void setVisual(boolean value,int first,int second){
        first&=0xFFFFFF;second&=0xFFFFFF;
        if(connected==value && primary==first && secondary==second)return;
        connected=value;primary=first;secondary=second;changed();
    }
    public boolean tryFire(boolean manual,ServerPlayer actor){
        if(level==null || level.isClientSide() || !mayUse(actor) || !ready() || !manual && CollectorShipCannon.isBusy(this))return false;
        return CollectorShip.fireCannon(level,worldPosition,manual,actor);
    }
    public boolean fireIfReady(boolean manual,ServerPlayer actor){return tryFire(manual,actor);}
    public void markFired(){
        cooldown=Math.max(1,CollectorGameSettings.cannonCooldown(level));
        shotSequence++;shotTicks=10;recoilAt=level==null ? -100 : level.getGameTime();changed();
    }
    public Vec3 localDirection(){return Vec3.directionFromRotation(-pitch,facing().toYRot()+yaw).normalize();}
    /** Relative block positions are relative to the core centre, as in every detached ship mesh. */
    public Vec3 localMuzzle(BlockPos relative){return new Vec3(relative.getX(),relative.getY()+.25,relative.getZ()).add(localDirection().scale(1.25));}
    public void clientTick(){}
    public void serverTick(){
        if(!(level instanceof ServerLevel server))return;
        CollectorShipMechanismDamage.tick(this);
        ensureOrder();
        boolean moved=Math.abs(targetYaw-yaw)>.001F || Math.abs(targetPitch-pitch)>.001F;
        if(!CollectorShipMechanismDamage.disabled(this)){yaw=Mth.approach(yaw,targetYaw,4F);pitch=Mth.approach(pitch,targetPitch,3F);}
        if(cooldown>0){cooldown--;setChanged();}
        if(shotTicks>0){shotTicks--;setChanged();}
        if(CollectorShipWorkshop.at(server,worldPosition)==null && connected){connected=false;changed();}
        if(moved || cooldown>0 && cooldown%20==0 || cooldown==0 && server.getGameTime()%20==0)changed();
    }
    private void ensureOrder(){if(created==0){created=ORDER.updateAndGet(before->Math.max(before+1,System.currentTimeMillis()));setChanged();}}
    @Override public void onLoad(){super.onLoad();if(level!=null&&!level.isClientSide())ensureOrder();}
    private void changed(){setChanged();CollectorResonanceData.sync(this);}
    private void write(CompoundTag tag){
        tag.store("Identity", net.minecraft.core.UUIDUtil.CODEC,identity);if(owner!=null)tag.store("Owner", net.minecraft.core.UUIDUtil.CODEC,owner);tag.putLong("CreatedOrder",created);
        tag.putInt("Slot",slot);tag.putFloat("Yaw",yaw);tag.putFloat("Pitch",pitch);tag.putFloat("TargetYaw",targetYaw);tag.putFloat("TargetPitch",targetPitch);
        tag.putInt("Cooldown",cooldown);tag.putInt("ShotSequence",shotSequence);tag.putInt("ShotTicks",shotTicks);
        tag.putBoolean("Connected",connected);tag.putInt("Primary",primary);tag.putInt("Secondary",secondary);
        CollectorShipMechanismDamage.writeUpdate(tag,this);
    }
    private void read(CompoundTag tag){
        CollectorShipMechanismDamage.readUpdate(tag,this);
        float previousYaw=yaw(0),previousPitch=pitch(0);
        if(tag.read("Identity", net.minecraft.core.UUIDUtil.CODEC).isPresent())identity=tag.read("Identity", net.minecraft.core.UUIDUtil.CODEC).orElse(null);owner=tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent()?tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null):null;
        created=Math.max(0,tag.getLongOr("CreatedOrder", 0L));slot=Math.clamp(tag.getIntOr("Slot", 0),0,9);
        yaw=finite(tag.getFloatOr("Yaw", 0F),-90,90);pitch=finite(tag.getFloatOr("Pitch", 0F),-15,45);
        targetYaw=tag.contains("TargetYaw")?finite(tag.getFloatOr("TargetYaw", 0F),-90,90):yaw;
        targetPitch=tag.contains("TargetPitch")?finite(tag.getFloatOr("TargetPitch", 0F),-15,45):pitch;
        cooldown=Math.max(0,tag.getIntOr("Cooldown", 0));
        int sequence=tag.getIntOr("ShotSequence", 0);shotTicks=Math.clamp(tag.getIntOr("ShotTicks", 0),0,10);
        if(level!=null && sequence!=shotSequence && shotTicks>0)recoilAt=level.getGameTime()-(10-shotTicks);
        shotSequence=sequence;connected=tag.getBooleanOr("Connected", false);
        primary=tag.contains("Primary")?tag.getIntOr("Primary", 0)&0xFFFFFF:0xAD63ED;secondary=tag.contains("Secondary")?tag.getIntOr("Secondary", 0)&0xFFFFFF:0xDDA9FF;
        if(level!=null && level.isClientSide()){fromYaw=previousYaw;fromPitch=previousPitch;aimAt=level.getGameTime();}
    }
    private static float finite(float value,float min,float max){return Float.isFinite(value)?Math.clamp(value,min,max):0;}
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider access = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();
super.saveAdditional(output);write(tag);
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider access = input.lookup();
super.loadAdditional(input);read(tag);}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider access){var tag=new CompoundTag();write(tag);return tag;}
    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input,HolderLookup.Provider access){
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);read(tag);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.world.level.storage.ValueInput input,HolderLookup.Provider access){handleUpdateTag(input,access);}
}
