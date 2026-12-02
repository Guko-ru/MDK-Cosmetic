package com.mdk.cosmetic;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Durable observer identity, eye state and palette, independent of the client camera selection. */
public final class CollectorShipViewBlockEntity extends BlockEntity implements CollectorShipMechanism {
    private static final AtomicLong ORDER=new AtomicLong();
    private UUID identity=UUID.randomUUID();
    private long created;
    private int slot;
    private boolean connected;
    private int primary=0xA44DF5,secondary=0xD59BFF;
    private float fromOpen,targetOpen;
    private long openAt=-1;

    public CollectorShipViewBlockEntity(BlockPos at,BlockState state){super(CollectorShipView.ENTITY.get(),at,state);}
    public UUID identity(){return identity;}
    public long createdOrder(){return created;}
    public int slot(){return slot;}
    public void assignSlot(int value){value=Math.clamp(value,0,9);if(value!=slot){slot=value;changed();}}
    public Direction facing(){return getBlockState().getValue(CollectorShipView.FACING);}
    public boolean connected(){return connected;}
    public int primary(){return primary;}
    public int secondary(){return secondary;}
    public boolean active(){return connected&&!CollectorShipMechanismDamage.disabled(this);}
    public String stateKey(){return CollectorShipMechanismDamage.disabled(this) ? CollectorShipMechanismDamage.repairing(this) ? "repairing" : "disabled" : connected ? "observing" : "disconnected";}
    /** The eye lies just in front of the opaque block; values are relative to the memory-core centre. */
    public Vec3 cameraLocal(BlockPos relative){var front=facing();return new Vec3(relative.getX()+front.getStepX()*.62,relative.getY()+.15,relative.getZ()+front.getStepZ()*.62);}

    public float openness(float partial){
        if(CollectorShipMechanismDamage.disabled(this))return 0;
        if(level==null || openAt<0)return active()?1:0;
        float progress=(float)Math.clamp((level.getGameTime()+partial-openAt)/8D,0,1);
        progress=progress*progress*(3-2*progress);
        return Mth.lerp(progress,fromOpen,targetOpen);
    }
    private void retarget(){
        float next=active()?1:0;
        if(next!=targetOpen){fromOpen=openness(0);targetOpen=next;openAt=level==null?-1:level.getGameTime();}
    }
    public void setVisual(boolean powered,int first,int second){
        first&=0xFFFFFF;second&=0xFFFFFF;
        if(connected==powered && primary==first && secondary==second)return;
        connected=powered;primary=first;secondary=second;retarget();changed();
    }
    public void clientTick(){}
    public void serverTick(){
        if(!(level instanceof ServerLevel server))return;
        ensureOrder();CollectorShipMechanismDamage.tick(this);
        if(CollectorShipWorkshop.at(server,worldPosition)==null && connected)setVisual(false,primary,secondary);
    }
    private void ensureOrder(){if(created==0){created=ORDER.updateAndGet(before->Math.max(before+1,System.currentTimeMillis()));setChanged();}}
    @Override public void onLoad(){super.onLoad();if(level!=null&&!level.isClientSide())ensureOrder();}
    private void changed(){setChanged();CollectorResonanceData.sync(this);}
    private void write(CompoundTag tag){
        tag.store("Identity", net.minecraft.core.UUIDUtil.CODEC,identity);tag.putLong("CreatedOrder",created);tag.putInt("Slot",slot);tag.putBoolean("Connected",connected);
        tag.putInt("Primary",primary);tag.putInt("Secondary",secondary);CollectorShipMechanismDamage.writeUpdate(tag,this);
    }
    private void read(CompoundTag tag){
        float previous=openness(0);
        if(tag.read("Identity", net.minecraft.core.UUIDUtil.CODEC).isPresent())identity=tag.read("Identity", net.minecraft.core.UUIDUtil.CODEC).orElse(null);created=Math.max(0,tag.getLongOr("CreatedOrder", 0L));slot=Math.clamp(tag.getIntOr("Slot", 0),0,9);
        connected=tag.getBooleanOr("Connected", false);primary=tag.contains("Primary")?tag.getIntOr("Primary", 0)&0xFFFFFF:0xA44DF5;
        secondary=tag.contains("Secondary")?tag.getIntOr("Secondary", 0)&0xFFFFFF:0xD59BFF;CollectorShipMechanismDamage.readUpdate(tag,this);
        float next=active()?1:0;
        if(next!=targetOpen){fromOpen=previous;targetOpen=next;openAt=level==null?-1:level.getGameTime();}
    }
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
