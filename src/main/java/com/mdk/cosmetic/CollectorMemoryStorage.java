package com.mdk.cosmetic;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;

final class CollectorMemoryStorage extends SnapshotParticipant<Map<ItemVariant, Long>> implements Storage<ItemVariant> {
    private final CollectorMemoryCoreBlockEntity core;
    private final Map<ItemVariant, Long> changes = new LinkedHashMap<>();

    CollectorMemoryStorage(CollectorMemoryCoreBlockEntity core) {
        this.core = core;
    }

    @Override public boolean supportsInsertion() { return available(); }
    @Override public boolean supportsExtraction() { return available(); }

    private boolean available() {
        var level = core.getLevel();
        return level != null && !level.isClientSide() && !core.isRemoved()
                && level.getBlockEntity(core.getBlockPos()) == core && core.automationReady();
    }

    private long amount(ItemVariant resource) {
        int index = core.automationIndex(resource.toStack());
        return core.countAt(index) + changes.getOrDefault(resource, 0L);
    }

    @Override
    public long insert(ItemVariant resource, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maximum);
        if (maximum == 0 || !available()) return 0;
        long moved = Math.min(maximum, CollectorMemoryCoreBlockEntity.MAX_PER_TYPE - amount(resource));
        if (moved > 0) record(resource, moved, transaction);
        return moved;
    }

    @Override
    public long extract(ItemVariant resource, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maximum);
        if (maximum == 0 || !available()) return 0;
        long moved = Math.min(maximum, amount(resource));
        if (moved > 0) record(resource, -moved, transaction);
        return moved;
    }

    private void record(ItemVariant item, long change, TransactionContext transaction) {
        updateSnapshots(transaction);
        long updated = changes.getOrDefault(item, 0L) + change;
        if (updated == 0) changes.remove(item);
        else changes.put(item, updated);
    }

    @Override
    public Iterator<StorageView<ItemVariant>> iterator() {
        if (!available()) return java.util.Collections.emptyIterator();
        var types = new LinkedHashSet<ItemVariant>();
        for (int slot = 0; slot < core.types(); slot++) types.add(ItemVariant.of(core.view(slot)));
        types.addAll(changes.keySet());
        return types.stream().<StorageView<ItemVariant>>map(View::new).iterator();
    }

    @Override protected Map<ItemVariant, Long> createSnapshot() { return new LinkedHashMap<>(changes); }

    @Override protected void readSnapshot(Map<ItemVariant, Long> snapshot) {
        changes.clear();
        changes.putAll(snapshot);
    }

    @Override protected void onFinalCommit() {
        if (changes.isEmpty()) return;
        core.applyTransferChanges(changes);
        changes.clear();
    }

    private final class View implements StorageView<ItemVariant> {
        private final ItemVariant item;

        View(ItemVariant item) { this.item = item; }

        @Override public boolean isResourceBlank() { return false; }
        @Override public ItemVariant getResource() { return item; }
        @Override public long getAmount() { return available() ? amount(item) : 0; }
        @Override public long getCapacity() { return CollectorMemoryCoreBlockEntity.MAX_PER_TYPE; }

        @Override public long extract(ItemVariant type, long maximum, TransactionContext transaction) {
            return item.equals(type) ? CollectorMemoryStorage.this.extract(type, maximum, transaction) : 0;
        }
    }
}

