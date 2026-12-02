package com.mdk.cosmetic;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class CollectorGeologyMenu extends AbstractContainerMenu {
    public static final int MAX_TIER = CollectorGeologyBlockEntity.MAX_TIER;
    public static final int INPUT = CollectorGeologyBlockEntity.INPUT;
    public static final int FUEL = CollectorGeologyBlockEntity.FUEL;
    private final Container machine;
    private final ContainerData data;

    public CollectorGeologyMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(CollectorGeologyBlockEntity.SIZE), new SimpleContainerData(10));
    }
    CollectorGeologyMenu(int id, Inventory inventory, Container machine, ContainerData data) {
        super(CollectorGeology.MENU.get(), id);
        this.machine = machine;
        this.data = data;
        machine.startOpen(inventory.player);
        for (int slot = 0; slot < CollectorGeologyBlockEntity.SIZE; slot++) {
            int which = slot;
            addSlot(new Slot(machine, slot, 237 + slot * 46, 95) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return which == FUEL && isActive() && stack.is(MDKCosmetic.POWER_ESSENCE.get())
                            || which == INPUT && (crusher() ? OreCrushing.accepts(stack) : compressor() ? CollectorGeology.liquidFor(stack) != null : CollectorGeology.Stone.accepts(stack));
                }
                @Override public boolean isActive() {
                    if (which == FUEL) return !powered();
                    return !compressor() || which < CollectorGeologyBlockEntity.MAIN;
                }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inventory, 9 + row * 9 + col, 230 + col * 18, 218 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 230 + col * 18, 275));
        addDataSlots(data);
    }

    public boolean compressor() { return data.get(0) == 1; }
    public boolean crusher() { return data.get(0) == 2; }
    public int selection() { return data.get(1); }
    public int tier() { return Math.max(1, data.get(2)); }
    public int status() { return data.get(3); }
    public int progress() { return data.get(4); }
    public int fuelSeconds() { return (data.get(5) + 19) / 20; }
    public boolean enabled() { return data.get(6) != 0; }
    public boolean powered() { return data.get(7) != 0; }
    public boolean storageAvailable() { return data.get(8) != 0; }
    public boolean memoryTransfer() { return data.get(9) != 0; }
    public static int upgradeCost(int level) { return CollectorMachineSpeed.cost(level); }

    @Override public boolean stillValid(Player player) { return machine.stillValid(player); }
    @Override public void removed(Player player) {
        super.removed(player);
        machine.stopOpen(player);
    }
    @Override public boolean clickMenuButton(Player player, int id) {
        return player instanceof ServerPlayer actor && machine instanceof CollectorGeologyBlockEntity entity && entity.control(actor, id);
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.isActive()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        var original = stack.copy();
        int machineSlots = CollectorGeologyBlockEntity.SIZE;
        if (index < machineSlots) {
            if (!moveItemStackTo(stack, machineSlots, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            int target = stack.is(MDKCosmetic.POWER_ESSENCE.get()) ? FUEL : INPUT;
            if (!getSlot(target).isActive() || !moveItemStackTo(stack, target, target + 1, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
