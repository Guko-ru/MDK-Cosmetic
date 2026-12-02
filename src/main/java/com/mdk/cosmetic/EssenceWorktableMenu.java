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

/** Two input/output pairs followed by the player's ordinary 36-slot inventory. */
public final class EssenceWorktableMenu extends AbstractContainerMenu {
    public static final int PLAYER_START = 5, HOTBAR_START = 32, PLAYER_END = 41;
    private final Container inventory;
    private final ContainerData data;
    public EssenceWorktableMenu(int id, Inventory inv) {
        this(id, inv, new SimpleContainer(5), new SimpleContainerData(3));
    }
    public EssenceWorktableMenu(int id, Inventory inv, Container inventory, ContainerData data) {
        super(MDKCosmetic.ESSENCE_WORKTABLE_MENU.get(), id);
        checkContainerSize(inventory, 5); checkContainerDataCount(data, 3);
        this.inventory = inventory; this.data = data;
        for (int channel = 0; channel < 2; channel++) {
            final int input = channel * 2;
            int y = 39 + channel * 58;
            addSlot(new Slot(inventory, input, 27, y) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return stack.is(input==0?MDKCosmetic.CHARGED_POWER_ESSENCE.get():MDKCosmetic.PURIFIED_COLLECTOR_COIN.get());
                }
            });
            addSlot(new Slot(inventory, input + 1, 132, y) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
        }
        addSlot(new Slot(inventory,4,146,67){
            @Override public boolean isActive(){return !connected();}
            @Override public boolean mayPlace(ItemStack s){return isActive()&&s.is(MDKCosmetic.POWER_ESSENCE.get());}
            @Override public boolean mayPickup(Player p){return isActive();}
        });
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, 136 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inv, col, 8 + col * 18, 194));
        addDataSlots(data);
    }
    public boolean connected(){return data.get(2)!=0;}
    public int getProgress() { return getProgress(0); }
    public int getProgress(int channel) { return Math.clamp(data.get(channel), 0, EssenceWorktableBlockEntity.CYCLE_TICKS); }
    @Override public boolean stillValid(Player player) { return inventory.stillValid(player); }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.isActive() || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), result = stack.copy();
        if (index < PLAYER_START) {
            if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END, true)) return ItemStack.EMPTY;
        } else if (stack.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())) {
            if (!moveItemStackTo(stack,0,1,false)) return ItemStack.EMPTY;
        } else if (stack.is(MDKCosmetic.POWER_ESSENCE.get()) && slots.get(4).isActive()) {
            if (!moveItemStackTo(stack, 4, 5, false)) return ItemStack.EMPTY;
        } else if (stack.is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get())) {
            if (!moveItemStackTo(stack, 2, 3, false)) return ItemStack.EMPTY;
        } else if (index < HOTBAR_START) {
            if (!moveItemStackTo(stack, HOTBAR_START, PLAYER_END, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        if (stack.getCount() == result.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack); return result;
    }
}
