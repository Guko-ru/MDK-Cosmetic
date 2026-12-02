package com.mdk.cosmetic;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

public final class CollectorGeologyBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer {
    static final int INPUT = 0, FUEL = 1, MAIN = 2, BONUS = 3, SIZE = 4;
    static final int IDLE = 0, RUNNING = 1, STRUCTURE = 2, INGREDIENTS = 3, DESTINATION = 4, NO_FUEL = 5;
    static final int MAX_TIER = CollectorMachineSpeed.MAX, FUEL_TICKS = 12_000, YIELD = 250;
    private static final int STEP = 5;
    private static final int[] INLETS = {INPUT, FUEL}, OUTLETS = {MAIN, BONUS};
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    // One rolled batch can contain more distinct products than there are visible output slots.
    private final java.util.List<ItemStack> crushed = new java.util.ArrayList<>();
    private UUID owner;
    private int tier = 1, selection, status, elapsed, fuelTicks, viewers;
    private boolean enabled, powered, memoryTransfer, storageAvailable;
    private int nextFind;
    private Direction portFacing;
    private Map<BlockPos, BlockPos> ports;

    CollectorGeologyBlockEntity(BlockPos pos, BlockState state) {
        super(CollectorGeology.ENTITY.get(), pos, state);
        memoryTransfer = state.is(CollectorGeology.CRUSHER.get());
    }

    boolean crusher() { return getBlockState().is(CollectorGeology.CRUSHER.get()); }
    boolean compressor() { return getBlockState().is(CollectorGeology.COMPRESSOR.get()); }
    void claim(ServerPlayer player) {
        if (owner == null) {
            owner = player.getUUID();
            setChanged();
        }
    }
    boolean canConfigure(ServerPlayer player) {
        return !player.isSpectator() && (owner == null || owner.equals(player.getUUID()) || player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER));
    }
    private Direction facing() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }
    private BlockPos center() { return worldPosition.relative(facing().getOpposite()); }
    boolean contains(BlockPos pos) {
        var center = center();
        return !center.equals(pos) && Math.abs(pos.getX() - center.getX()) <= 1
                && Math.abs(pos.getY() - center.getY()) <= 1 && Math.abs(pos.getZ() - center.getZ()) <= 1;
    }
    boolean formed(ServerLevel world) {
        var center = center();
        for (var pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            if (!world.hasChunkAt(pos)) return false;
            var state = world.getBlockState(pos);
            if (pos.equals(center)) {
                if (!state.isAir()) return false;
            } else if (!pos.equals(worldPosition) && !state.is(CollectorGeology.CASING.get())) return false;
        }
        return true;
    }
    private Map<BlockPos, BlockPos> contacts() {
        Direction facing = facing();
        if (facing == portFacing) return ports;
        var center = center();
        var boundary = new LinkedHashMap<BlockPos, BlockPos>();
        for (var face : Direction.values()) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            var outside = switch (face.getAxis()) {
                case X -> center.offset(face.getStepX() * 2, a, b);
                case Y -> center.offset(a, face.getStepY() * 2, b);
                case Z -> center.offset(a, b, face.getStepZ() * 2);
            };
            boundary.put(outside, outside.relative(face.getOpposite()));
        }
        portFacing = facing;
        ports = java.util.Collections.unmodifiableMap(boundary);
        return ports;
    }

    void tick(ServerLevel world) {
        if (Math.floorMod(world.getGameTime() + worldPosition.asLong(), STEP) != 0) return;
        if (CollectorShipWorkshop.DIMENSION.equals(world.dimension()) && CollectorShipWorkshop.at(world, worldPosition) == null) return;
        if (CollectorMachineAssembly.assemblyTick(world, worldPosition)) CollectorMachineAssembly.refresh(world, worldPosition,
                CollectorMachineAssembly.controller(getBlockState()));
        boolean pendingExport = memoryTransfer && !compressor() && (!getItem(MAIN).isEmpty() || !getItem(BONUS).isEmpty());
        if (!enabled && viewers == 0 && !pendingExport && crushed.isEmpty()) { status(IDLE); return; }
        if (!formed(world)) {
            powered = storageAvailable = false;
            status(enabled ? STRUCTURE : IDLE);
            return;
        }
        var contacts = contacts();
        var network = new CollectorEssenceNetwork(world, worldPosition, contacts);
        powered = network.hasPoweredLink();
        var storage = powered && (memoryTransfer || viewers > 0) ? network.storage(owner) : null;
        storageAvailable = storage != null;
        if (!compressor() && memoryTransfer && storage != null) exportOutputs(storage);
        if (crusher() && !crushed.isEmpty()) {
            drainCrushed(memoryTransfer ? storage : null);
            if (!crushed.isEmpty()) { status(DESTINATION); return; }
        }
        if (!enabled) { status(IDLE); return; }
        if (compressor() && memoryTransfer && storage != null && getItem(INPUT).isEmpty()) {
            int result = importFind(storage, network);
            if (result != RUNNING) { status(result); return; }
        }
        if (!crusher() && !compressor() && !(memoryTransfer && storage != null)) pushNearby(world, contacts.keySet());
        String liquid = compressor() ? CollectorGeology.liquidFor(getItem(INPUT)) : null;
        var stone = CollectorGeology.Stone.at(selection);
        if (crusher() ? !OreCrushing.accepts(getItem(INPUT)) : compressor() ? liquid == null : stone.needsInput() && !getItem(INPUT).is(stone.input)) {
            status(INGREDIENTS);
            return;
        }
        if (crusher() ? !(memoryTransfer && storage != null) && outputFull(MAIN) && outputFull(BONUS) : compressor() ? !network.canOutput(liquid, YIELD)
                : !room(MAIN, stone.output().asItem()) || !room(BONUS, stone.bonus())) {
            status(DESTINATION);
            return;
        }
        if (!powered && fuelTicks == 0 && !getItem(FUEL).is(MDKCosmetic.POWER_ESSENCE.get())) {
            status(NO_FUEL);
            return;
        }
        if (elapsed + STEP >= duration()) {
            if (crusher()) {
                crushed.addAll(OreCrushing.crush(world, worldPosition, getItem(INPUT)));
                removeItem(INPUT, 1);
                drainCrushed(memoryTransfer ? storage : null);
                particles(world, false);
            } else if (compressor()) {
                if (network.put(liquid, YIELD) != YIELD) { status(DESTINATION); return; }
                removeItem(INPUT, 1);
                particles(world, true);
            } else {
                if (stone.needsInput()) removeItem(INPUT, 1);
                add(MAIN, stone.output().asItem());
                if (stone.bonusChance() > 0 && world.getRandom().nextInt(100) < stone.bonusChance()) add(BONUS, stone.bonus());
                if (memoryTransfer && storage != null) exportOutputs(storage);
                else pushNearby(world, contacts.keySet());
                particles(world, false);
            }
            elapsed = 0;
        } else elapsed += STEP;
        if (!powered) {
            if (fuelTicks == 0) {
                removeItem(FUEL, 1);
                fuelTicks = FUEL_TICKS;
            }
            fuelTicks = Math.max(0, fuelTicks - STEP);
        }
        status(RUNNING);
        setChanged();
    }

    private void drainCrushed(CollectorMemoryCoreBlockEntity memory) {
        boolean changed = false;
        var it = crushed.iterator();
        while (it.hasNext()) {
            var product = it.next();
            if (memory != null) {
                int stored = memory.deposit(product);
                if (stored > 0) { product.shrink(stored); changed = true; }
            }
            for (int slot : OUTLETS) {
                if (product.isEmpty()) break;
                var present = getItem(slot);
                if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, product)) continue;
                int moved = Math.min(product.getCount(), product.getMaxStackSize() - present.getCount());
                if (moved <= 0) continue;
                if (present.isEmpty()) setItem(slot, product.copyWithCount(moved));
                else present.grow(moved);
                product.shrink(moved);
                changed = true;
            }
            if (product.isEmpty()) it.remove();
        }
        if (changed) setChanged();
    }

    void dropQueued(ServerLevel world, BlockPos pos) {
        for (var stack : crushed) Block.popResource(world, pos, stack);
        crushed.clear();
    }

    private void exportOutputs(CollectorMemoryCoreBlockEntity memory) {
        for (int slot : OUTLETS) {
            var stack = getItem(slot);
            if (stack.isEmpty()) continue;
            int accepted = memory.deposit(stack);
            if (accepted > 0) removeItem(slot, accepted);
        }
    }

    private int importFind(CollectorMemoryCoreBlockEntity memory, CollectorEssenceNetwork network) {
        var finds = CollectorGeology.findTemplates();
        int missing = INGREDIENTS;
        for (int offset = 0; offset < finds.size(); offset++) {
            int which = (nextFind + offset) % finds.size();
            var find = finds.get(which);
            int index = memory.automationIndex(find);
            if (index < 0) continue;
            if (!network.canOutput(CollectorGeology.liquidFor(find), YIELD)) {
                missing = DESTINATION;
                continue;
            }
            setItem(INPUT, memory.withdraw(index, find.getMaxStackSize()));
            nextFind = (which + 1) % finds.size();
            return RUNNING;
        }
        return missing;
    }

    int speedLevel() { return tier; }
    private boolean outputFull(int slot) {
        var stack = getItem(slot);
        return !stack.isEmpty() && stack.getCount() >= stack.getMaxStackSize();
    }

    private boolean room(int slot, Item item) {
        if (item == Items.AIR) return true;
        var present = getItem(slot);
        return present.isEmpty() || present.is(item) && present.getCount() < present.getMaxStackSize();
    }

    private void add(int slot, Item item) {
        var stack = getItem(slot);
        if (stack.isEmpty()) setItem(slot, new ItemStack(item));
        else stack.grow(1);
    }

    private void pushNearby(ServerLevel world, Iterable<BlockPos> contacts) {
        if (CollectorGeology.liquidFor(getItem(BONUS)) == null) return;
        for (var contact : contacts) {
            var target = CollectorGeology.at(world, contact);
            if (target == null || !target.compressor() || !target.formed(world)
                    || owner != null && !owner.equals(target.owner)) continue;
            var source = getItem(BONUS);
            var receiver = target.getItem(INPUT);
            if (!receiver.isEmpty() && (!ItemStack.isSameItemSameComponents(receiver, source)
                    || receiver.getCount() >= receiver.getMaxStackSize())) continue;
            if (receiver.isEmpty()) target.setItem(INPUT, source.copyWithCount(1));
            else { receiver.grow(1); target.setChanged(); }
            removeItem(BONUS, 1);
            return;
        }
    }

    private void particles(ServerLevel backing, boolean hot) {
        var ship = CollectorShipWorkshop.at(backing, worldPosition);
        var point = Vec3.atCenterOf(worldPosition.relative(facing()));
        var world = backing;
        if (ship != null) {
            world = ship.world();
            point = ship.worldPosition(point);
        }
        world.sendParticles(hot ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE,
                point.x, point.y - .25, point.z, 7, .25, .12, .25, .025);
    }

    private void status(int state) {
        status = state;
        if (level instanceof ServerLevel world) {
            var now = world.getBlockState(worldPosition);
            if (!now.hasProperty(BlockStateProperties.LIT)) return;
            boolean lit = state == RUNNING;
            if (now.getValue(BlockStateProperties.LIT) != lit)
                world.setBlock(worldPosition, now.setValue(BlockStateProperties.LIT, lit), Block.UPDATE_CLIENTS);
        }
    }

    int duration() { return crusher() || compressor() ? CollectorMachineSpeed.ticks(100, tier) : tier <= 5 ? 120 - (tier - 1) * 20 : 40 - (tier - 5) * 5; }
    boolean control(ServerPlayer player, int id) {
        if (!canConfigure(player) || !stillValid(player)) return false;
        if (id == 0) {
            enabled = !enabled;
            if (!enabled && level instanceof ServerLevel server) CollectorEssenceNetwork.cancel(server, worldPosition);
        } else if (id == 1 && CollectorMachineSpeed.buy(player, tier)) {
            tier++;
        } else if (id == 2 && level instanceof ServerLevel world && formed(world)) {
            claim(player);
            var memory = new CollectorEssenceNetwork(world, worldPosition, contacts()).storage(owner);
            if (memory == null || !memory.access().permits(player, CollectorMemoryAccess.STORAGE)) return false;
            memoryTransfer = !memoryTransfer;
            if (memoryTransfer) CollectorIndustryAchievements.award(player, "storage_routing");
        } else if (!crusher() && !compressor() && id >= 16 && id < 16 + CollectorGeology.Stone.count()) {
            var stone = CollectorGeology.Stone.at(id - 16);
            if (stone.tier > tier) return false;
            selection = id - 16;
            elapsed = 0;
        } else return false;
        setChanged();
        return true;
    }

    ContainerData ui() {
        return new ContainerData() {
            @Override public int get(int index) {
                return switch (index) {
                    case 0 -> crusher() ? 2 : compressor() ? 1 : 0;
                    case 1 -> selection;
                    case 2 -> tier;
                    case 3 -> status;
                    case 4 -> elapsed * 1000 / duration();
                    case 5 -> fuelTicks;
                    case 6 -> enabled ? 1 : 0;
                    case 7 -> powered ? 1 : 0;
                    case 8 -> storageAvailable ? 1 : 0;
                    case 9 -> memoryTransfer ? 1 : 0;
                    default -> 0;
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 10; }
        };
    }

    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
    @Override protected Component getDefaultName() { return getBlockState().getBlock().getName(); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new CollectorGeologyMenu(id, inventory, this, ui()); }
    @Override public void startOpen(net.minecraft.world.entity.ContainerUser player) {
        if (level instanceof ServerLevel world && ++viewers == 1) {
            powered = formed(world) && new CollectorEssenceNetwork(world, worldPosition, contacts()).hasPoweredLink();
        }
    }
    @Override public void stopOpen(net.minecraft.world.entity.ContainerUser player) { viewers = Math.max(0, viewers - 1); }
    @Override public boolean stillValid(Player player) {
        if (level instanceof ServerLevel world && player instanceof ServerPlayer actor) {
            if (!canConfigure(actor)) return false;
            var ship = CollectorShipWorkshop.at(world, worldPosition);
            if (ship != null) return ship.world() == actor.level() && ship.canReach(actor, worldPosition, 10);
        }
        return Container.stillValidBlockEntity(this, player, 10);
    }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == FUEL && !powered && stack.is(MDKCosmetic.POWER_ESSENCE.get()) || slot == INPUT
                && (crusher() ? OreCrushing.accepts(stack) : compressor() ? CollectorGeology.liquidFor(stack) != null : CollectorGeology.Stone.accepts(stack));
    }
    @Override public int[] getSlotsForFace(Direction face) { return face == Direction.DOWN ? OUTLETS : INLETS; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction face) { return canPlaceItem(slot, stack); }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) { return slot >= MAIN; }

    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider registries = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();

        super.saveAdditional(output);
        com.mdk.cosmetic.platform.LegacyValues.saveItems(tag, items, registries);
        if (owner != null) tag.store("Owner", net.minecraft.core.UUIDUtil.CODEC, owner);
        tag.putInt("Tier", tier);
        tag.putInt("Stone", selection);
        tag.putInt("Elapsed", elapsed);
        tag.putInt("Fuel", fuelTicks);
        tag.putBoolean("Enabled", enabled);
        tag.putBoolean("MemoryTransfer", memoryTransfer);
        if (!crushed.isEmpty()) {
            var queue = new net.minecraft.nbt.ListTag();
            for (var stack : crushed) queue.add(com.mdk.cosmetic.platform.StackNbt.save(stack, registries));
            tag.put("CrushedProducts", queue);
        }
    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider registries = input.lookup();

        super.loadAdditional(input);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        com.mdk.cosmetic.platform.LegacyValues.loadItems(tag, items, registries);
        owner = tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent() ? tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null) : null;
        tier = Math.clamp(tag.getIntOr("Tier", 0), 1, MAX_TIER);
        selection = Math.clamp(tag.getIntOr("Stone", 0), 0, CollectorGeology.Stone.count() - 1);
        if (CollectorGeology.Stone.at(selection).tier > tier) selection = 0;
        elapsed = Math.clamp(tag.getIntOr("Elapsed", 0), 0, duration() - 1);
        fuelTicks = Math.clamp(tag.getIntOr("Fuel", 0), 0, FUEL_TICKS);
        enabled = tag.getBooleanOr("Enabled", false);
        memoryTransfer = tag.contains("MemoryTransfer") ? tag.getBooleanOr("MemoryTransfer", false) : crusher();
        crushed.clear();
        var queue = tag.getListOrEmpty("CrushedProducts");
        for (int i = 0; i < queue.size(); i++) {
            var product = com.mdk.cosmetic.platform.StackNbt.parse(registries, queue.getCompoundOrEmpty(i));
            if (!product.isEmpty()) crushed.add(product);
        }
    }
}
