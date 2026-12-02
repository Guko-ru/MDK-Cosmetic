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
import net.minecraft.world.item.Items;

public final class CollectorExtractorMenu extends AbstractContainerMenu {
    public static final int CHOOSE = 16, RAW = 64, TOGGLE = 8;
    private static final int PROGRESS = 7, PHASE = 8, POWER = 9, FUEL_TICKS = 10, SPEED = 11, BALANCE_START = 12;
    private static final int STOCK_START = BALANCE_START + 4 * CollectorExtractCatalog.LIQUIDS.size();
    private static final int COUNT = STOCK_START + 4 * CollectorExtractCatalog.EXTRACTS.size();
    private final Container machine;
    private final ContainerData state;

    public CollectorExtractorMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(CollectorExtractor.SLOTS), new SimpleContainerData(COUNT));
    }
    CollectorExtractorMenu(int id, Inventory inventory, CollectorExtractor extractor) {
        this(id, inventory, extractor, new ContainerData() {
            @Override public int get(int index) {
                return switch (index) {
                    case 0 -> extractor.mode();
                    case 1 -> extractor.selected();
                    case 2 -> extractor.status();
                    case 3 -> extractor.running() ? 1 : 0;
                    case 4 -> Math.min(32767, extractor.tankCount());
                    case 5 -> extractor.linked() ? 1 : 0;
                    case 6 -> extractor.rawSelection();
                    case SPEED -> extractor.speedLevel();
                    case PROGRESS -> extractor.progress();
                    case PHASE -> extractor.phase();
                    case POWER -> extractor.powered() ? 1 : 0;
                    case FUEL_TICKS -> extractor.fuel();
                    default -> {
                        int offset = index < STOCK_START ? index - BALANCE_START : index - STOCK_START;
                        long quantity = index < STOCK_START ? extractor.balance(offset / 4) : extractor.rawStock(offset / 4);
                        yield (short) (quantity >>> (offset % 4 * 16));
                    }
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return COUNT; }
        });
    }
    private CollectorExtractorMenu(int id, Inventory inventory, Container machine, ContainerData state) {
        super(CollectorEssenceIndustry.MENU.get(), id);
        this.machine = machine;
        this.state = state;
        for (int i = 0; i < CollectorExtractor.SLOTS; i++) {
            final int index = i;
            int x = switch (i) {
                case CollectorExtractor.RAW -> 226;
                case CollectorExtractor.GLASS -> 305;
                case CollectorExtractor.OUTPUT -> 360;
                default -> 252;
            };
            addSlot(new Slot(machine, i, x, 153) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return index == CollectorExtractor.GLASS && stack.is(Items.GLASS_BOTTLE)
                            || index == CollectorExtractor.FUEL && !powered() && stack.is(MDKCosmetic.POWER_ESSENCE.get());
                }
                @Override public boolean isActive() {
                    return switch (index) {
                        case CollectorExtractor.RAW -> hasItem();
                        case CollectorExtractor.FUEL -> !powered();
                        default -> true;
                    };
                }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inventory, 9 + row * 9 + col, 231 + col * 18, 219 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 231 + col * 18, 277));
        machine.startOpen(inventory.player);
        addDataSlots(state);
    }

    public int mode() { return state.get(0); }
    public int selection() { return state.get(1); }
    public int status() { return state.get(2); }
    public boolean running() { return state.get(3) != 0; }
    public int tankCount() { return state.get(4); }
    public boolean linked() { return state.get(5) != 0; }
    public int rawSelection() { return state.get(6); }
    public int progress() { return state.get(PROGRESS); }
    public int phase() { return state.get(PHASE); }
    public boolean powered() { return state.get(POWER) != 0; }
    public int speedLevel() { return Math.max(1, state.get(SPEED)); }
    public int fuelTicks() { return state.get(FUEL_TICKS); }
    public long balance(String liquid) {
        int catalog = CollectorExtractCatalog.index(liquid);
        return catalog < 0 ? 0 : quantity(BALANCE_START + catalog * 4);
    }
    public long rawStock(int catalog) {
        return catalog < 0 || catalog >= CollectorExtractCatalog.EXTRACTS.size() ? 0 : quantity(STOCK_START + catalog * 4);
    }
    private long quantity(int start) {
        long amount = 0;
        for (int i = 0; i < 4; i++) amount |= (state.get(start + i) & 0xFFFFL) << (i * 16);
        return amount;
    }

    @Override public boolean stillValid(Player player) {
        return !(machine instanceof CollectorExtractor extractor) || extractor.canUse(player);
    }
    @Override public void removed(Player player) {
        super.removed(player);
        machine.stopOpen(player);
    }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (!(machine instanceof CollectorExtractor extractor) || !stillValid(player)) return false;
        if (id >= CollectorExtractor.MIX && id <= CollectorExtractor.REFINE)
            extractor.configure(id, extractor.selected());
        else if (id == TOGGLE) extractor.toggle();
        else if (id == 9) return extractor.upgrade(player);
        else if (id >= CHOOSE && id - CHOOSE < CollectorExtractCatalog.BLENDS.size())
            extractor.configure(extractor.mode(), id - CHOOSE);
        else if (id >= RAW && id - RAW < CollectorExtractCatalog.EXTRACTS.size() && extractor.mode() == CollectorExtractor.EXTRACT)
            extractor.chooseRaw(extractor.rawSelection() == id - RAW ? -1 : id - RAW);
        else return false;
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), old = stack.copy();
        if (index < CollectorExtractor.SLOTS) {
            if (!moveItemStackTo(stack, CollectorExtractor.SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            int target = stack.is(MDKCosmetic.POWER_ESSENCE.get()) ? CollectorExtractor.FUEL : CollectorExtractor.GLASS;
            if (!getSlot(target).isActive() || !moveItemStackTo(stack, target, target + 1, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return old;
    }
}
