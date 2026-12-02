package com.mdk.cosmetic;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class CollectorPedestalMenu extends AbstractContainerMenu {
    private final CollectorWeaponPedestal.Stand stand;
    public CollectorPedestalMenu(int id, Inventory inventory) { this(id, inventory, null); }
    CollectorPedestalMenu(int id, Inventory inventory, CollectorWeaponPedestal.Stand stand) {
        super(CollectorWeaponPedestal.MENU.get(), id);
        this.stand = stand;
        Container container = stand == null ? new SimpleContainer(1) : stand.weapon;
        addSlot(new Slot(container, 0, 374, 279) {
            @Override public boolean mayPlace(ItemStack stack) { return PedestalSkills.accepts(stack); }
            @Override public int getMaxStackSize() { return 1; }
        });
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inventory, 9 + row * 9 + col, 15 + col * 18, 239 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 15 + col * 18, 297));
    }
    public ItemStack weapon() { return getSlot(0).getItem(); }
    @Override public boolean stillValid(Player player) { return stand == null || stand.usable(player); }
    @Override public boolean clickMenuButton(Player player, int id) {
        var branches = CollectorWeaponUpgrades.Branch.values();
        if (stand == null || !stillValid(player)) return false;
        boolean bought;
        if (id == PedestalSkills.CALIBRATE_BUTTON) bought = PedestalSkills.calibrate(player, weapon());
        else if (id >= PedestalSkills.FIRST_BUTTON && id < PedestalSkills.FIRST_BUTTON + PedestalSkills.Skill.values().length)
            bought = PedestalSkills.purchase(player, weapon(), PedestalSkills.Skill.values()[id - PedestalSkills.FIRST_BUTTON]);
        else bought = id >= 0 && id < branches.length && CollectorWeaponUpgrades.purchase(player, weapon(), branches[id]);
        if (!bought) return false;
        if (player instanceof net.minecraft.server.level.ServerPlayer learner && id != PedestalSkills.CALIBRATE_BUTTON) {
            CollectorAdvancementEvents.award(learner, "pedestal/first_rune");
            int rank = id < PedestalSkills.FIRST_BUTTON ? CollectorWeaponUpgrades.level(weapon(), branches[id])
                    : PedestalSkills.level(weapon(), PedestalSkills.Skill.values()[id - PedestalSkills.FIRST_BUTTON]);
            if (rank >= 101) CollectorAdvancementEvents.award(learner, "pedestal/endless");
        }
        getSlot(0).setChanged();
        broadcastChanges();
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = getSlot(index);
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack before = stack.copy();
        if (index == 0 ? !moveItemStackTo(stack, 1, slots.size(), true)
                : !PedestalSkills.accepts(stack) || !moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return before;
    }
}
