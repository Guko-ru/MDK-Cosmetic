package com.mdk.cosmetic;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class CollectorAutocraftSpireBlockEntity extends BlockEntity {
    private @Nullable BlockPos core;
    private long start = -1;
    private final ItemStack[] display = new ItemStack[9];

    public CollectorAutocraftSpireBlockEntity(BlockPos pos, BlockState state) {
        super(MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE_BE.get(), pos, state);
        Arrays.fill(display, ItemStack.EMPTY);
    }

    public @Nullable BlockPos core() { return core; }
    public long start() { return start; }
    public ItemStack item(int index) { return display[index]; }

    void serverTick() {
        if (!(getLevel() instanceof ServerLevel level) || (level.getGameTime() & 15) != (getBlockPos().asLong() & 15)) return;
        BlockPos next = CollectorAutocraftSpire.connection(level, getBlockPos());
        if (!Objects.equals(core, next)) {
            core = next;
            start = -1;
            Arrays.fill(display, ItemStack.EMPTY);
            CollectorResonanceData.sync(this);
        }
        CollectorAutocraftSpire.updateLights(level, getBlockPos(), next != null);
    }

    void animate(BlockPos source, List<ItemStack> items) {
        if (!(getLevel() instanceof ServerLevel level)) return;
        core = source;
        start = level.getGameTime();
        for (int slot = 0; slot < display.length; slot++) {
            ItemStack stack = items.get(slot);
            display[slot] = stack.isEmpty() ? ItemStack.EMPTY : new ItemStack(stack.getItem());
        }
        CollectorAutocraftSpire.updateLights(level, getBlockPos(), true);
        CollectorResonanceData.sync(this);
    }

    void stopCast() {
        if (start < 0) return;
        start = -1;
        Arrays.fill(display, ItemStack.EMPTY);
        CollectorResonanceData.sync(this);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        if (core != null) tag.putLong("CorePos", core.asLong());
        if (start >= 0 && getLevel() != null && getLevel().getGameTime() - start < CollectorMeteorAssembly.DURATION) {
            tag.putLong("Started", start);
            var items = new ListTag();
            for (ItemStack stack : display) items.add(com.mdk.cosmetic.platform.StackNbt.save(stack, registries));
            tag.put("Items", items);
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input, HolderLookup.Provider registries) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        core = tag.contains("CorePos") ? BlockPos.of(tag.getLongOr("CorePos", 0L)) : null;
        start = tag.contains("Started") ? tag.getLongOr("Started", 0L) : -1;
        ListTag items = tag.getListOrEmpty("Items");
        for (int slot = 0; slot < display.length; slot++) {
            display[slot] = slot < items.size() ? com.mdk.cosmetic.platform.StackNbt.parse(registries, items.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
        }
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection connection, net.minecraft.world.level.storage.ValueInput input,
            HolderLookup.Provider registries) {
        handleUpdateTag(input, registries);
    }
}
