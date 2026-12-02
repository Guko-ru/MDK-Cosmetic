package com.mdk.cosmetic.platform;

import com.mdk.cosmetic.CollectorMemoryAutomation;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorRecyclerBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class FabricItemHandlers {
    private FabricItemHandlers() {}

    public interface Handler {
        int getSlots();
        ItemStack getStackInSlot(int slot);
        int getSlotLimit(int slot);
        boolean isItemValid(int slot, ItemStack stack);
        ItemStack insertItem(int slot, ItemStack stack, boolean simulate);
        ItemStack extractItem(int slot, int amount, boolean simulate);
    }

    public static Handler find(Level level, BlockPos pos, Direction face) {
        if (!level.hasChunkAt(pos)) return null;
        var entity = level.getBlockEntity(pos);
        if (entity instanceof CollectorMemoryCoreBlockEntity
                || CollectorMemoryAutomation.casingCore(level, pos, false) != null) {
            return CollectorMemoryAutomation.handler(level, pos);
        }
        if (entity instanceof CollectorRecyclerBlockEntity recycler) return recycler.handler(face);
        var storage = ItemStorage.SIDED.find(level, pos, face);
        return storage == null ? null : new StorageHandler(storage);
    }

    public static ItemStack insertItemStacked(Handler handler, ItemStack stack, boolean simulate) {
        ItemStack remaining = stack;
        if (remaining.isEmpty()) return ItemStack.EMPTY;
        if (handler instanceof StorageHandler storage) return storage.insertItem(storage.insertionSlot(), stack, simulate);

        for (int i = 0; i < handler.getSlots() && !remaining.isEmpty(); i++) {
            if (ItemStack.isSameItemSameComponents(handler.getStackInSlot(i), remaining))
                remaining = handler.insertItem(i, remaining, simulate);
        }
        for (int i = 0; i < handler.getSlots() && !remaining.isEmpty(); i++) {
            if (handler.getStackInSlot(i).isEmpty()) remaining = handler.insertItem(i, remaining, simulate);
        }
        return remaining;
    }

    private static final class StorageHandler implements Handler {
        private final Storage<ItemVariant> storage;
        private final List<StorageView<ItemVariant>> occupied;

        StorageHandler(Storage<ItemVariant> storage) {
            this.storage = storage;
            occupied = new ArrayList<>();
            for (StorageView<ItemVariant> view : storage.nonEmptyViews()) occupied.add(view);
        }

        int insertionSlot() { return occupied.size(); }
        @Override public int getSlots() { return occupied.size() + 1; }

        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot < 0 || slot >= occupied.size()) return ItemStack.EMPTY;
            var view = occupied.get(slot);
            return view.isResourceBlank() || view.getAmount() == 0 ? ItemStack.EMPTY
                    : view.getResource().toStack((int) Math.min(Integer.MAX_VALUE, view.getAmount()));
        }

        @Override
        public int getSlotLimit(int slot) {
            if (slot == insertionSlot()) return Integer.MAX_VALUE;
            return slot < 0 || slot >= occupied.size() ? 0 : (int) Math.min(Integer.MAX_VALUE, occupied.get(slot).getCapacity());
        }

        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return slot == insertionSlot() && !stack.isEmpty() && storage.supportsInsertion();
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack)) return stack;
            try (var transaction = Transaction.openOuter()) {
                long inserted = storage.insert(ItemVariant.of(stack), stack.getCount(), transaction);
                if (!simulate) transaction.commit();
                return inserted >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - (int) inserted);
            }
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount <= 0 || slot < 0 || slot >= occupied.size() || !storage.supportsExtraction()) return ItemStack.EMPTY;
            var view = occupied.get(slot);
            if (view.isResourceBlank()) return ItemStack.EMPTY;
            var variant = view.getResource();
            try (var transaction = Transaction.openOuter()) {
                long extracted = view.extract(variant, amount, transaction);
                if (!simulate) transaction.commit();
                return extracted == 0 ? ItemStack.EMPTY : variant.toStack((int) extracted);
            }
        }
    }
}

