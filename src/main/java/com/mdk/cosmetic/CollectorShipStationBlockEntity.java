package com.mdk.cosmetic;

import com.mdk.cosmetic.platform.RegistryBatch;
import com.mdk.cosmetic.platform.RegistryEntry;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;




/** Small visual state shared by the helm and engine console, including detached ship copies. */

public final class CollectorShipStationBlockEntity extends BlockEntity {

    private static final int FUEL_CAPACITY=16_384;

    public static RegistryEntry<BlockEntityType<?>, BlockEntityType<CollectorShipStationBlockEntity>> TYPE;

    private boolean powered;

    private float steering;

    private int primary = 0xAF61F5, secondary = 0xDCA0FF;

    private double wheelChangedAt = -1;

    private float wheelFrom, wheelTarget;

    private UUID identity=UUID.randomUUID(), owner;

    private final CollectorTransferLink engineLink=new CollectorTransferLink();

    private long fuel;

    private int stress;

    private boolean wrecked, falling;

    private CollectorShipWorld.Hull displayHull;

    private long refreshHullAt;



    public static void register(RegistryBatch<BlockEntityType<?>> registry,

            Supplier<? extends Block> helm, Supplier<? extends Block> control) {

        TYPE = registry.register("collector_ship_station", () -> new BlockEntityType<>(

                CollectorShipStationBlockEntity::new, java.util.Set.of(helm.get(), control.get())));

    }



    public CollectorShipStationBlockEntity(BlockPos pos, BlockState state) {

        super(TYPE.get(), pos, state);

    }



    public boolean powered() { return powered; }

    public int primary() { return primary; }

    public int secondary() { return secondary; }

    public float steering() { return steering; }



    boolean control() { return getBlockState().is(CollectorShip.CONTROL_ITEM.get().getBlock()); }

    UUID identity() { return identity; }

    UUID owner() { return owner; }

    void claim(UUID player) {

        if(control() && owner==null) { owner=player; setChanged(); }

    }

    boolean mayControl(ServerPlayer player) {

        if(owner==null || owner.equals(player.getUUID()))return true;

        var core=remoteMemory();

        return core!=null && core.access().permits(player,CollectorMemoryAccess.ENGINE);

    }

    void bind(CollectorMemoryCoreBlockEntity core,UUID actor) {

        engineLink.bind(core,actor);

        displayHull=null;

        setChanged();

    }

    CollectorShipWorld.Hull displayHull(ServerLevel server) {

        if(displayHull==null || refreshHullAt<=server.getGameTime()){

            displayHull=CollectorShip.displayHull(server,this);

            refreshHullAt=server.getGameTime()+20;

        }

        return displayHull;

    }

    boolean linked() {return engineLink.linked();}

    CollectorMemoryCoreBlockEntity remoteMemory() {

        if(!(level instanceof ServerLevel server) || !engineLink.linked() || owner==null)return null;

        var core=engineLink.followingShip(server.getServer());

        return core!=null && core.access().permitsId(owner,CollectorMemoryAccess.ENGINE) ? core : null;

    }

    long fuel() {return fuel;}

    int deposit(ItemStack stack) {

        if(!stack.is(MDKCosmetic.POWER_ESSENCE.get()))return 0;

        int amount=(int)Math.min(stack.getCount(),Math.max(0,FUEL_CAPACITY-fuel));

        fuel+=amount;

        if(amount>0)setChanged();

        return amount;

    }

    void charge(int amount) {

        if(amount==0)return;

        if(amount<0 || fuel<amount)throw new IllegalArgumentException("Insufficient ship console fuel");

        fuel-=amount;

        setChanged();

    }

    void dropFuel(ServerLevel server) {

        var shard=new ItemStack(MDKCosmetic.POWER_ESSENCE.get());

        while(fuel>0) {

            int amount=(int)Math.min(fuel,shard.getMaxStackSize());

            Block.popResource(server,worldPosition,shard.copyWithCount(amount));

            fuel-=amount;

        }

    }

    int stress() {return stress;}

    void stress(int amount) {

        stress=Math.clamp(amount,0,100);

        setChanged();

    }

    int currentStress() {

        var soul=CollectorShip.stressSource(remoteMemory());

        return Math.min(100,stress+(soul==null ? 0 : soul.getStress()));

    }

    void reduceStress(int amount) {

        int local=Math.min(amount,stress);

        if(local>0)stress(stress-local);

        if(amount>local){

            var soul=CollectorShip.stressSource(remoteMemory());

            if(soul!=null)soul.reduceStress(amount-local);

        }

    }

    boolean wrecked() {return wrecked;}

    boolean falling() {return falling;}

    void wreck(boolean destroyed,boolean dropping) {

        wrecked=destroyed;

        falling=dropping;

        setChanged();

    }



    /** Clock-based easing also works for renderer-owned BE copies which never receive a client ticker. */

    public float wheelAngle(float partial) {

        if (level == null || wheelChangedAt < 0) return wheelTarget;

        double progress = Math.clamp((level.getGameTime() + partial - wheelChangedAt) / 8.0, 0, 1);

        progress = progress * progress * (3 - 2 * progress);

        return wheelFrom + (wheelTarget - wheelFrom) * (float) progress;

    }



    /** Called by the authoritative flight; repeated identical state does not create network packets. */

    public void setVisual(boolean active, float turn, int first, int second) {

        turn = Float.isFinite(turn) ? Math.clamp(turn, -1F, 1F) : 0;

        first &= 0xFFFFFF;

        second &= 0xFFFFFF;

        if (powered == active && Math.abs(steering - turn) < .001F && primary == first && secondary == second) return;

        powered = active;

        steering = turn;

        retargetWheel();

        primary = first;

        secondary = second;

        setChanged();

        CollectorResonanceData.sync(this);

    }



    /** Workshop stations receive their state from the flight rather than a local core scan. */

    public void serverTick() {

        if (level instanceof ServerLevel server && CollectorShipWorkshop.at(server, worldPosition) == null

                && (powered || steering != 0)) setVisual(false, 0, primary, secondary);

    }



    /** No block-entity tick is needed for drawing: wheelAngle uses the level clock and partial tick. */

    public void clientTick() { }



    private void writeVisual(CompoundTag tag) {

        tag.putBoolean("EnginePowered", powered);

        tag.putFloat("Steering", steering);

        tag.putInt("ResonancePrimary", primary);

        tag.putInt("ResonanceSecondary", secondary);

    }



    private void readVisual(CompoundTag tag) {

        powered = tag.getBooleanOr("EnginePowered", false);

        steering = Math.clamp(tag.getFloatOr("Steering", 0F), -1F, 1F);

        if (!Float.isFinite(steering)) steering = 0;

        if (tag.contains("ResonancePrimary")) primary = tag.getIntOr("ResonancePrimary", 0) & 0xFFFFFF;

        if (tag.contains("ResonanceSecondary")) secondary = tag.getIntOr("ResonanceSecondary", 0) & 0xFFFFFF;

        retargetWheel();

    }



    private void retargetWheel() {

        float target = steering * 48;

        if (target != wheelTarget) {

            wheelFrom = wheelAngle(0);

            wheelTarget = target;

            wheelChangedAt = level == null ? -1 : level.getGameTime();

        }

    }



    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider registries = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();


        super.saveAdditional(output);

        writeVisual(tag);

        if(control()) {

            tag.store("ShipIdentity", net.minecraft.core.UUIDUtil.CODEC,identity);

            if(owner!=null)tag.store("ShipOwner", net.minecraft.core.UUIDUtil.CODEC,owner);

            tag.put("EngineLink",engineLink.save());

            tag.putLong("EngineFuel",fuel);

            tag.putInt("EngineStress",stress);

            tag.putBoolean("EngineWrecked",wrecked);

            tag.putBoolean("EngineFalling",falling);

        }

    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }



    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider registries = input.lookup();


        super.loadAdditional(input);

        readVisual(tag);

        if(control()){

            if(tag.read("ShipIdentity", net.minecraft.core.UUIDUtil.CODEC).isPresent())identity=tag.read("ShipIdentity", net.minecraft.core.UUIDUtil.CODEC).orElse(null);

            owner=tag.read("ShipOwner", net.minecraft.core.UUIDUtil.CODEC).isPresent() ? tag.read("ShipOwner", net.minecraft.core.UUIDUtil.CODEC).orElse(null) : null;

            engineLink.load(tag.getCompoundOrEmpty("EngineLink"));

            fuel=Math.max(0,tag.getLongOr("EngineFuel", 0L));

            stress=Math.clamp(tag.getIntOr("EngineStress", 0),0,100);

            wrecked=tag.getBooleanOr("EngineWrecked", false);

            falling=tag.getBooleanOr("EngineFalling", false);

        }

    }



    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {

        var tag = new CompoundTag();

        writeVisual(tag);

        return tag;

    }



    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input, HolderLookup.Provider registries) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);

        readVisual(tag);

    }



    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {

        return ClientboundBlockEntityDataPacket.create(this);

    }



    @Override public void onDataPacket(net.minecraft.network.Connection connection,

            net.minecraft.world.level.storage.ValueInput input, HolderLookup.Provider registries) {

        handleUpdateTag(input, registries);

    }

}

