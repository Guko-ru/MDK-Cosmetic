package com.mdk.cosmetic;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class CollectorFarmMenu extends AbstractContainerMenu {
    private static final int INPUT = 9;
    private static final int OUTPUT = 18;
    private static final int PLAYER = 27;
    private final CollectorFarmBlockEntity farm;
    private final ContainerData data;

    public CollectorFarmMenu(int id, Inventory inventory) {
        this(id, inventory, null, new SimpleContainer(18), new SimpleContainer(9), new SimpleContainerData(7));
    }

    CollectorFarmMenu(int id, Inventory inventory, CollectorFarmBlockEntity farm,
            Container buffer, Container filter, ContainerData data) {
        super(CollectorFarm.MENU.get(), id);
        this.farm = farm;
        this.data = data;
        for (int i = 0; i < 9; i++) {
            addSlot(new Slot(filter, i, 27 + i * 18, 77) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
                @Override public boolean mayPickup(Player player) { return false; }
            });
        }
        for (int i = 0; i < 9; i++) {
            addSlot(new Slot(buffer, i, 27 + i * 18, 122) {
                @Override public boolean mayPlace(ItemStack stack) { return plantable(stack); }
            });
        }
        for (int i = 0; i < 9; i++) {
            addSlot(new Slot(buffer, i + 9, 27 + i * 18, 163) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
        }
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++)
            addSlot(new Slot(inventory, 9 + row * 9 + column, 27 + column * 18, 215 + row * 18));
        for (int column = 0; column < 9; column++)
            addSlot(new Slot(inventory, column, 27 + column * 18, 273));
        addDataSlots(data);
    }

    @Override public boolean stillValid(Player player) { return farm == null || farm.stillValid(player); }
    public boolean trees() { return data.get(0) != 0; }
    public int size() { return data.get(1); }
    public boolean enabled() { return data.get(2) != 0; }
    public int workStatus() { return data.get(3); }
    public boolean linked() { return data.get(4) != 0; }
    public int memoryStatus() { return data.get(5); }
    public int queued() { return data.get(6); }
    public int minSize() { return trees() ? 5 : 4; }
    public int maxSize() { return trees() ? 20 : 10; }

    private boolean plantable(ItemStack stack) { return CollectorFarmPlants.supports(stack, trees()); }

    @Override public void clicked(int slot, int button, ContainerInput type, Player player) {
        if (!stillValid(player)) return;
        if (slot >= 0 && slot < INPUT) {
            if (farm != null) {
                if (type == ContainerInput.PICKUP) farm.setFilter(slot, button == 1 ? ItemStack.EMPTY : getCarried());
                if (type == ContainerInput.QUICK_MOVE) farm.setFilter(slot, ItemStack.EMPTY);
                if (type == ContainerInput.SWAP && button >= 0 && button < 9) farm.setFilter(slot, player.getInventory().getItem(button));
                broadcastChanges();
            }
            return;
        }
        super.clicked(slot, button, type, player);
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (farm == null || !stillValid(player) || player.isSpectator()) return false;
        if (id == 0) farm.toggle();
        else if (id == 1) farm.clearLink();
        else if (id >= 100 + minSize() && id <= 100 + maxSize()) farm.size(id - 100);
        else return false;
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || index < INPUT || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        var item = slot.getItem();
        if (item.isEmpty()) return ItemStack.EMPTY;
        var before = item.copy();
        if (index < PLAYER) {
            if (!moveItemStackTo(item, PLAYER, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!plantable(item) || !moveItemStackTo(item, INPUT, OUTPUT, false)) return ItemStack.EMPTY;
        if (item.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, item);
        return before;
    }
}
