package com.mdk.cosmetic;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Six floor frames form a single vessel with a two-block-high transparent chamber. */
public final class CollectorEssenceTank extends BlockEntity {
    private String liquid = "";
    private long amount;
    private int axis; // 1: length along X. 2: length along Z.
    private boolean formed;

    CollectorEssenceTank(BlockPos pos, BlockState state) {
        super(CollectorEssenceIndustry.TANK_BE.get(), pos, state);
    }

    public String liquid() { return liquid; }
    public long amount() { return amount; }
    public boolean formed() { return formed; }
    public int width() { return axis == 1 ? 3 : 2; }
    public int depth() { return axis == 2 ? 3 : 2; }
    public float rotationDegrees() { return (facing().toYRot() + 180) % 360; }
    public BlockPos farCorner() { return cell(width() - 1, depth() - 1); }
    boolean matches(String id) { return amount > 0 && liquid.equals(id); }
    boolean accepts(String id, long volume) {
        return volume > 0 && CollectorExtractCatalog.index(id) >= 0 && (amount == 0 || matches(id))
                && volume <= Long.MAX_VALUE - amount;
    }
    boolean add(String id, long volume) {
        if (!accepts(id, volume)) return false;
        liquid = id;
        amount += volume;
        sync();
        return true;
    }
    long drain(long volume) {
        long taken = Math.min(amount, Math.max(0, volume));
        if (taken == 0) return 0;
        amount -= taken;
        if (amount == 0) liquid = "";
        sync();
        return taken;
    }

    private boolean covers(BlockPos pos) {
        return axis != 0 && covers(pos, width(), depth());
    }

    private boolean covers(BlockPos pos, int width, int depth) {
        BlockPos delta = pos.subtract(worldPosition);
        Direction right = facing().getClockWise();
        Direction back = facing().getOpposite();
        int x = delta.getX() * right.getStepX() + delta.getZ() * right.getStepZ();
        int z = delta.getX() * back.getStepX() + delta.getZ() * back.getStepZ();
        return delta.getY() == 0 && x >= 0 && x < width && z >= 0 && z < depth;
    }
    private Direction facing() { return getBlockState().getValue(HorizontalDirectionalBlock.FACING); }
    private BlockPos cell(int x, int z) { return worldPosition.relative(facing().getClockWise(), x).relative(facing().getOpposite(), z); }

    private static CollectorEssenceTank entity(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof CollectorEssenceTank tank ? tank : null;
    }
    private static CollectorEssenceTank covering(ServerLevel level, BlockPos pos, CollectorEssenceTank except) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            var tank = entity(level, pos.offset(dx, 0, dz));
            if (tank != null && tank != except && (tank.formed || tank.amount != 0) && tank.covers(pos)) return tank;
        }
        return null;
    }
    private boolean loaded(ServerLevel level) {
        return level.hasChunkAt(worldPosition) && level.hasChunkAt(farCorner())
                && level.hasChunkAt(cell(width() - 1, 0)) && level.hasChunkAt(cell(0, depth() - 1));
    }
    private boolean validLayout(ServerLevel level, int layout) {
        int w = layout == 1 ? 3 : 2;
        int d = layout == 2 ? 3 : 2;
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            BlockPos cell = cell(x, z);
            if (entity(level, cell) == null || !level.getBlockState(cell).is(CollectorEssenceIndustry.TANK.get())
                    || level.isOutsideBuildHeight(cell.above())) return false;
            BlockState above = level.getBlockState(cell.above());
            if (!above.isAir() && !above.is(CollectorEssenceIndustry.TANK_GLASS.get())) return false;
        }
        return true;
    }
    private boolean ready(ServerLevel level) {
        if (!formed || axis == 0 || !loaded(level)) return false;
        for (int x = 0; x < width(); x++) for (int z = 0; z < depth(); z++) {
            BlockPos cell = cell(x, z);
            var state = level.getBlockState(cell);
            if (!state.is(CollectorEssenceIndustry.TANK.get()) || !state.getValue(CollectorEssenceIndustry.TANK_FORMED)
                    || !level.getBlockState(cell.above()).is(CollectorEssenceIndustry.TANK_GLASS.get())) return false;
        }
        return true;
    }
    private boolean claim(ServerLevel level, int layout) {
        if (!validLayout(level, layout)) return false;
        int w = layout == 1 ? 3 : 2;
        int d = layout == 2 ? 3 : 2;
        BlockState glass = CollectorEssenceIndustry.TANK_GLASS.get().defaultBlockState();
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            BlockPos cell = cell(x, z);
            if (covering(level, cell, this) != null) return false;
            // The anchor of an already formed cell may be just across an unloaded chunk edge.
            // Only its existing anchor can reclaim it until all possible anchors are loaded.
            if (level.getBlockState(cell).getValue(CollectorEssenceIndustry.TANK_FORMED)
                    && !(axis == layout && covers(cell)) && !surroundingsLoaded(level, cell)) return false;
            if (level.isEmptyBlock(cell.above()) && !level.isUnobstructed(glass, cell.above(), CollisionContext.empty())) return false;
        }
        axis = layout;
        formed = true;
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            BlockPos cell = cell(x, z);
            BlockState base = level.getBlockState(cell).setValue(CollectorEssenceIndustry.TANK_FORMED, true);
            level.setBlock(cell, base, Block.UPDATE_ALL);
            level.setBlock(cell.above(), glass, Block.UPDATE_ALL);
        }
        sync();
        return true;
    }
    static CollectorEssenceTank at(ServerLevel level, BlockPos pos) {
        BlockPos base = level.getBlockState(pos).is(CollectorEssenceIndustry.TANK_GLASS.get()) ? pos.below() : pos;
        if (!level.getBlockState(base).is(CollectorEssenceIndustry.TANK.get())) return null;
        var current = covering(level, base, null);
        if (current != null) return current.ready(level) || current.claim(level, current.axis) ? current : null;
        if (level.getBlockState(base).getValue(CollectorEssenceIndustry.TANK_FORMED)
                && !surroundingsLoaded(level, base)) return null;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            var candidate = entity(level, base.offset(dx, 0, dz));
            if (candidate == null) continue;
            if (candidate.covers(base, 3, 2) && candidate.claim(level, 1)
                    || candidate.covers(base, 2, 3) && candidate.claim(level, 2)) return candidate;
        }
        return null;
    }
    void tick(ServerLevel level) {
        if (Math.floorMod(level.getGameTime() + worldPosition.asLong(), 20L) != 0) return;
        if (axis != 0) {
            if (loaded(level) && !ready(level)) {
                if (validLayout(level, axis)) claim(level, axis);
                else if (formed) disassemble(level);
            }
        } else if (covering(level, worldPosition, this) == null && !claim(level, 1) && !claim(level, 2)
                && getBlockState().getValue(CollectorEssenceIndustry.TANK_FORMED) && surroundingsLoaded(level, worldPosition)) {
            clearPart(level, worldPosition);
        }
    }
    private static boolean surroundingsLoaded(ServerLevel level, BlockPos pos) {
        for (int x : new int[]{-2, 2}) for (int z : new int[]{-2, 2}) {
            if (!level.hasChunkAt(pos.offset(x, 0, z))) return false;
        }
        return true;
    }

    private void disassemble(ServerLevel level) {
        formed = false;
        for (int x = 0; x < width(); x++) for (int z = 0; z < depth(); z++) clearPart(level, cell(x, z));
        if (amount == 0) axis = 0;
        sync();
    }
    private static void clearPart(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return;
        var base = level.getBlockState(pos);
        if (base.is(CollectorEssenceIndustry.TANK.get()) && base.getValue(CollectorEssenceIndustry.TANK_FORMED)) {
            level.setBlock(pos, base.setValue(CollectorEssenceIndustry.TANK_FORMED, false), Block.UPDATE_ALL);
        }
        if (level.getBlockState(pos.above()).is(CollectorEssenceIndustry.TANK_GLASS.get())) level.removeBlock(pos.above(), false);
    }
    static void baseRemoved(ServerLevel level, BlockPos pos) {
        var owner = covering(level, pos, null);
        if (owner != null && owner.formed) owner.disassemble(level);
        var removed = entity(level, pos);
        if (removed != null) removed.dropLiquid();
    }
    static void glassRemoved(ServerLevel level, BlockPos pos) {
        var owner = covering(level, pos.below(), null);
        if (owner != null && owner.formed && level.getBlockState(pos.below()).is(CollectorEssenceIndustry.TANK.get())) {
            level.destroyBlock(pos.below(), true);
        }
    }

    static void includeCompleteTanks(ServerLevel level, Set<BlockPos> attached) {
        var included = new LinkedHashSet<CollectorEssenceTank>();
        for (BlockPos pos : List.copyOf(attached)) {
            if (CollectorEssenceIndustry.isTankPart(level.getBlockState(pos))) {
                var tank = at(level, pos);
                if (tank != null) included.add(tank);
            }
        }
        for (var tank : included) {
            for (int x = 0; x < tank.width(); x++) for (int z = 0; z < tank.depth(); z++) {
                BlockPos cell = tank.cell(x, z);
                attached.add(cell);
                attached.add(cell.above());
            }
        }
    }

    void dropLiquid() {
        ItemStack item = seal(liquid, amount);
        if (!item.isEmpty()) Block.popResource(level, worldPosition, item);
    }
    static ItemStack seal(String id, long volume) {
        var extract = CollectorExtractCatalog.get(id);
        if (extract == null || volume <= 0) return ItemStack.EMPTY;
        ItemStack item = new ItemStack(CollectorEssenceIndustry.VESSEL.get());
        var contents = new CompoundTag();
        contents.putString("Liquid", id);
        contents.putLong("Amount", volume);
        item.set(DataComponents.CUSTOM_DATA, CustomData.of(contents));
        item.set(DataComponents.ITEM_NAME, CollectorEssenceIndustry.message("tank.info", extract.name(), Long.toString(volume)));
        return item;
    }
    static String vesselId(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getStringOr("Liquid", "");
    }
    static long vesselAmount(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getLongOr("Amount", 0L);
    }
    private void sync() {
        setChanged();
        if (level instanceof ServerLevel server) server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }
    private CompoundTag write(CompoundTag tag) {
        tag.putString("Liquid", liquid);
        tag.putLong("Amount", amount);
        tag.putInt("Axis", axis);
        tag.putBoolean("Formed", formed);
        return tag;
    }
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider provider = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();

        super.saveAdditional(output);
        write(tag);
    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider provider = input.lookup();

        super.loadAdditional(input);
        liquid = tag.getStringOr("Liquid", "");
        amount = CollectorExtractCatalog.index(liquid) < 0 ? 0 : Math.max(0, tag.getLongOr("Amount", 0L));
        if (amount == 0) liquid = "";
        axis = Math.clamp(tag.getIntOr("Axis", 0), 0, 2);
        formed = axis != 0 && tag.getBooleanOr("Formed", false);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) { return write(new CompoundTag()); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
