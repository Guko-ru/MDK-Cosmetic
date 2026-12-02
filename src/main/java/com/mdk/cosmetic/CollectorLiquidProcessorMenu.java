package com.mdk.cosmetic;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class CollectorLiquidProcessorMenu extends AbstractContainerMenu {
    private static final int COUNT = 7;
    private final Container machine;
    private final ContainerData data;

    public CollectorLiquidProcessorMenu(int id, Inventory player) {
        this(id, player, new SimpleContainer(CollectorLiquidProcessor.SLOTS), new SimpleContainerData(COUNT));
    }
    CollectorLiquidProcessorMenu(int id, Inventory player, CollectorLiquidProcessor processor) {
        this(id, player, processor, new ContainerData() {
            @Override public int get(int index) {
                return switch (index) {
                    case 0 -> processor.status();
                    case 1 -> processor.wood() ? 1 : 0;
                    case 2 -> processor.running() ? 1 : 0;
                    case 3 -> processor.powered() ? 1 : 0;
                    case 4 -> processor.fuel();
                    case 5 -> Math.min(32767, processor.tanks());
                    case 6 -> processor.speedLevel();
                    default -> 0;
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return COUNT; }
        });
    }
    private CollectorLiquidProcessorMenu(int id, Inventory player, Container machine, ContainerData data) {
        super(CollectorEssenceIndustry.PROCESSOR_MENU.get(), id);
        this.machine = machine;
        this.data = data;
        machine.startOpen(player.player);
        addSlot(new Slot(machine, CollectorLiquidProcessor.RAW, 74, 64) {
            @Override public boolean mayPlace(ItemStack stack) { return CollectorLiquidProcessor.accepts(wood(), stack); }
        });
        addSlot(new Slot(machine, CollectorLiquidProcessor.FUEL, 135, 64) {
            @Override public boolean mayPlace(ItemStack stack) { return isActive() && stack.is(MDKCosmetic.POWER_ESSENCE.get()); }
            @Override public boolean isActive() { return !powered(); }
        });
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) {
            addSlot(new Slot(player, 9 + row * 9 + col, 31 + col * 18, 128 + row * 18));
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(player, col, 31 + col * 18, 186));
        addDataSlots(data);
    }
    public int speedLevel() { return Math.max(1, data.get(6)); }
    public int status() { return data.get(0); }
    public boolean wood() { return data.get(1) != 0; }
    public boolean running() { return data.get(2) != 0; }
    public boolean powered() { return data.get(3) != 0; }
    public int fuelTicks() { return data.get(4); }
    public int tanks() { return data.get(5); }
    @Override public boolean stillValid(Player player) {
        return !(machine instanceof CollectorLiquidProcessor processor) || processor.canUse(player);
    }
    @Override public void removed(Player player) {
        super.removed(player);
        machine.stopOpen(player);
    }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (!(machine instanceof CollectorLiquidProcessor press) || !stillValid(player) || player.isSpectator()) return false;
        if (id == 1) return press.upgrade(player);
        if (id != 0) return false;
        press.toggle();
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.isActive() || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), old = stack.copy();
        if (index < CollectorLiquidProcessor.SLOTS) {
            if (!moveItemStackTo(stack, CollectorLiquidProcessor.SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            int target = stack.is(MDKCosmetic.POWER_ESSENCE.get()) ? CollectorLiquidProcessor.FUEL : CollectorLiquidProcessor.RAW;
            if (!getSlot(target).isActive() || !moveItemStackTo(stack, target, target + 1, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return old;
    }
}
