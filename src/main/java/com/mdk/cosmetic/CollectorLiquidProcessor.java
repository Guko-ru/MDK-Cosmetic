package com.mdk.cosmetic;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A producer presses one raw ingredient into a complete dose carried through the pipe network. */
public final class CollectorLiquidProcessor extends BaseContainerBlockEntity implements WorldlyContainer {
    public static final int RAW = 0, FUEL = 1, SLOTS = 2;
    public static final int STOPPED = 0, WORKING = 1, STRUCTURE = 2, SOURCE = 3, DESTINATION = 4, FUEL_REQUIRED = 6;
    private static final int[] INSERT = {RAW, FUEL};
    private static final int WORK_TICKS = CollectorExtractor.STEP_TICKS * Math.ceilDiv(
            CollectorExtractor.transferTicks(CollectorExtractCatalog.YIELD), CollectorExtractor.STEP_TICKS);
    private NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private boolean running, powered;
    private int status, fuel, tanks;
    private int activeTicks, viewers, speedLevel = 1;
    int speedLevel() { return speedLevel; }
    boolean upgrade(Player player) {
        if (!CollectorMachineSpeed.buy(player, speedLevel)) return false;
        speedLevel++;
        setChanged();
        return true;
    }

    CollectorLiquidProcessor(BlockPos pos, BlockState state) {
        super(CollectorEssenceIndustry.PROCESSOR_BE.get(), pos, state);
    }

    public boolean wood() { return getBlockState().is(CollectorEssenceIndustry.WOOD_PRESS.get()); }
    public static boolean accepts(boolean wood, ItemStack stack) {
        var liquid = CollectorExtractCatalog.fromItem(stack.getItem());
        return liquid != null && (wood ? CollectorExtractCatalog.wooden(liquid.id()) : CollectorExtractCatalog.botanical(liquid.id()));
    }
    public static boolean shell(int x, int y, int z, boolean wood) {
        return y == 0 || y == 2 || Math.abs(x) == 1 || z == 0 || z == (wood ? 3 : 2);
    }
    static CollectorLiquidProcessor at(ServerLevel level, BlockPos part) {
        for (BlockPos candidate : BlockPos.betweenClosed(part.offset(-3, -2, -3), part.offset(3, 0, 3))) {
            if (!level.hasChunkAt(candidate) || !(level.getBlockEntity(candidate) instanceof CollectorLiquidProcessor press)) continue;
            if (press.contains(part) && press.contacts(level) != null) return press;
        }
        return null;
    }

    private Direction front() { return getBlockState().getValue(HorizontalDirectionalBlock.FACING); }
    private BlockPos cell(int x, int y, int z) {
        return worldPosition.above(y).relative(front().getClockWise(), x).relative(front().getOpposite(), z);
    }
    private int back() { return wood() ? 3 : 2; }
    private boolean contains(BlockPos pos) {
        boolean wooden = wood();
        for (int y = 0; y <= 2; y++) for (int z = 0; z <= back(); z++) for (int x = -1; x <= 1; x++) {
            if (shell(x, y, z, wooden) && cell(x, y, z).equals(pos)) return true;
        }
        return false;
    }

    private Map<BlockPos, BlockPos> contacts(ServerLevel level) {
        var ports = new LinkedHashMap<BlockPos, BlockPos>();
        boolean wooden = wood();
        int back = back();
        Direction right = front().getClockWise();
        var casing = wooden ? CollectorEssenceIndustry.WOOD_PRESS_CASING.get() : CollectorEssenceIndustry.PLANT_PRESS_CASING.get();
        for (int y = 0; y <= 2; y++) for (int z = 0; z <= back; z++) for (int x = -1; x <= 1; x++) {
            BlockPos cell = cell(x, y, z);
            if (!level.hasChunkAt(cell)) return null;
            if (shell(x, y, z, wooden)) {
                if (!cell.equals(worldPosition) && !level.getBlockState(cell).is(casing)) return null;
                if (x == -1) ports.put(cell.relative(right.getOpposite()), cell);
                if (x == 1) ports.put(cell.relative(right), cell);
                if (y == 0) ports.put(cell.below(), cell);
                if (y == 2) ports.put(cell.above(), cell);
                if (z == 0) ports.put(cell.relative(front()), cell);
                if (z == back) ports.put(cell.relative(front().getOpposite()), cell);
            } else if (!level.isEmptyBlock(cell)) return null;
        }
        return ports;
    }

    void tick(ServerLevel level) {
        boolean assemblyTick = CollectorMachineAssembly.assemblyTick(level, worldPosition);
        int cadence = CollectorMachineSpeed.ticks(CollectorExtractor.STEP_TICKS, speedLevel);
        boolean workTick = running ? Math.floorMod(level.getGameTime() + worldPosition.asLong(), cadence) == 0 : assemblyTick;
        if (!assemblyTick && !workTick) return;
        if (CollectorShipWorkshop.DIMENSION.equals(level.dimension()) && CollectorShipWorkshop.at(level, worldPosition) == null) return;
        if (assemblyTick) CollectorMachineAssembly.refresh(level, worldPosition,
                wood() ? CollectorMachineAssembly.Kind.TIMBER : CollectorMachineAssembly.Kind.PLANT);
        if (workTick && (running || viewers != 0 || getBlockState().getValue(CollectorEssenceIndustry.PRESS_ACTIVE))) refresh(level, true);
    }
    private void refresh(ServerLevel level, boolean work) {
        if (work && running) activeTicks = Math.max(0, activeTicks - CollectorMachineSpeed.ticks(CollectorExtractor.STEP_TICKS, speedLevel));
        var contacts = contacts(level);
        powered = false;
        tanks = 0;
        if (contacts == null) status = STRUCTURE;
        else {
            var network = new CollectorEssenceNetwork(level, worldPosition, contacts);
            powered = network.hasPoweredLink();
            tanks = network.tankCount();
            if (!running) status = STOPPED;
            else if (activeTicks > 0) status = WORKING;
            else if (work) status = process(network);
        }
        if (work) {
            boolean active = activeTicks > 0 && running && contacts != null;
            var state = getBlockState();
            if (state.getValue(CollectorEssenceIndustry.PRESS_ACTIVE) != active) {
                level.setBlock(worldPosition, state.setValue(CollectorEssenceIndustry.PRESS_ACTIVE, active), Block.UPDATE_CLIENTS);
            }
        }
    }
    private int process(CollectorEssenceNetwork network) {
        var raw = getItem(RAW);
        if (!accepts(wood(), raw)) return SOURCE;
        if (!powered && fuel == 0 && !getItem(FUEL).is(MDKCosmetic.POWER_ESSENCE.get())) return FUEL_REQUIRED;
        var liquid = CollectorExtractCatalog.fromItem(raw.getItem());
        if (network.put(liquid.id(), CollectorExtractCatalog.YIELD) != CollectorExtractCatalog.YIELD) {
            return network.canOutput(liquid.id(), CollectorExtractCatalog.YIELD) ? WORKING : DESTINATION;
        }
        removeItem(RAW, 1);
        if (!powered) {
            if (fuel == 0) {
                removeItem(FUEL, 1);
                fuel = CollectorExtractor.SHARD_TICKS;
            }
            fuel = Math.max(0, fuel - CollectorMachineSpeed.ticks(WORK_TICKS, speedLevel));
        }
        activeTicks = CollectorMachineSpeed.ticks(WORK_TICKS, speedLevel);
        setChanged();
        return WORKING;
    }

    int status() { return status; }
    int fuel() { return fuel; }
    int tanks() { return tanks; }
    boolean powered() { return powered; }
    boolean running() { return running; }
    void toggle() {
        running = !running;
        if (!running && level instanceof ServerLevel server) CollectorEssenceNetwork.cancel(server, worldPosition);
        setChanged();
    }
    @Override public void startOpen(net.minecraft.world.entity.ContainerUser player) { viewers++; }
    @Override public void stopOpen(net.minecraft.world.entity.ContainerUser player) { viewers = Math.max(0, viewers - 1); }
    @Override protected Component getDefaultName() { return getBlockState().getBlock().getName(); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory player) {
        if (level instanceof ServerLevel server) refresh(server, false);
        return new CollectorLiquidProcessorMenu(id, player, this);
    }
    boolean canUse(Player player) {
        if (player instanceof ServerPlayer actor && level instanceof ServerLevel server) {
            var workshop = CollectorShipWorkshop.at(server, worldPosition);
            if (workshop != null && workshop.world() == player.level()) return workshop.canReach(actor, worldPosition, 9);
        }
        return net.minecraft.world.Container.stillValidBlockEntity(this, player, 9.0F);
    }
    @Override public int getContainerSize() { return SLOTS; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == RAW && accepts(wood(), stack) || slot == FUEL && !powered && stack.is(MDKCosmetic.POWER_ESSENCE.get());
    }
    @Override public int[] getSlotsForFace(Direction side) { return INSERT; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) { return canPlaceItem(slot, stack); }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return false; }
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider registries = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();

        super.saveAdditional(output);
        com.mdk.cosmetic.platform.LegacyValues.saveItems(tag, items, registries);
        tag.putBoolean("Running", running);
        tag.putInt("Fuel", fuel);
        tag.putInt("SpeedLevel", speedLevel);
        tag.putInt("ActiveTicks", activeTicks);
    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider registries = input.lookup();

        super.loadAdditional(input);
        items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        com.mdk.cosmetic.platform.LegacyValues.loadItems(tag, items, registries);
        running = tag.getBooleanOr("Running", false);
        fuel = Math.clamp(tag.getIntOr("Fuel", 0), 0, CollectorExtractor.SHARD_TICKS);
        speedLevel = Math.clamp(tag.getIntOr("SpeedLevel", 0), 1, CollectorMachineSpeed.MAX);
        activeTicks = Math.clamp(tag.getIntOr("ActiveTicks", 0), 0, WORK_TICKS);
    }
}
