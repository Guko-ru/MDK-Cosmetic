package com.mdk.cosmetic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class CollectorExtractor extends BaseContainerBlockEntity implements WorldlyContainer {
    public static final int RAW = 0, GLASS = 1, OUTPUT = 2, FUEL = 3, SLOTS = 4;
    public static final int EXTRACT = 0, MIX = 1, BOTTLE = 2, HARDEN = 3, REFINE = 4;
    public static final int STOPPED = 0, WORKING = 1, STRUCTURE = 2, SOURCE = 3, DESTINATION = 4, OUTPUT_FULL = 5, FUEL_REQUIRED = 6;
    public static final int INTAKE = 1, PROCESSING = 2, OUTGOING = 3, DELIVERY = 4;
    public static final int TRANSFER_RATE = 100, STEP_TICKS = 20;
    public static final int SHARD_TICKS = 12_000;
    private static final java.util.Set<CollectorExtractor> LOADED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    public enum AutoSolidStatus { CRAFTED, BUSY, LIQUIDS, OUTPUT_FULL, UNAVAILABLE }
    public record AutoSolidResult(AutoSolidStatus status, long firstMissing, long secondMissing) {
        AutoSolidResult(AutoSolidStatus status) { this(status, 0, 0); }
    }
    public record Chamber(boolean assembled, int phase, int mode, int firstColor, int secondColor, int resultColor,
                          int first, int second, int output, int beforeFirst, int beforeSecond, int beforeOutput,
                          int targetVolume, long changed, int interval, int worked, int processTicks, boolean working) {}
    private static final Chamber CLOSED = new Chamber(false, 0, 0, -1, -1, -1, 0, 0, 0, 0, 0, 0, 500, 0, 0, 0, 0, false);
    private static final Chamber OPEN_EMPTY = new Chamber(true, 0, 0, -1, -1, -1, 0, 0, 0, 0, 0, 0, 500, 0, 0, 0, 0, false);
    private NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final CollectorTransferLink link = new CollectorTransferLink();
    private int mode = MIX, selected, status, tankCount, fuel, queued;
    private boolean powered;
    private int speedLevel = 1;

    public BlockPos base() {
        return getBlockState().getValue(CollectorEssenceIndustry.ROOF_CORE) ? worldPosition.below(4) : worldPosition;
    }

    static CollectorExtractor atBase(ServerLevel level, BlockPos base) {
        if (base == null || !level.hasChunkAt(base)) return null;
        if (level.getBlockEntity(base.above(4)) instanceof CollectorExtractor top && top.base().equals(base)) return top;
        if (level.getBlockEntity(base) instanceof CollectorExtractor floor && floor.base().equals(base)) return floor;
        return null;
    }

    int speedLevel() { return speedLevel; }
    boolean upgrade(Player player) {
        if (!CollectorMachineSpeed.buy(player, speedLevel)) return false;
        speedLevel++;
        setChanged();
        return true;
    }
    private final java.util.Map<String, Long> completedMixes = new java.util.HashMap<>();
    private int rawSelection = -1;
    private boolean running, assembled;
    private int viewers;
    private CollectorExtractionBatch batch;
    private Chamber chamber = CLOSED;
    private int beforeFirst, beforeSecond, beforeOutput, visualInterval;
    private long visualChanged, automatedCraftAfter;
    private long[] balances = new long[CollectorExtractCatalog.LIQUIDS.size()];
    private final long[] rawStock = new long[CollectorExtractCatalog.EXTRACTS.size()];

    CollectorExtractor(BlockPos pos, BlockState state) {
        super(CollectorEssenceIndustry.EXTRACTOR_BE.get(), pos, state);
    }
    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel) LOADED.add(this);
    }
    @Override public void setRemoved() {
        if (level instanceof ServerLevel) LOADED.remove(this);
        super.setRemoved();
    }
    public static java.util.List<CollectorExtractor> linkedMixers(CollectorMemoryCoreBlockEntity memory) {
        return LOADED.stream().filter(mixer -> mixer.level instanceof ServerLevel server && !mixer.isRemoved()
                        && mixer.assembled && server.hasChunkAt(mixer.worldPosition)
                        && mixer.linkedMemory(server) == memory)
                .sorted(java.util.Comparator.comparing(CollectorExtractor::getBlockPos)).toList();
    }
    private CollectorMemoryCoreBlockEntity linkedMemory(ServerLevel server) {
        var memory = link.followingShip(server.getServer());
        return memory != null && memory.automationReady() ? memory : null;
    }
    CollectorMemoryCoreBlockEntity storage(java.util.UUID owner) {
        if (!assembled || !(level instanceof ServerLevel server)) return null;
        var memory = linkedMemory(server);
        return memory != null && memory.access().permitsId(owner, CollectorMemoryAccess.STORAGE) ? memory : null;
    }
    boolean hasPoweredMemory() { return assembled && level instanceof ServerLevel server && linkedMemory(server) != null; }
    public long[] fluidBalances() {
        if (level instanceof ServerLevel server && assembled && !isRemoved()) {
            return new CollectorEssenceNetwork(server, worldPosition).balances();
        }
        return new long[CollectorExtractCatalog.LIQUIDS.size()];
    }
    public boolean craftSolidForMemory(CollectorMemoryCoreBlockEntity core, String blendLiquidId) {
        return craftSolidForMemoryResult(core, blendLiquidId).status() == AutoSolidStatus.CRAFTED;
    }
    public AutoSolidResult craftSolidForMemoryResult(CollectorMemoryCoreBlockEntity core, String blendLiquidId) {
        return craftSolidForMemoryResult(core, blendLiquidId, false);
    }
    public AutoSolidResult craftSolidForMemoryResult(CollectorMemoryCoreBlockEntity core, String blendLiquidId, boolean refine) {
        int recipe = CollectorExtractCatalog.blendIndex(blendLiquidId);
        if (core == null || recipe < 0 || isRemoved() || !(level instanceof ServerLevel server))
            return new AutoSolidResult(AutoSolidStatus.UNAVAILABLE);
        if (running || batch != null || queued != 0 || server.getGameTime() < automatedCraftAfter)
            return new AutoSolidResult(AutoSolidStatus.BUSY);
        if (linkedMemory(server) != core || !refreshStructure(server)) return new AutoSolidResult(AutoSolidStatus.UNAVAILABLE);
        var blend = CollectorExtractCatalog.BLENDS.get(recipe);
        ItemStack output = new ItemStack(refine ? CollectorExtractCatalog.refinedItem(blend.solid())
                : CollectorEssenceIndustry.element(blend.solid()));
        if (output.isEmpty()) return new AutoSolidResult(AutoSolidStatus.UNAVAILABLE);
        if (!core.canDeposit(output)) return new AutoSolidResult(AutoSolidStatus.OUTPUT_FULL);
        var network = new CollectorEssenceNetwork(server, worldPosition);
        int dose = CollectorExtractCatalog.MIX_INPUT;
        if (network.takePair(blend.first(), blend.second(), dose, () -> core.deposit(output) == 1)) {
            automatedCraftAfter = server.getGameTime() + CollectorMachineSpeed.ticks(80, speedLevel);
            setChanged();
            return new AutoSolidResult(AutoSolidStatus.CRAFTED);
        }
        long[] stock = network.balances();
        long first = stock[CollectorExtractCatalog.index(blend.first())];
        long second = stock[CollectorExtractCatalog.index(blend.second())];
        long firstMissing = Math.max(0, dose - first);
        long secondMissing = Math.max(0, dose - (blend.first().equals(blend.second()) ? Math.max(0, first - dose) : second));
        return firstMissing == 0 && secondMissing == 0 ? new AutoSolidResult(AutoSolidStatus.BUSY)
                : new AutoSolidResult(AutoSolidStatus.LIQUIDS, firstMissing, secondMissing);
    }
    public boolean requestMix(String blendLiquidId, int batches) {
        int recipe = CollectorExtractCatalog.blendIndex(blendLiquidId);
        if (recipe < 0 || batches <= 0 || running || batch != null || queued != 0 || !hasPoweredMemory()) return false;
        mode = MIX;
        selected = recipe;
        queued = batches;
        running = true;
        setChanged();
        return true;
    }
    public long completedMixes(String blendLiquidId) { return completedMixes.getOrDefault(blendLiquidId, 0L); }
    public int remainingMixes() { return queued; }
    public static boolean shell(int x, int y, int z) {
        return y == 0 || y == 4 || Math.abs(x) == 2 || Math.abs(z) == 2;
    }
    static CollectorExtractor at(ServerLevel level, BlockPos part) {
        var state = level.getBlockState(part);
        if (state.is(CollectorEssenceIndustry.CASING.get())) {
            var owner = CollectorEssenceIndustry.casingOwner(state, part);
            var extractor = atBase(level, owner);
            if (extractor != null)
                return extractor.refreshStructure(level) ? extractor : null;
        }
        for (int y = 0; y < 5; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (!shell(x, y, z)) continue;
            BlockPos floor = part.offset(-x, -y, -z);
            if (!level.hasChunkAt(floor)) continue;
            for (int dy : new int[]{4, 0}) {
                if (level.getBlockEntity(floor.above(dy)) instanceof CollectorExtractor extractor
                        && extractor.refreshStructure(level) && extractor.base().equals(floor)) return extractor;
            }
        }
        return null;
    }
    private record Shell(boolean loaded, boolean intact, boolean claimed) {}

    private boolean refreshStructure(ServerLevel world) {
        var core = getBlockState();
        boolean roof = core.getValue(CollectorEssenceIndustry.ROOF_CORE);
        var current = inspectShell(world, base());
        if (!assembled && current.loaded() && !current.intact()) {
            // A second extractor can put a casing exactly four blocks away on the wrong side.
            // Only a complete, independently owned shell can resolve a saved floor controller.
            var otherBase = roof ? worldPosition : worldPosition.below(4);
            var otherCap = roof ? worldPosition.above(4) : worldPosition.below(4);
            if (world.hasChunkAt(otherCap) && world.getBlockState(otherCap).is(CollectorEssenceIndustry.CASING.get())) {
                var alternate = inspectShell(world, otherBase);
                if (alternate.loaded() && alternate.intact()) {
                    world.setBlock(worldPosition, core.setValue(CollectorEssenceIndustry.ROOF_CORE, !roof), Block.UPDATE_CLIENTS);
                    current = alternate;
                }
            }
        }
        if (!current.loaded() && current.intact()) return false;
        if (!current.claimed() || !current.intact() || !assembled || !getBlockState().getValue(CollectorEssenceIndustry.EXTRACTOR_FORMED))
            markShell(world, current.intact());
        return current.loaded() && current.intact();
    }

    private Shell inspectShell(ServerLevel world, BlockPos floor) {
        boolean loaded = true;
        boolean intact = true;
        boolean claimed = true;
        for (int y = 0; y < 5; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            BlockPos cell = floor.offset(x, y, z);
            if (cell.equals(worldPosition)) continue;
            if (!world.hasChunkAt(cell)) { loaded = false; continue; }
            BlockState state = world.getBlockState(cell);
            if (!shell(x, y, z)) {
                if (!state.isAir()) intact = false;
            } else if (!state.is(CollectorEssenceIndustry.CASING.get())) {
                intact = false;
            } else {
                BlockPos owner = CollectorEssenceIndustry.casingOwner(state, cell);
                if (owner == null) claimed = false;
                else if (!owner.equals(floor)) intact = false;
            }
        }
        return new Shell(loaded, intact, claimed);
    }
    private void markShell(ServerLevel world, boolean formed) {
        // Reconcile persisted, partially loaded shells after a break or reload.
        var floor = base();
        boolean synchronize = assembled != formed;
        assembled = formed;
        var core = world.getBlockState(worldPosition);
        if (core.is(CollectorEssenceIndustry.EXTRACTOR.get()) && core.getValue(CollectorEssenceIndustry.EXTRACTOR_FORMED) != formed)
            world.setBlock(worldPosition, core.setValue(CollectorEssenceIndustry.EXTRACTOR_FORMED, formed),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        for (int y = 0; y < 5; y++) for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++) {
            if (!shell(x, y, z)) continue;
            BlockPos pos = floor.offset(x, y, z);
            if (!world.hasChunkAt(pos)) continue;
            BlockState old = world.getBlockState(pos);
            if (!old.is(CollectorEssenceIndustry.CASING.get())) continue;
            var owner = CollectorEssenceIndustry.casingOwner(old, pos);
            if (owner != null && !owner.equals(floor)) continue;
            var next = formed ? CollectorEssenceIndustry.casingAt(old, x, y, z)
                    : old.setValue(CollectorEssenceIndustry.CHAMBER_CELL, 0);
            if (old != next) {
                world.setBlock(pos, next, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (formed) world.scheduleTick(pos, old.getBlock(), 80 + Math.floorMod(pos.asLong(), 19));
            }
        }
        if (synchronize) publish();
    }
    @Override public int getContainerSize() { return SLOTS; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
    @Override protected Component getDefaultName() { return CollectorEssenceIndustry.message("title"); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        if (level instanceof ServerLevel server) {
            var network = refresh(server, false);
            if (network != null && powered && inventory.player instanceof ServerPlayer player
                    && CollectorIndustryAchievements.canAward(player, "full_network") && network.hasFullIndustry())
                CollectorIndustryAchievements.award(player, "full_network");
        }
        return new CollectorExtractorMenu(id, inventory, this);
    }
    @Override public void startOpen(net.minecraft.world.entity.ContainerUser player) { if (player.getLivingEntity() != null && !player.getLivingEntity().level().isClientSide()) viewers++; }
    @Override public void stopOpen(net.minecraft.world.entity.ContainerUser player) { if (player.getLivingEntity() != null && !player.getLivingEntity().level().isClientSide()) viewers = Math.max(0, viewers - 1); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == GLASS && stack.is(Items.GLASS_BOTTLE)
                || slot == FUEL && !powered && stack.is(MDKCosmetic.POWER_ESSENCE.get());
    }
    @Override public int[] getSlotsForFace(Direction face) {
        return face == Direction.DOWN ? new int[]{OUTPUT} : new int[]{GLASS, FUEL};
    }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction face) {
        return canPlaceItem(slot, stack);
    }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) { return slot == OUTPUT; }
    boolean linked() { return link.linked(); }
    boolean powered() { return powered; }
    int fuel() { return fuel; }
    int mode() { return mode; }
    int selected() { return selected; }
    int rawSelection() { return rawSelection; }
    int status() { return status; }
    int tankCount() { return tankCount; }
    public Chamber chamber() { return chamber; }
    int phase() { return batch == null ? 0 : batch.phase; }
    int progress() { return batch == null ? 0 : batch.progress(); }
    boolean running() { return running; }
    long balance(int index) { return balances[index]; }
    long rawStock(int index) { return rawStock[index]; }
    boolean canUse(Player player) {
        if (player instanceof ServerPlayer actor) {
            var memory = link.followingShip(actor.level().getServer());
            if (link.linked() && !link.boundBy(actor.getUUID())
                    && (memory == null || !memory.access().permits(actor, CollectorMemoryAccess.STORAGE))) return false;
            var ship = CollectorShipWorkshop.at((ServerLevel) level, worldPosition);
            if (ship != null && ship.world() == player.level())
                return ship.canReach(actor, worldPosition, 9);
        }
        return net.minecraft.world.Container.stillValidBlockEntity(this, player, 9.0F);
    }
    void bind(ServerPlayer actor, ItemStack key) {
        var source = CollectorSacrificialFrame.selectedMemory(key);
        var old = link.followingShip(actor.level().getServer());
        var target = source.followingShip(actor.level().getServer());
        if (link.linked() && !link.boundBy(actor.getUUID())
                && (old == null || !old.access().permits(actor, CollectorMemoryAccess.STORAGE))) {
            CollectorMemoryAccess.denied(actor);
        } else if (target == null || !target.access().permits(actor, CollectorMemoryAccess.STORAGE)) {
            actor.displayClientMessage(CollectorEssenceIndustry.message("key.select"), true);
        } else {
            link.bind(target, actor.getUUID());
            setChanged();
            actor.displayClientMessage(CollectorEssenceIndustry.message("key.linked"), true);
        }
    }
    void configure(int mode, int selected) {
        if (mode == EXTRACT || queued > 0 || batch != null || mode == this.mode && selected == this.selected) return;
        if (mode == REFINE && CollectorExtractCatalog.refinedItem(CollectorExtractCatalog.BLENDS.get(selected).solid()) == Items.AIR) {
            selected = 0;
            while (CollectorExtractCatalog.refinedItem(CollectorExtractCatalog.BLENDS.get(selected).solid()) == Items.AIR) selected++;
        }
        this.mode = mode;
        this.selected = selected;
        running = false;
        if (level instanceof ServerLevel server) CollectorEssenceNetwork.cancel(server, worldPosition);
        status = STOPPED;
        setChanged();
    }
    void chooseRaw(int index) {
        if (batch != null || rawSelection == index) return;
        rawSelection = index;
        running = false;
        if (level instanceof ServerLevel server) CollectorEssenceNetwork.cancel(server, worldPosition);
        status = STOPPED;
        setChanged();
    }
    void toggle() {
        running = !running;
        if (!running && level instanceof ServerLevel server) CollectorEssenceNetwork.cancel(server, worldPosition);
        status = running ? WORKING : STOPPED;
        publish();
        setChanged();
    }
    void tick(ServerLevel server) {
        long phase = server.getGameTime() + worldPosition.asLong();
        if (CollectorShipWorkshop.DIMENSION.equals(server.dimension()) && CollectorShipWorkshop.at(server, worldPosition) == null) return;
        if (Math.floorMod(phase, running ? CollectorMachineSpeed.ticks(STEP_TICKS, speedLevel) : STEP_TICKS) == 0) refresh(server, true);
    }

    private CollectorEssenceNetwork refresh(ServerLevel server, boolean process) {
        if (!refreshStructure(server)) {
            powered = false;
            tankCount = 0;
            java.util.Arrays.fill(balances, 0);
            java.util.Arrays.fill(rawStock, 0);
            status = STRUCTURE;
            return null;
        }
        if (process && !running && viewers == 0) return null;
        var network = new CollectorEssenceNetwork(server, worldPosition);
        tankCount = network.tankCount();
        var memory = linkedMemory(server);
        powered = memory != null;
        if (running && process) {
            if (!powered && fuel == 0 && !getItem(FUEL).is(MDKCosmetic.POWER_ESSENCE.get())) {
                status = FUEL_REQUIRED;
            } else {
                status = step(server, network, memory);
                if (!powered && status == WORKING) {
                    if (fuel == 0) {
                        removeItem(FUEL, 1);
                        fuel = SHARD_TICKS;
                    }
                    fuel = Math.max(0, fuel - CollectorMachineSpeed.ticks(STEP_TICKS, speedLevel));
                    setChanged();
                }
            }
            if (batch != null) setChanged();
        } else if (!running) status = STOPPED;
        if (!process || viewers != 0) {
            balances = network.balances();
            updateRawStock(memory);
        }
        publish();
        return network;
    }
    private void updateRawStock(CollectorMemoryCoreBlockEntity memory) {
        java.util.Arrays.fill(rawStock, 0);
        if (memory == null) return;
        for (int i = 0; i < memory.types(); i++) {
            var liquid = CollectorExtractCatalog.fromItem(memory.view(i).getItem());
            if (liquid == null) continue;
            int index = CollectorExtractCatalog.index(liquid.id());
            rawStock[index] += Math.min(Long.MAX_VALUE - rawStock[index], memory.countAt(i));
        }
    }

    private int begin(CollectorEssenceNetwork network, CollectorMemoryCoreBlockEntity memory) {
        int index = selected;
        if (mode == EXTRACT) {
            var raw = getItem(RAW);
            var liquid = CollectorExtractCatalog.fromItem(raw.getItem());
            index = raw.isEmpty() ? rawSelection : liquid == null ? -1 : CollectorExtractCatalog.index(liquid.id());
            if (index < 0) return SOURCE;
            String id = CollectorExtractCatalog.EXTRACTS.get(index).id();
            if (!network.canOutput(id, CollectorExtractCatalog.YIELD)) return DESTINATION;
            if (raw.isEmpty()) {
                if (memory == null || !memory.consumeStored(CollectorExtractCatalog.sourceItem(id), 1)) return SOURCE;
            } else removeItem(RAW, 1);
        }
        var candidate = new CollectorExtractionBatch(mode, index);
        if (mode != EXTRACT) {
            if (!network.has(candidate.firstId(), candidate.firstTarget())
                    || mode == MIX && !network.has(candidate.secondId(), candidate.secondTarget())) return SOURCE;
            if (mode == MIX) {
                if (!network.canOutput(candidate.resultId(), candidate.resultTarget())) return DESTINATION;
            } else {
                if (mode == BOTTLE && !getItem(GLASS).is(Items.GLASS_BOTTLE)) return SOURCE;
                var output = candidate.item();
                if (output.isEmpty()) return SOURCE;
                if (!outputAccepts(output, memory)) return OUTPUT_FULL;
            }
        }
        batch = candidate;
        return WORKING;
    }
    private int step(ServerLevel server, CollectorEssenceNetwork network, CollectorMemoryCoreBlockEntity memory) {
        var current = batch;
        beforeFirst = current == null ? 0 : current.first;
        beforeSecond = current == null ? 0 : current.second;
        beforeOutput = current == null ? 0 : current.result;
        visualChanged = server.getGameTime();
        visualInterval = 0;
        if (current == null) return begin(network, memory);
        switch (current.phase) {
            case INTAKE -> {
                boolean first = current.first < current.firstTarget();
                int needed = first ? current.firstTarget() - current.first : current.secondTarget() - current.second;
                if (needed == 0) current.phase = PROCESSING;
                else {
                    String source = first ? current.firstId() : current.secondId();
                    int quantity = network.take(source, Math.min(TRANSFER_RATE, needed));
                    if (quantity == 0) return network.has(source, 1) ? WORKING : SOURCE;
                    if (first) current.first += quantity; else current.second += quantity;
                    visualInterval = network.flowTicks(quantity);
                }
            }
            case PROCESSING -> {
                current.worked = Math.min(current.processingTicks(), current.worked + STEP_TICKS);
                if (current.worked == current.processingTicks()) {
                    if (current.mode == EXTRACT || current.mode == MIX) {
                        current.result = current.resultTarget();
                        beforeOutput = current.result;
                        current.first = current.second = 0;
                        current.phase = OUTGOING;
                    } else current.phase = DELIVERY;
                }
            }
            case OUTGOING -> {
                if (current.result == 0) {
                    if (current.mode == MIX) {
                        completedMixes.merge(current.resultId(), 1L, (left, right) -> left == Long.MAX_VALUE ? left : left + right);
                        if (queued > 0 && --queued == 0) running = false;
                    } else if (current.mode == EXTRACT) {
                        // Finish migrated raw batches before switching the former extractor to mixing.
                        mode = MIX;
                        running = false;
                    }
                    batch = null;
                    setChanged();
                }
                else {
                    int portion = Math.min(TRANSFER_RATE, current.result);
                    int quantity = network.put(current.resultId(), portion);
                    if (quantity == 0) return network.canOutput(current.resultId(), portion) ? WORKING : DESTINATION;
                    current.result -= quantity;
                    visualInterval = network.flowTicks(quantity);
                }
            }
            case DELIVERY -> {
                if (current.mode == BOTTLE && !getItem(GLASS).is(Items.GLASS_BOTTLE)) return SOURCE;
                ItemStack item = current.item();
                if (!outputAccepts(item, memory)) return OUTPUT_FULL;
                if (memory == null || memory.deposit(item) != 1) {
                    ItemStack output = getItem(OUTPUT);
                    if (output.isEmpty()) setItem(OUTPUT, item);
                    else output.grow(1);
                }
                if (current.mode == BOTTLE) removeItem(GLASS, 1);
                batch = null;
                setChanged();
            }
            default -> throw new IllegalStateException("Invalid extraction stage " + current.phase);
        }
        return WORKING;
    }
    private boolean outputAccepts(ItemStack item, CollectorMemoryCoreBlockEntity memory) {
        if (memory != null && memory.canDeposit(item)) return true;
        ItemStack output = getItem(OUTPUT);
        return output.isEmpty() || ItemStack.isSameItemSameComponents(output, item)
                && output.getCount() < output.getMaxStackSize();
    }
    static int transferTicks(int quantity) { return Math.max(2, Math.ceilDiv(quantity * STEP_TICKS, TRANSFER_RATE)); }
    private void publish() {
        Chamber next = !assembled ? CLOSED : batch == null ? OPEN_EMPTY
                : new Chamber(true, batch.phase, batch.mode, color(batch.firstId()), color(batch.secondId()),
                        color(batch.resultId()), batch.first, batch.second, batch.result,
                        beforeFirst, beforeSecond, beforeOutput, batch.resultTarget(), visualChanged, visualInterval,
                        batch.worked, batch.processingTicks(), running && status == WORKING);
        if (next.equals(chamber)) return;
        chamber = next;
        if (level instanceof ServerLevel server)
            server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }
    private static int color(String id) {
        var liquid = CollectorExtractCatalog.get(id);
        return liquid == null ? -1 : liquid.color();
    }
    void dismantle(ServerLevel server) {
        markShell(server, false);
        if (batch == null) return;
        if (batch.mode == EXTRACT && batch.phase == PROCESSING) {
            dropLiquid(server, batch.resultId(), batch.resultTarget());
        } else if (batch.phase == OUTGOING) {
            dropLiquid(server, batch.resultId(), batch.result);
        } else {
            dropLiquid(server, batch.firstId(), batch.first);
            dropLiquid(server, batch.secondId(), batch.second);
        }
        batch = null;
    }
    private void dropLiquid(ServerLevel server, String liquid, int volume) {
        ItemStack sealed = CollectorEssenceTank.seal(liquid, volume);
        if (!sealed.isEmpty()) Block.popResource(server, worldPosition, sealed);
    }
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider registries = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();

        super.saveAdditional(output);
        com.mdk.cosmetic.platform.LegacyValues.saveItems(tag, items, registries);
        tag.put("Memory", link.save());
        tag.putInt("Mode", mode);
        tag.putInt("Blend", selected);
        tag.putInt("Raw", rawSelection);
        tag.putInt("Fuel", fuel);
        tag.putInt("SpeedLevel", speedLevel);
        tag.putInt("QueuedMixes", queued);
        tag.putLong("AutomatedCraftAfter", automatedCraftAfter);
        var progress = new CompoundTag();
        completedMixes.forEach(progress::putLong);
        tag.put("CompletedMixes", progress);
        tag.putBoolean("Running", running);
        if (batch != null) tag.put("Batch", batch.save());
    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider registries = input.lookup();

        super.loadAdditional(input);
        items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        com.mdk.cosmetic.platform.LegacyValues.loadItems(tag, items, registries);
        link.load(tag.getCompoundOrEmpty("Memory"));
        mode = Math.clamp(tag.getIntOr("Mode", 0), EXTRACT, REFINE);
        selected = Math.clamp(tag.getIntOr("Blend", 0), 0, CollectorExtractCatalog.BLENDS.size() - 1);
        rawSelection = tag.contains("Raw") ? Math.clamp(tag.getIntOr("Raw", 0), -1, CollectorExtractCatalog.EXTRACTS.size() - 1) : -1;
        running = tag.getBooleanOr("Running", false);
        batch = tag.contains("Batch") ? CollectorExtractionBatch.load(tag.getCompoundOrEmpty("Batch")) : null;
        speedLevel = Math.clamp(tag.getIntOr("SpeedLevel", 0), 1, CollectorMachineSpeed.MAX);
        fuel = Math.clamp(tag.getIntOr("Fuel", 0), 0, SHARD_TICKS);
        queued = mode == MIX ? Math.max(0, tag.getIntOr("QueuedMixes", 0)) : 0;
        automatedCraftAfter = Math.max(0, tag.getLongOr("AutomatedCraftAfter", 0L));
        completedMixes.clear();
        var progress = tag.getCompoundOrEmpty("CompletedMixes");
        for (String id : progress.keySet()) {
            if (CollectorExtractCatalog.blendIndex(id) >= 0) completedMixes.put(id, Math.max(0, progress.getLongOr(id, 0L)));
        }
        if (mode == EXTRACT && (batch == null || batch.mode != EXTRACT)) {
            mode = MIX;
            running = false;
        }
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putBoolean("Assembled", chamber.assembled());
        tag.putBoolean("Working", chamber.working());
        tag.putLong("Changed", chamber.changed());
        tag.putIntArray("Chamber", new int[]{chamber.phase(), chamber.mode(), chamber.firstColor(), chamber.secondColor(),
                chamber.resultColor(), chamber.first(), chamber.second(), chamber.output(), chamber.beforeFirst(),
                chamber.beforeSecond(), chamber.beforeOutput(), chamber.targetVolume(), chamber.interval(),
                chamber.worked(), chamber.processTicks()});
        return tag;
    }
    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input, HolderLookup.Provider registries) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        var values = tag.getIntArray("Chamber").orElse(new int[0]);
        chamber = values.length != 15 ? CLOSED : new Chamber(tag.getBooleanOr("Assembled", false), values[0], values[1], values[2],
                values[3], values[4], values[5], values[6], values[7], values[8], values[9], values[10], values[11],
                tag.getLongOr("Changed", 0L), values[12], values[13], values[14], tag.getBooleanOr("Working", false));
    }
    @Override public void onDataPacket(Connection connection, net.minecraft.world.level.storage.ValueInput input,
                                       HolderLookup.Provider registries) {
        handleUpdateTag(input, registries);
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
