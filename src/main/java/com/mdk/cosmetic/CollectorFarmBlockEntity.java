package com.mdk.cosmetic;

import com.mojang.authlib.GameProfile;
import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import com.mdk.cosmetic.platform.FarmAutomationActor;
import net.neoforged.neoforge.event.level.BlockEvent;

final class CollectorFarmBlockEntity extends BlockEntity implements MenuProvider {
    private static final int OFF = 0, INCOMPLETE = 1, NO_FILTER = 2, SCANNING = 3, WORKING = 4,
            NO_SEED = 5, BUFFER_FULL = 6, UNCLAIMED = 7;
    private static final int OUTPUT = 9;
    private static final int MAX_TREE_QUEUE = 768;
    private static final ItemStack AXE = new ItemStack(Items.IRON_AXE);
    private final CollectorTransferLink link = new CollectorTransferLink();
    private final SimpleContainer buffer = new SimpleContainer(18) {
        @Override public void setChanged() {
            super.setChanged();
            CollectorFarmBlockEntity.this.setChanged();
        }
    };
    private final SimpleContainer filter = new SimpleContainer(9);
    private final ArrayDeque<CollectorFarmPlants.TreePart> cutting = new ArrayDeque<>();
    private UUID owner;
    private String ownerName = "";
    private int size;
    private boolean enabled;
    private int cursor;
    private boolean assemblyChecked;
    private long nextAssemblyCheck;
    private int workStatus = OFF;
    private int memoryStatus;
    private int workSweep = SCANNING;

    CollectorFarmBlockEntity(BlockPos position, BlockState state) {
        super(CollectorFarm.BE.get(), position, state);
        size = minSize();
    }

    private final ContainerData data = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> trees() ? 1 : 0;
                case 1 -> size;
                case 2 -> enabled ? 1 : 0;
                case 3 -> workStatus;
                case 4 -> link.linked() ? 1 : 0;
                case 5 -> memoryStatus;
                case 6 -> cutting.size();
                default -> 0;
            };
        }
        @Override public void set(int index, int value) {}
        @Override public int getCount() { return 7; }
    };

    boolean trees() { return ((CollectorFarm.ControllerBlock) getBlockState().getBlock()).trees(); }
    private int minSize() { return trees() ? 5 : 4; }
    private int maxSize() { return trees() ? 20 : 10; }
    private Direction facing() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }

    boolean canConfigure(Player player) {
        return !player.isSpectator() && (owner == null || owner.equals(player.getUUID()));
    }
    boolean stillValid(Player player) {
        return !isRemoved() && player.level() == level && canConfigure(player)
                && player.distanceToSqr(Vec3.atCenterOf(worldPosition)) <= 64D;
    }

    void claim(ServerPlayer player) {
        if (owner != null) return;
        owner = player.getUUID();
        ownerName = player.getGameProfile().name();
        setChanged();
    }
    void bind(CollectorMemoryCoreBlockEntity memory, ServerPlayer player) {
        link.bind(memory, player.getUUID());
        setChanged();
    }
    void clearLink() {
        link.load(new CompoundTag());
        memoryStatus = 0;
        setChanged();
    }

    void toggle() {
        enabled = !enabled;
        setChanged();
    }
    void size(int value) {
        size = Math.clamp(value, minSize(), maxSize());
        cursor = 0;
        setChanged();
    }
    void setFilter(int index, ItemStack stack) {
        if (!stack.isEmpty() && !CollectorFarmPlants.supports(stack, trees())) return;
        filter.setItem(index, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        setChanged();
    }
    void preparePlot(ServerPlayer player, int initialSize, ItemStack seeds) {
        claim(player);
        size(initialSize);
        setFilter(0, seeds);
        buffer.setItem(0, seeds.copy());
    }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new CollectorFarmMenu(id, inventory, this, buffer, filter, data);
    }
    void dropBuffer(ServerLevel level) { Containers.dropContents(level, worldPosition, buffer); }

    void invalidateAssembly(ServerLevel world) {
        if (getBlockState().getValue(CollectorFarmAssembly.FORMED))
            CollectorFarmAssembly.apply(world, worldPosition, facing(), trees(), false);
        assemblyChecked = false;
    }

    void tick(ServerLevel world) {
        long now = world.getGameTime();
        // Stagger work by position, so a bank of farms does not scan the same server tick.
        if (Math.floorMod(now + worldPosition.asLong(), 5) != 0L) return;
        var coreState = getBlockState();
        boolean formed = coreState.getValue(CollectorFarmAssembly.FORMED);
        if (!assemblyChecked || now >= nextAssemblyCheck) {
            var back = worldPosition.relative(facing().getOpposite());
            // A shell spanning an unloaded chunk keeps its identity until all cells can be inspected together.
            if (!world.hasChunksAt(back.offset(-1,-1,-1),back.offset(1,1,1))) return;
            boolean complete = CollectorFarm.assembled(world, worldPosition, facing());
            if (!assemblyChecked || complete != formed) CollectorFarmAssembly.apply(world, worldPosition, facing(), trees(), complete);
            formed = complete;
            assemblyChecked = true;
            nextAssemblyCheck = now + 20;
        }
        if (!enabled || owner == null) {
            memoryStatus = link.linked() ? 2 : 0;
            updateStatus(world, !enabled ? OFF : UNCLAIMED);
            return;
        }
        if (!formed || !world.getBlockState(worldPosition.relative(facing().getOpposite())).isAir()) {
            updateStatus(world, INCOMPLETE);
            return;
        }
        var seeds = new java.util.ArrayList<ItemStack>();
        for (int slot = 0; slot < filter.getContainerSize(); slot++) {
            var stack = filter.getItem(slot);
            if (CollectorFarmPlants.supports(stack, trees())) seeds.add(stack);
        }
        var memory = link.followingShip(world.getServer());
        if (memory != null && !memory.automationReady()) memory = null;
        memoryStatus = !link.linked() ? 0 : memory != null ? 1 : 2;
        if (memory != null) flush(memory);
        if (seeds.isEmpty() && cutting.isEmpty()) {
            updateStatus(world, NO_FILTER);
            return;
        }
        var actor = automationActor(world);
        if (actor.isSpectator() || !actor.mayInteract(world, worldPosition)) {
            updateStatus(world, UNCLAIMED);
            return;
        }
        if (!cutting.isEmpty()) {
            processTree(world, actor);
            return;
        }
        scan(world, actor, seeds, memory);
    }

    private ServerPlayer automationActor(ServerLevel world) {
        var actor = world.getServer().getPlayerList().getPlayer(owner);
        if (actor != null && actor.level() == world) return actor;
        return FarmAutomationActor.get(world, new GameProfile(owner, ownerName));
    }

    private void scan(ServerLevel world, ServerPlayer actor, List<ItemStack> seeds, CollectorMemoryCoreBlockEntity memory) {
        var center = worldPosition.relative(facing().getOpposite());
        int lower = -size / 2;
        int cells = size * size;
        int scans = trees() ? 5 : 8;
        for (int index = 0; index < scans; index++) {
            int current = cursor;
            cursor = (cursor + 1) % cells;
            int x = lower + current % size;
            int z = lower + current / size;
            if (Math.abs(x) <= 1 && Math.abs(z) <= 1) continue;
            for (int height = -1; height <= 2; height++) {
                var pos = center.offset(x, height, z);
                if (!permitted(world, actor, pos)) continue;
                var state = world.getBlockState(pos);
                if (state.isAir()) {
                    boolean grid = !trees() || Math.floorMod(x - lower, 4) == 0 && Math.floorMod(z - lower, 4) == 0;
                    if (grid && plant(world, actor, pos, seeds, memory, current)) {
                        updateStatus(world, WORKING);
                        return;
                    }
                } else if (trees() && state.is(BlockTags.LOGS)) {
                    for (var sapling : seeds) {
                        if (!CollectorFarmPlants.root(world, pos, state, sapling)) continue;
                        var parts = CollectorFarmPlants.tree(world, pos, sapling, part -> permitted(world, actor, part));
                        if (parts.isEmpty()) continue;
                        cutting.addAll(parts);
                        setChanged();
                        processTree(world, actor);
                        return;
                    }
                } else if (!trees()) {
                    for (var seed : seeds) {
                        if (!CollectorFarmPlants.collectible(world, pos, state, seed)) continue;
                        var result = harvest(world, actor, pos, state);
                        if (result == WORKING || result == BUFFER_FULL) {
                            updateStatus(world, result);
                            return;
                        }
                    }
                }
            }
        }
        updateStatus(world, workSweep);
        if (cursor < scans) workSweep = SCANNING;
    }

    private void processTree(ServerLevel world, ServerPlayer actor) {
        for (int index = 0; index < 4 && !cutting.isEmpty(); index++) {
            var part = cutting.peekFirst();
            if (!CollectorFarmPlants.available(world, part.position())) {
                updateStatus(world, SCANNING);
                return;
            }
            var state = world.getBlockState(part.position());
            if (state.is(part.state().getBlock()) && permitted(world, actor, part.position())) {
                var result = harvest(world, actor, part.position(), state);
                if (result == BUFFER_FULL) {
                    updateStatus(world, BUFFER_FULL);
                    return;
                }
            }
            cutting.removeFirst();
            setChanged();
        }
        updateStatus(world, WORKING);
    }

    private boolean plant(ServerLevel world, ServerPlayer actor, BlockPos root, List<ItemStack> seeds,
            CollectorMemoryCoreBlockEntity memory, int cursor) {
        for (int i = 0; i < seeds.size(); i++) {
            var seed = seeds.get((i + cursor) % seeds.size());
            var state = CollectorFarmPlants.plantingState(world, root, seed);
            if (state == null) continue;
            var positions = CollectorFarmPlants.largePlanting(seed)
                    ? List.of(root, root.east(), root.south(), root.south().east()) : List.of(root);
            var center = worldPosition.relative(facing().getOpposite());
            if (positions.stream().anyMatch(pos -> !inside(center, pos) || !permitted(world, actor, pos)
                    || !world.getBlockState(pos).isAir() || !state.canSurvive(world, pos))) continue;
            var source = new SeedSource(seed, memory);
            if (!source.has(positions.size())) {
                workSweep = NO_SEED;
                continue;
            }
            boolean tall = state.getBlock() instanceof DoublePlantBlock && !(state.getBlock() instanceof PitcherCropBlock);
            if (positions.stream().anyMatch(pos -> !placeAllowed(world, actor, pos, state))
                    || tall && !placeAllowed(world, actor, root.above(), state.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER)))
                continue;
            // The server thread owns both the block changes and the inventory edit.
            if (!source.has(positions.size()) || positions.stream().anyMatch(pos -> !world.getBlockState(pos).isAir())) continue;
            if (tall) {
                if (!world.getBlockState(root.above()).isAir()) continue;
                DoublePlantBlock.placeAt(world, state, root, Block.UPDATE_ALL);
                if (!world.getBlockState(root).is(state.getBlock())) continue;
                source.take(1);
            } else {
                int planted = 0;
                for (var pos : positions) if (world.setBlock(pos, state, Block.UPDATE_ALL)) planted++;
                if (planted == 0) continue;
                source.take(planted);
            }
            CollectorFarm.particles(world, root, trees());
            return true;
        }
        return false;
    }

    private boolean inside(BlockPos center, BlockPos pos) {
        int x = pos.getX() - center.getX(), z = pos.getZ() - center.getZ();
        int low = -size / 2, high = low + size - 1;
        return x >= low && x <= high && z >= low && z <= high && (Math.abs(x) > 1 || Math.abs(z) > 1);
    }

    private int harvest(ServerLevel world, ServerPlayer actor, BlockPos pos, BlockState state) {
        if (state.hasBlockEntity()) return SCANNING;
        var tool = trees() && state.is(BlockTags.LOGS) ? AXE : ItemStack.EMPTY;
        var drops = Block.getDrops(state, world, pos, null, actor, tool);
        var result = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int index = 0; index < result.size(); index++) result.set(index, buffer.getItem(OUTPUT + index).copy());
        for (var stack : drops) if (!insert(result, stack)) return BUFFER_FULL;
        if (!breakAllowed(world, actor, pos, state)) return SCANNING;
        if (state.getBlock() instanceof DoublePlantBlock) {
            var above = pos.above();
            if (!permitted(world, actor, above)) return SCANNING;
            var upper = world.getBlockState(above);
            if (upper.is(state.getBlock()) && !breakAllowed(world, actor, above, upper)) return SCANNING;
        }
        if (world.getBlockState(pos) != state || !world.removeBlock(pos, false)) return SCANNING;
        for (int index = 0; index < result.size(); index++) buffer.setItem(OUTPUT + index, result.get(index));
        CollectorFarm.particles(world, pos, trees());
        return WORKING;
    }

    private static boolean insert(List<ItemStack> output, ItemStack input) {
        int remaining = input.getCount();
        for (var stack : output) {
            if (!ItemStack.isSameItemSameComponents(input, stack)) continue;
            int amount = Math.min(remaining, stack.getMaxStackSize() - stack.getCount());
            stack.grow(amount);
            remaining -= amount;
        }
        for (int index = 0; index < output.size() && remaining != 0; index++) {
            if (!output.get(index).isEmpty()) continue;
            int amount = Math.min(remaining, input.getMaxStackSize());
            output.set(index, input.copyWithCount(amount));
            remaining -= amount;
        }
        return remaining == 0;
    }

    private void flush(CollectorMemoryCoreBlockEntity memory) {
        for (int index = OUTPUT; index < buffer.getContainerSize(); index++) {
            var stack = buffer.getItem(index);
            int sent = memory.deposit(stack);
            if (sent > 0) buffer.removeItem(index, sent);
        }
    }

    private static boolean permitted(ServerLevel world, ServerPlayer actor, BlockPos pos) {
        return CollectorFarmPlants.available(world, pos) && actor.mayInteract(world, pos);
    }
    private static boolean breakAllowed(ServerLevel world, ServerPlayer actor, BlockPos pos, BlockState state) {
        if (!permitted(world, actor, pos) || state.getDestroySpeed(world, pos) < 0 || state.hasBlockEntity()) return false;
        var event = new net.neoforged.neoforge.event.level.block.BreakBlockEvent(world, pos, state, actor);
        return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled() && world.getBlockState(pos) == state;
    }
    private static boolean placeAllowed(ServerLevel world, ServerPlayer actor, BlockPos pos, BlockState state) {
        if (!permitted(world, actor, pos) || !world.getBlockState(pos).isAir()
                || !world.isUnobstructed(state, pos, net.minecraft.world.phys.shapes.CollisionContext.empty())) return false;
        var snapshot = BlockSnapshot.create(world.dimension(), world, pos);
        var event = new BlockEvent.EntityPlaceEvent(snapshot, world.getBlockState(pos.below()), actor);
        return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled();
    }

    private void updateStatus(ServerLevel world, int status) {
        workStatus = status;
        boolean lit = status == SCANNING || status == WORKING || status == NO_SEED || status == BUFFER_FULL;
        var state = getBlockState();
        if (state.getValue(BlockStateProperties.LIT) != lit)
            world.setBlock(worldPosition, state.setValue(BlockStateProperties.LIT, lit), Block.UPDATE_CLIENTS);
    }

    private final class SeedSource {
        private final ItemStack seed;
        private final CollectorMemoryCoreBlockEntity memory;
        private SeedSource(ItemStack seed, CollectorMemoryCoreBlockEntity memory) {
            this.seed = seed;
            this.memory = memory;
        }
        private boolean has(int amount) {
            int count = 0;
            for (int index = 0; index < buffer.getContainerSize(); index++) {
                var stack = buffer.getItem(index);
                if (ItemStack.isSameItemSameComponents(stack, seed)) count += stack.getCount();
            }
            return count >= amount || memory != null && memory.countAt(memory.automationIndex(seed)) >= amount - count;
        }
        private void take(int amount) {
            for (int index = 0; index < buffer.getContainerSize() && amount > 0; index++) {
                if (ItemStack.isSameItemSameComponents(buffer.getItem(index), seed))
                    amount -= buffer.removeItem(index, amount).getCount();
            }
            if (amount > 0 && memory != null) memory.withdraw(memory.automationIndex(seed), amount);
        }
    }

    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider registries = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();

        super.saveAdditional(output);
        if (owner != null) {
            tag.store("Owner", net.minecraft.core.UUIDUtil.CODEC, owner);
            tag.putString("OwnerName", ownerName);
        }
        tag.putInt("Size", size);
        tag.putBoolean("Enabled", enabled);
        tag.putInt("Cursor", cursor);
        tag.put("Memory", link.save());
        tag.put("Buffer", saveSlots(buffer, registries));
        tag.put("Filter", saveSlots(filter, registries));
        var pending = new ListTag();
        for (var part : cutting) {
            var entry = new CompoundTag();
            // Relative positions remain correct if the full assembly is relocated.
            entry.putLong("Pos", part.position().subtract(worldPosition).asLong());
            entry.put("State", NbtUtils.writeBlockState(part.state()));
            pending.add(entry);
        }
        tag.put("Cutting", pending);
    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }

    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider registries = input.lookup();

        super.loadAdditional(input);
        owner = tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent() ? tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null) : null;
        ownerName = tag.getStringOr("OwnerName", "");
        size = Math.clamp(tag.getIntOr("Size", 0), minSize(), maxSize());
        enabled = tag.getBooleanOr("Enabled", false);
        cursor = Math.floorMod(tag.getIntOr("Cursor", 0), size * size);
        link.load(tag.getCompoundOrEmpty("Memory"));
        loadSlots(buffer, tag.getCompoundOrEmpty("Buffer"), registries);
        loadSlots(filter, tag.getCompoundOrEmpty("Filter"), registries);
        cutting.clear();
        var pending = tag.getListOrEmpty("Cutting");
        for (int index = 0; index < Math.min(pending.size(), MAX_TREE_QUEUE); index++) {
            var entry = pending.getCompoundOrEmpty(index);
            var offset = BlockPos.of(entry.getLongOr("Pos", 0L));
            if (Math.abs(offset.getX()) > 25 || Math.abs(offset.getZ()) > 25 || Math.abs(offset.getY()) > 40) continue;
            var state = NbtUtils.readBlockState(registries.lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK),
                    entry.getCompoundOrEmpty("State"));
            if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) {
                cutting.addLast(new CollectorFarmPlants.TreePart(worldPosition.offset(offset), state));
            }
        }
    }

    private static CompoundTag saveSlots(Container container, HolderLookup.Provider registries) {
        var slots = NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
        for (int index = 0; index < slots.size(); index++) slots.set(index, container.getItem(index));
        return com.mdk.cosmetic.platform.LegacyValues.saveItems(new CompoundTag(), slots, registries);
    }

    private static void loadSlots(Container container, CompoundTag tag, HolderLookup.Provider registries) {
        var slots = NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
        com.mdk.cosmetic.platform.LegacyValues.loadItems(tag, slots, registries);
        for (int index = 0; index < slots.size(); index++) container.setItem(index, slots.get(index));
    }
}
