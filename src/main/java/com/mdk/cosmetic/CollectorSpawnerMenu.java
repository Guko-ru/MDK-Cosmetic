package com.mdk.cosmetic;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class CollectorSpawnerMenu extends AbstractContainerMenu {
    public static final int SYM_TOGGLE = 2, TOGGLE = 0, BORDERS = 1;
    public static final int UNLOCK = 100, SELECT = 500, BUY = 900, TUNE = 1000, MIX = 2000, PORTION = 4000;
    private static final int OWNED = 26;
    private final CollectorSpawnerBlockEntity spawner;
    private final SimpleContainer offering = new SimpleContainer(1);
    private final ContainerData state;
    private int error;

    public CollectorSpawnerMenu(int id, Inventory inventory) { this(id, inventory, null); }

    CollectorSpawnerMenu(int id, Inventory inventory, CollectorSpawnerBlockEntity spawner) {
        super(CollectorSpawnerRegistry.MENU.get(), id);
        this.spawner = spawner;
        int size = OWNED + (CollectorSpawnerCatalog.entries().size() + 14) / 15;
        state = spawner == null ? new SimpleContainerData(size) : new ContainerData() {
            @Override public int get(int index) { return serverValue(index); }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return size; }
        };
        addDataSlots(state);
        addSlot(new Slot(offering, 0, 176, 157));
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, 9 + row * 9 + col, 26 + col * 18, 212 + row * 18));
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 26 + col * 18, 270));
    }

    private int serverValue(int i) {
        if (i >= OWNED) {
            int offset = (i - OWNED) * 15, mask = 0;
            for (int bit = 0; bit < 15; bit++) if (spawner.owned(offset + bit)) mask |= 1 << bit;
            return mask;
        }
        if (i >= 19 && i < 26) return spawner.value(i - 19);
        if (i >= 12 && i < 19) return spawner.purchased(i - 12);
        if (i >= 8 && i < 11) return spawner.portion(i - 8);
        if (i >= 5 && i < 8) return spawner.species(i - 5);
        return switch (i) {
            case 0 -> spawner.flags();
            case 1 -> spawner.available();
            case 2 -> spawner.chosen();
            case 3 -> spawner.remaining();
            case 4 -> spawner.active() ? 1 : 0;
            case 11 -> error;
            default -> 0;
        };
    }

    public boolean enabled() { return (state.get(0) & CollectorSpawnerBlockEntity.ACTIVE) != 0; }
    public boolean borders() { return (state.get(0) & CollectorSpawnerBlockEntity.BORDERS) != 0; }
    public boolean symbiosis() { return (state.get(0) & CollectorSpawnerBlockEntity.SYMBIOSIS) != 0; }
    public boolean available(int i) { return (state.get(1) & (1 << i)) != 0; }
    public int chosen() { return state.get(2); }
    public int remaining() { return state.get(3); }
    public boolean running() { return state.get(4) != 0; }
    public int species(int i) { return state.get(5 + i); }
    public int portion(int i) { return state.get(8 + i); }
    public int purchased(int i) { return state.get(12 + i); }
    public int value(int i) { return state.get(19 + i); }
    public int error() { return state.get(11); }
    public int count() { return 4 + value(0); }
    public boolean owned(int i) {
        return i >= 0 && i < CollectorSpawnerCatalog.entries().size() && (state.get(OWNED + i / 15) & (1 << (i % 15))) != 0;
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (spawner == null || !stillValid(player) || player.isSpectator()) return false;
        int count = CollectorSpawnerCatalog.entries().size();
        boolean success;
        if (id >= UNLOCK && id < UNLOCK + count) {
            success = spawner.unlock(player, id - UNLOCK, offering.getItem(0));
            offering.setChanged();
        } else if (id >= SELECT && id < SELECT + count) success = spawner.select(id - SELECT);
        else if (id >= BUY && id < BUY + 7) success = spawner.upgrade(player, id - BUY);
        else if (id >= TUNE && id < TUNE + 7 * 16) {
            spawner.tune((id - TUNE) / 16, (id - TUNE) % 16);
            success = true;
        } else if (id >= MIX && id < MIX + 3 * 256) {
            success = spawner.mix((id - MIX) / 256, (id - MIX) % 256 - 1);
        } else if (id >= PORTION && id < PORTION + 3 * 16) {
            success = spawner.portion((id - PORTION) / 16, (id - PORTION) % 16);
        } else success = switch (id) {
            case TOGGLE -> spawner.toggle(CollectorSpawnerBlockEntity.ACTIVE);
            case BORDERS -> spawner.toggle(CollectorSpawnerBlockEntity.BORDERS);
            case SYM_TOGGLE -> spawner.toggle(CollectorSpawnerBlockEntity.SYMBIOSIS);
            default -> false;
        };
        error = success ? 0 : id >= BUY && id < BUY + 7 ? 2 : id >= UNLOCK && id < UNLOCK + count ? 1 : 3;
        broadcastChanges();
        return success;
    }

    @Override public boolean stillValid(Player player) {
        if(spawner!=null){var valid=CollectorShipAccess.valid(spawner,player);if(valid!=null)return valid;}
        return spawner == null || player.level().getBlockEntity(spawner.getBlockPos()) == spawner
                && player.distanceToSqr(Vec3.atCenterOf(spawner.getBlockPos())) <= 64;
    }

    @Override public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide()) clearContainer(player, offering);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var copy = stack.copy();
        if (!(index == 0 ? moveItemStackTo(stack, 1, slots.size(), true) : moveItemStackTo(stack, 0, 1, false))) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return copy;
    }
}
