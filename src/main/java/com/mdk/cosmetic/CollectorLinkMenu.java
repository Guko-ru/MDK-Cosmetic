package com.mdk.cosmetic;



import java.util.ArrayList;

import java.util.HashSet;

import java.util.List;

import java.util.Locale;

import java.util.Set;

import net.minecraft.network.chat.Component;

import net.minecraft.core.registries.BuiltInRegistries;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.Container;

import net.minecraft.world.SimpleContainer;

import net.minecraft.world.entity.player.Inventory;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.inventory.AbstractContainerMenu;

import net.minecraft.world.inventory.ContainerData;

import net.minecraft.world.inventory.ContainerInput;

import net.minecraft.world.inventory.ResultContainer;

import net.minecraft.world.inventory.ResultSlot;

import net.minecraft.world.inventory.SimpleContainerData;

import net.minecraft.world.inventory.Slot;

import net.minecraft.world.inventory.TransientCraftingContainer;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.crafting.CraftingRecipe;

import net.minecraft.world.item.crafting.RecipeHolder;

import net.minecraft.world.item.crafting.RecipeType;



/** All-in-one Collector interface. Shop at left; searchable memory, 3x3 crafting and fuel-free smelting at right. */

public final class CollectorLinkMenu extends AbstractContainerMenu {

    public static final int MEMORY_COLUMNS = 12;

    public static final int MEMORY_ROWS = 4;

    public static final int MEMORY_SIZE = MEMORY_COLUMNS * MEMORY_ROWS;

    public static final int MEMORY_START = 3;

    public static final int CRAFT_START = MEMORY_START + MEMORY_SIZE;

    public static final int CRAFT_RESULT = CRAFT_START + 9;

    public static final int SMELT_INPUT = CRAFT_RESULT + 1;

    public static final int SMELT_OUTPUT = SMELT_INPUT + 1;

    public static final int SMELT_VISIBLE_ROWS = 3;

    public static final int SMELT_ROW_Y = 214, SMELT_ROW_STEP = 23;

    public static final int SMELT_INPUT_X = 356, SMELT_OUTPUT_X = 431;

    public static final int SMELT_TOGGLE = 5000, SMELT_ADD = 5001, SMELT_UPGRADE = 5002;

    public static final int SMELT_SCROLL_UP = 5003, SMELT_SCROLL_DOWN = 5004, SMELT_SEEK = 5100;

    public static final int PLAYER_START = SMELT_INPUT + SMELT_VISIBLE_ROWS * 2;

    public static final int PLAYER_END = PLAYER_START + 36;

    private static final int SMELT_DATA = 2 + MEMORY_SIZE * 4;

    private static final int SMELT_PROGRESS_DATA = SMELT_DATA + 7;

    private static final int MEMORY_DATA_SIZE = SMELT_PROGRESS_DATA + SMELT_VISIBLE_ROWS;



    private final Container inventory;

    private final ContainerData data;

    private final ContainerData memoryData;

    private final CollectorLinkBlockEntity controller;

    private final CollectorMemoryCoreBlockEntity memory;

    private final SimpleContainer visible = new SimpleContainer(MEMORY_SIZE);

    private final TransientCraftingContainer craft = new TransientCraftingContainer(this, 3, 3);

    private final ResultContainer craftResult = new ResultContainer();

    private final Player owner;

    private final List<Integer> filtered = new ArrayList<>();

    private Set<String> itemMatches = Set.of();

    private String query = "";

    private int rowOffset;

    private boolean smelterViewing;

    private int smelterRow;

    private long seenRevision = -1;

    private boolean rouletteViewing;

    private int lastRouletteRequest;

    private int syncedRegular=-1,syncedBoosted=-1;

    private long syncedCoins=-1;



    public CollectorLinkMenu(int id, Inventory inv) {

        this(id, inv, new SimpleContainer(3), new SimpleContainerData(5), null);

    }



    public CollectorLinkMenu(int id, Inventory playerInv, Container inventory, ContainerData data,

            CollectorLinkBlockEntity controller) {

        super(MDKCosmetic.COLLECTOR_LINK_MENU.get(), id);

        checkContainerSize(inventory, 3);

        checkContainerDataCount(data, 5);

        this.inventory = inventory;

        this.data = data;

        this.controller = controller;

        this.owner = playerInv.player;

        if(controller!=null)controller.startViewing(owner);

        var connected = controller == null ? null : controller.memoryCore();

        this.memory = connected != null && connected.access().permits(owner,CollectorMemoryAccess.STORAGE) ? connected : null;

        if(this.memory!=null)ArchonEffects.bindMemory(owner,this.memory);

        this.memoryData = memory == null ? new SimpleContainerData(MEMORY_DATA_SIZE) : new ContainerData() {

            @Override public int get(int index) {

                if (index == 0) return rowOffset;

                if (index == 1) return filtered.size();

                if (index >= 2 && index < SMELT_DATA) {

                    int cell = (index - 2) / 4;

                    int word = (index - 2) % 4;

                    int indexInMemory = cellIndex(cell);

                    long count = indexInMemory < 0 ? 0 : memory.countAt(indexInMemory);

                    return (int)((count >>> (word * 16)) & 0xFFFF);

                }

                var smelter = memory.smelter();

                if (index >= SMELT_PROGRESS_DATA) return smelter.visibleProgress(smelterRow + index - SMELT_PROGRESS_DATA);

                return switch (index - SMELT_DATA) {

                    case 0 -> smelterViewing ? 1 : 0;

                    case 1 -> smelter.count() & 0xFFFF;

                    case 2 -> smelter.count() >>> 16;

                    case 3 -> smelter.level();

                    case 4 -> smelterRow & 0xFFFF;

                    case 5 -> smelterRow >>> 16;

                    case 6 -> smelterLocks(smelter);

                    default -> 0;

                };

            }

            @Override public void set(int index, int value) { }

            @Override public int getCount() { return MEMORY_DATA_SIZE; }

        };



        addSlot(new Slot(inventory, 0, 42, 140) {

            @Override public boolean mayPlace(ItemStack stack) { return stack.is(MDKCosmetic.POWER_ESSENCE.get())||stack.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())||stack.is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()); }

        });

        addSlot(new Slot(inventory, 1, 222, 140) {

            @Override public boolean mayPlace(ItemStack stack) { return false; }

            @Override public boolean mayPickup(Player player) {

                if (!isActive() || getProgress() < CollectorLinkBlockEntity.TRADE_TICKS

                        || !inventory.getItem(0).is(CollectorOffers.currency(getSelectedOffer()))

                        || inventory.getItem(0).getCount() < CollectorOffers.cost(getSelectedOffer())

                        || !ItemStack.isSameItemSameComponents(inventory.getItem(1), CollectorOffers.preview(getSelectedOffer()))

                        || inventory.getItem(1).getCount() != CollectorOffers.preview(getSelectedOffer()).getCount()) return false;

                return controller == null || controller.canCompleteTrade();

            }

            @Override public void onTake(Player player, ItemStack stack) {

                if (controller != null) controller.completeTrade(player);

                super.onTake(player, stack);

            }

        });

        addSlot(new Slot(inventory, 2, 571, 29) {

            @Override public boolean mayPlace(ItemStack stack) {

                return stack.is(MDKCosmetic.POWER_ESSENCE.get()) || stack.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get());

            }

        });



        for (int i = 0; i < MEMORY_SIZE; i++) {

            addSlot(new Slot(visible, i, 310 + (i % MEMORY_COLUMNS) * 18, 91 + (i / MEMORY_COLUMNS) * 18) {

                @Override public boolean mayPlace(ItemStack stack) { return false; }

                @Override public boolean mayPickup(Player player) { return false; }

            });

        }

        for (int i = 0; i < 9; i++)

            addSlot(new Slot(craft, i, 319 + i % 3 * 18, 207 + i / 3 * 18) {

                @Override public boolean isActive() { return craftingSlotsVisible(); }

                @Override public boolean mayPlace(ItemStack stack) { return craftingSlotsVisible(); }

                @Override public boolean mayPickup(Player player) { return craftingSlotsVisible(); }

            });

        addSlot(new ResultSlot(playerInv.player, craft, craftResult, 0, 393, 225) {

            @Override public boolean isActive() { return craftingSlotsVisible(); }

            @Override public boolean mayPickup(Player player) { return craftingSlotsVisible() && super.mayPickup(player); }

        });

        var furnace = furnaceWindow();

        for (int row = 0; row < SMELT_VISIBLE_ROWS; row++) {

            int shown = row;

            int y = SMELT_ROW_Y + row * SMELT_ROW_STEP;

            addSlot(new Slot(furnace, row * 2, SMELT_INPUT_X, y) {

                @Override public boolean isActive() { return furnaceRowVisible(shown); }

                @Override public boolean mayPlace(ItemStack stack) {

                    return isActive() && !isSmelterRowLocked(shown)

                            && (memory == null || memory.smelter().accepts(stack, owner.level()));

                }

                @Override public boolean mayPickup(Player player) { return isActive() && !isSmelterRowLocked(shown); }

            });

            addSlot(new Slot(furnace, row * 2 + 1, SMELT_OUTPUT_X, y) {

                @Override public boolean isActive() { return furnaceRowVisible(shown); }

                @Override public boolean mayPlace(ItemStack stack) { return false; }

                @Override public boolean mayPickup(Player player) { return isActive() && !isSmelterRowLocked(shown); }

            });

        }

        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++)

            addSlot(new Slot(playerInv, 9 + r * 9 + c, 61 + 18 * c, 211 + 18 * r));

        for (int c = 0; c < 9; c++) addSlot(new Slot(playerInv, c, 61 + 18 * c, 273));

        addDataSlots(controller == null ? data : new ContainerData() {

            public int get(int index) {

                if (index != 4) return data.get(index);

                if (memory != null && memoryReadyNow()) return memory.access().isOwner(owner) ? 2 : 1;

                var linked = controller.memoryCore();

                return linked == null ? 0 : linked.resonance().owner() == null ? 4 : 3;

            }

            public void set(int index,int value) {}

            public int getCount(){return data.getCount();}

        });

        addDataSlots(memoryData);

        if (memory != null) rebuild();

    }



    public boolean usesController(CollectorLinkBlockEntity link){return controller==link;}

    private boolean enabledPhaseTwo() { return owner.level().isClientSide() ? isMemoryReady() : memoryReadyNow(); }

    private boolean craftingSlotsVisible() { return enabledPhaseTwo() && !smelterOpen(); }

    private boolean furnaceRowVisible(int row) {

        return enabledPhaseTwo() && smelterOpen() && (long)getSmelterRow() + row < getFurnaceCount();

    }



    private int smelterLocks(CollectorMemorySmelter smelter) {

        int mask = 0;

        for (int row = 0; row < SMELT_VISIBLE_ROWS; row++)

            if (smelter.autoLocked(smelterRow + row)) mask |= 1 << row;

        return mask;

    }



    public boolean isSmelterRowLocked(int row) {

        if (row < 0 || row >= SMELT_VISIBLE_ROWS) return false;

        int lockMask = memory == null ? memoryData.get(SMELT_DATA + 6) : smelterLocks(memory.smelter());

        return (lockMask & 1 << row) != 0;

    }



    /** Binds only the visible rows to native slots, including their vanilla transfer semantics. */

    private SimpleContainer furnaceWindow() {

        if (memory == null) return new SimpleContainer(SMELT_VISIBLE_ROWS * 2);

        var smelter = memory.smelter();

        return new SimpleContainer(SMELT_VISIBLE_ROWS * 2) {

            @Override public ItemStack getItem(int index) {

                return smelter.visibleStack(smelterRow + index / 2, index % 2 == 1);

            }

            @Override public void setItem(int index, ItemStack stack) {

                smelter.setStack(smelterRow + index / 2, index % 2 == 1, stack);

            }

            @Override public ItemStack removeItem(int index, int amount) {

                if (isSmelterRowLocked(index / 2)) return ItemStack.EMPTY;

                var current = getItem(index);

                var removed = current.split(amount);

                if (!removed.isEmpty()) setItem(index, current);

                return removed;

            }

            @Override public ItemStack removeItemNoUpdate(int index) {

                if (isSmelterRowLocked(index / 2)) return ItemStack.EMPTY;

                var current = getItem(index);

                setItem(index, ItemStack.EMPTY);

                return current;

            }

            @Override public void setChanged() { memory.smelterChanged(); }

        };

    }



    private boolean memoryReadyNow() { return controller != null && memory != null && memory.access().permits(owner,CollectorMemoryAccess.STORAGE) && controller.memoryCore() == memory; }

    public CollectorMemoryCoreBlockEntity craftingMemory() { return memoryReadyNow() ? memory : null; }

    public boolean isMemoryReady() { return controller == null ? data.get(4) == 1 || data.get(4) == 2 : memoryReadyNow(); }

    public boolean isMemoryOwner() { return controller == null ? data.get(4) == 2 : memoryReadyNow() && memory.access().isOwner(owner); }

    public boolean isPrivateMemory() { return data.get(4) == 3; }

    public boolean isUnclaimedMemory() { return data.get(4) == 4; }

    public int getStress() { return Math.clamp(data.get(0), 0, 100); }

    public boolean isActive() { return data.get(1) != 0; }

    public int getProgress() { return Math.clamp(data.get(2), 0, CollectorLinkBlockEntity.TRADE_TICKS); }

    public int getSelectedOffer() { return Math.clamp(data.get(3), 0, CollectorOffers.COUNT - 1); }

    public int getMemoryRow() { return Math.max(0, memoryData.get(0)); }

    public int getMemoryTotal() { return Math.max(0, memoryData.get(1)); }

    public int getMemoryMaxRow() { return Math.max(0, (getMemoryTotal() + MEMORY_COLUMNS - 1) / MEMORY_COLUMNS - MEMORY_ROWS); }

    public boolean smelterOpen() { return memoryData.get(SMELT_DATA) != 0 && isMemoryReady(); }

    public int getFurnaceCount() { return Math.max(1, readSmelterInt(1)); }

    public int getSmelterLevel() { return Math.max(1, memoryData.get(SMELT_DATA + 3)); }

    public int getSmelterRow() { return Math.max(0, readSmelterInt(4)); }

    public int getSmelterMaxRow() { return Math.max(0, getFurnaceCount() - SMELT_VISIBLE_ROWS); }

    public int getSmeltProgress() { return getSmeltProgress(0); }

    public int getSmeltProgress(int row) { return Math.max(0, memoryData.get(SMELT_PROGRESS_DATA + row)); }

    public int getSmeltTime() { return CollectorMemoryCoreBlockEntity.SMELT_TICKS - 5 * (getSmelterLevel() - 1); }

    private int readSmelterInt(int offset) {

        return (memoryData.get(SMELT_DATA + offset) & 0xFFFF) | (memoryData.get(SMELT_DATA + offset + 1) & 0xFFFF) << 16;

    }

    public long getMemoryQuantity(int cell) {

        if (cell < 0 || cell >= MEMORY_SIZE) return 0;

        long count = 0L;

        for (int i = 0; i < 4; i++) count |= (long)(memoryData.get(2 + cell * 4 + i) & 65535) << (i * 16);

        return count;

    }

    private int cellIndex(int cell) {

        int index = rowOffset * MEMORY_COLUMNS + cell;

        return index >= 0 && index < filtered.size() ? filtered.get(index) : -1;

    }

    private void rebuild() {

        if (memory == null) return;

        filtered.clear();

        for (int i = 0; i < memory.types(); i++) {

            ItemStack stack = memory.view(i);

            if (query.isBlank() || matches(stack)) filtered.add(i);

        }

        rowOffset = Math.clamp(rowOffset, 0, Math.max(0, (filtered.size() + MEMORY_COLUMNS - 1) / MEMORY_COLUMNS - MEMORY_ROWS));

        refreshSlots();

        seenRevision = memory.revision();

    }

    private boolean matches(ItemStack stack) {

        String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);

        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();

        return name.contains(query) || id.contains(query) || itemMatches.contains(id);

    }

    private void refreshSlots() {

        if (memory == null) return;

        for (int i = 0; i < MEMORY_SIZE; i++) {

            int index = cellIndex(i);

            visible.setItem(i, index < 0 ? ItemStack.EMPTY : memory.view(index).copyWithCount(1));

        }

    }

    public void search(String term, String matchedIds, Player player) {

        if (memory == null || !stillValid(player)) return;

        String cleaned = term == null ? "" : term.toLowerCase(Locale.ROOT).trim();

        query = cleaned.substring(0, Math.min(64, cleaned.length()));

        itemMatches = new HashSet<>();

        if (matchedIds != null) {

            for (String id : matchedIds.split(",", 512)) if (id.length() <= 128) itemMatches.add(id);

        }

        rowOffset = 0;

        rebuild();

        broadcastChanges();

    }

    @Override public boolean clickMenuButton(Player player, int id) {

        if (!stillValid(player))return false;

        if (id >= SMELT_TOGGLE && id <= SMELT_SEEK + 1000) return smelterAction(player, id);

        if (id >= 0 && id < CollectorOffers.COUNT) {

            if(!CollectorOffers.purchasable(id)||(CollectorOffers.requiresMemory(id)&&controller!=null&&controller.memoryCore()==null))return false;

            if (controller != null) controller.selectOffer(id);

            return true;

        }

        if (id == 2000 || id == 2001 || (id >= 3000 && id <= 4000)) {

            if (memory == null || !stillValid(player)) return false;

            if (id == 2000) rowOffset--;

            else if (id == 2001) rowOffset++;

            else rowOffset = (int)Math.round(Math.max(0, (filtered.size() + MEMORY_COLUMNS - 1) / MEMORY_COLUMNS - MEMORY_ROWS) * ((id - 3000) / 1000.0D));

            rowOffset = Math.clamp(rowOffset, 0, Math.max(0, (filtered.size() + MEMORY_COLUMNS - 1) / MEMORY_COLUMNS - MEMORY_ROWS));

            refreshSlots(); broadcastChanges();

            return true;

        }

        return false;

    }

    private boolean smelterAction(Player player, int id) {

        if (!(player instanceof ServerPlayer server) || !memoryReadyNow()) return false;

        if (id == SMELT_TOGGLE) {

            smelterViewing = !smelterViewing;

        } else if (!smelterViewing) return false;

        else if (id == SMELT_ADD || id == SMELT_UPGRADE) {

            var smelter = memory.smelter();

            boolean add = id == SMELT_ADD;

            if (add && !smelter.canExpand()) return false;

            var price = add ? CollectorMemorySmelter.furnacePrice(smelter.count())

                    : CollectorMemorySmelter.levelPrice(smelter.level());

            if (price == null) return false;

            if (!marketCanPay(server, price.currency(), price.count())) {

                server.sendOverlayMessage(Component.translatable("screen.mdkcosmetic.smelter.funds",

                        price.count(), new ItemStack(price.currency()).getHoverName()));

                return false;

            }

            marketPay(server, price.currency(), price.count());

            if (add) {

                smelter.addFurnace();

                smelterRow = getSmelterMaxRow();

            } else smelter.increaseLevel();

        } else if (id == SMELT_SCROLL_UP || id == SMELT_SCROLL_DOWN) {

            smelterRow = Math.clamp(smelterRow + (id == SMELT_SCROLL_DOWN ? 1 : -1), 0, getSmelterMaxRow());

        } else if (id >= SMELT_SEEK) {

            smelterRow = (int)Math.round(getSmelterMaxRow() * ((id - SMELT_SEEK) / 1000.0));

        } else return false;

        broadcastChanges();

        return true;

    }

    ItemStack marketSource(int slot,int count,ItemStack expected,boolean take,ServerPlayer player){

        if(slot>=PLAYER_START && slot<PLAYER_END){

            var source=slots.get(slot);var stack=source.getItem();

            if(stack.getCount()<count || !ItemStack.isSameItemSameComponents(stack,expected))return ItemStack.EMPTY;

            return take?source.remove(count):stack.copyWithCount(count);

        }

        if(slot<0 || slot>=MEMORY_SIZE || !memoryReadyNow())return ItemStack.EMPTY;

        if(seenRevision!=memory.revision()){rebuild();broadcastChanges();}

        int index=cellIndex(slot);

        if(index<0 || memory.countAt(index)<count || !ItemStack.isSameItemSameComponents(memory.view(index),expected))return ItemStack.EMPTY;

        return take?memory.withdraw(index,count):expected.copyWithCount(count);

    }

    boolean marketCanPay(ServerPlayer p,net.minecraft.world.item.Item currency,int price){

        int missing=price-p.getInventory().countItem(currency);

        if(missing<=0)return true;

        if(!memoryReadyNow())return false;

        long total=0;

        for(int i=0;i<memory.types() && total<missing;i++)if(memory.view(i).is(currency))total+=memory.countAt(i);

        return total>=missing;

    }

    void marketPay(ServerPlayer p,net.minecraft.world.item.Item item,int total){

        int inventory=Math.min(total,p.getInventory().countItem(item));

        CollectorHelpers.consume(p,item,inventory);

        if(total>inventory)memory.consumeStored(item,total-inventory);

        broadcastChanges();

    }

    boolean marketDeliver(ServerPlayer p,ItemStack stack){

        if(memoryReadyNow() && memory.canDeposit(stack)){memory.deposit(stack.copy());broadcastChanges();return true;}

        var inventory=p.getInventory();int space=0;

        for(int i=0;i<36 && space<stack.getCount();i++){

            var existing=inventory.getItem(i);

            if(existing.isEmpty())space+=stack.getMaxStackSize();

            else if(ItemStack.isSameItemSameComponents(existing,stack))space+=existing.getMaxStackSize()-existing.getCount();

        }

        if(space<stack.getCount())return false;

        int remaining=stack.getCount();

        while(remaining>0){

            int amount=Math.min(remaining,stack.getMaxStackSize());

            inventory.add(stack.copyWithCount(amount));

            remaining-=amount;

        }

        broadcastChanges();return true;

    }

    public void rouletteAction(ServerPlayer player,int requestId,int action){

        if(player!=owner||player.containerMenu!=this||!stillValid(player))return;

        if(action==CollectorRoulette.CLOSE){rouletteViewing=false;return;}

        rouletteViewing=true;

        if(requestId<=lastRouletteRequest){sendRouletteState(player,requestId,CollectorRoulette.INVALID,List.of());return;}

        lastRouletteRequest=requestId;

        if(!isActive()||!memoryReadyNow()){sendRouletteState(player,requestId,CollectorRoulette.MEMORY_REQUIRED,List.of());return;}

        int status=CollectorRoulette.OK;List<CollectorRoulette.Prize> prizes=List.of();

        switch(action){

            case CollectorRoulette.QUERY -> {}

            case CollectorRoulette.BUY_ONE,CollectorRoulette.BUY_TEN -> status=memory.buyRoulette(player.getUUID(),action==CollectorRoulette.BUY_ONE?1:10);

            case CollectorRoulette.SPIN_ONE,CollectorRoulette.SPIN_TEN -> {var roll=memory.spinRoulette(player.getUUID(),action==CollectorRoulette.SPIN_ONE?1:10,player.level().getRandom());status=roll.status();prizes=roll.prizes();}

            default -> status=CollectorRoulette.INVALID;

        }

        sendRouletteState(player,requestId,status,prizes);broadcastChanges();

    }

    private void sendRouletteState(ServerPlayer player,int request,int status,List<CollectorRoulette.Prize> prizes){

        var balance=memoryReadyNow()?memory.rouletteBalance(player.getUUID()):new CollectorRouletteLedger.Balance(0,0);

        syncedRegular=balance.regular();syncedBoosted=balance.boosted();syncedCoins=memoryReadyNow()?memory.rouletteCoins():0;

        com.mdk.cosmetic.platform.Networking.sendToPlayer(player,new CollectorRouletteStatePayload(containerId,request,status,syncedRegular,syncedBoosted,syncedCoins,prizes));

    }

    @Override public void broadcastChanges() {

        if (memory != null && !memoryReadyNow()) return;

        if(rouletteViewing&&owner instanceof ServerPlayer player&&player.containerMenu==this){

            var balance=memoryReadyNow()?memory.rouletteBalance(player.getUUID()):new CollectorRouletteLedger.Balance(0,0);

            long coins=memoryReadyNow()?memory.rouletteCoins():0;

            if(balance.regular()!=syncedRegular||balance.boosted()!=syncedBoosted||coins!=syncedCoins)sendRouletteState(player,-1,CollectorRoulette.OK,List.of());

        }

        if (memory != null && memory.revision() != seenRevision) rebuild();

        super.broadcastChanges();

    }

    @Override public void slotsChanged(Container container) {

        if (container == craft && memoryReadyNow() && owner instanceof ServerPlayer player) {

            var input = craft.asCraftInput();

            var recipe = player.level().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, player.level());

            ItemStack result = ItemStack.EMPTY;

            if (recipe.isPresent()) {

                RecipeHolder<CraftingRecipe> found = recipe.get();

                result = found.value().assemble(input);

                craftResult.setRecipeUsed(found);

            } else craftResult.setRecipeUsed(null);

            craftResult.setItem(0, result);

        }

        super.slotsChanged(container);

    }

    /** Amount of a stored item that can actually fit in the player's inventory.

     *  This is computed before removing anything from the persistent memory. */

    private int playerInventoryRoom(ItemStack sample) {

        if (sample.isEmpty()) return 0;

        long room = 0L;

        for (int i = PLAYER_START; i < PLAYER_END; i++) {

            Slot target = slots.get(i);

            if (!target.mayPlace(sample)) continue;

            ItemStack other = target.getItem();

            int limit = Math.min(target.getMaxStackSize(sample), sample.getMaxStackSize());

            if (other.isEmpty()) room += limit;

            else if (ItemStack.isSameItemSameComponents(other, sample))

                room += Math.max(0, limit - other.getCount());

        }

        return (int)Math.min(Integer.MAX_VALUE, room);

    }



    /** Shift-click from a virtual memory cell. Never lose items when the player is full. */

    private ItemStack withdrawMemoryToPlayer(Player player, int slotIndex) {

        if (player.level().isClientSide() || memory == null || !memoryReadyNow() || !stillValid(player))

            return ItemStack.EMPTY;

        int memoryIndex = cellIndex(slotIndex - MEMORY_START);

        if (memoryIndex < 0) return ItemStack.EMPTY;

        ItemStack preview = memory.view(memoryIndex);

        int room = playerInventoryRoom(preview);

        if (room <= 0) return ItemStack.EMPTY;

        ItemStack taken = memory.withdraw(memoryIndex, Math.min(room, preview.getMaxStackSize()));

        if (taken.isEmpty()) return ItemStack.EMPTY;

        ItemStack original = taken.copy();

        // Only normal inventory/hotbar slots are recipients. Never fill craft/furnace/shop.

        moveItemStackTo(taken, PLAYER_START, PLAYER_END, true);

        if (!taken.isEmpty()) memory.deposit(taken); // safety net if a slot changed

        rebuild();

        broadcastChanges();

        return original;

    }



    @Override public void clicked(int slotId, int mouseButton, ContainerInput clickType, Player player) {

        if (!stillValid(player)) return;

        if (slotId == 1) {

            if (clickType != ContainerInput.PICKUP || !getCarried().isEmpty()) return;

            mouseButton = 0;

            if(CollectorOffers.bundled(getSelectedOffer())){

                if(player instanceof ServerPlayer server&&controller!=null&&stillValid(player)&&controller.canCompleteTrade()){

                    int offer=getSelectedOffer();

                    var order=CollectorOffers.delivery(offer,server.registryAccess());

                    if(marketDeliver(server,order)){

                        controller.completeTrade(player);

                        broadcastChanges();

                    }else player.sendOverlayMessage(Component.translatable("market.mdkcosmetic.shop_no_room"));

                }

                return;

            }

        }

        if (slotId >= MEMORY_START && slotId < CRAFT_START) {

            if (clickType == ContainerInput.QUICK_MOVE && mouseButton == 0) {

                withdrawMemoryToPlayer(player, slotId);

                return;

            }

            if (memory == null || !memoryReadyNow() || !stillValid(player) || clickType != ContainerInput.PICKUP) return;

            int index = cellIndex(slotId - MEMORY_START);

            ItemStack held = getCarried();

            if (!held.isEmpty()) {

                int deposited = memory.deposit(held);

                if (deposited > 0) {

                    held.shrink(deposited);

                    setCarried(held.isEmpty() ? ItemStack.EMPTY : held);

                }

            } else if (index >= 0) {

                ItemStack output = memory.withdraw(index, mouseButton == 1 ? 1 : 64);

                if (!output.isEmpty()) setCarried(output);

            }

            rebuild(); broadcastChanges(); return;

        }

        if (slotId >= CRAFT_START && slotId < PLAYER_START && !slots.get(slotId).isActive()) return;

        if (slotId >= SMELT_INPUT && slotId < PLAYER_START && isSmelterRowLocked((slotId-SMELT_INPUT)/2)) return;

        super.clicked(slotId, mouseButton, clickType, player);

    }

    @Override public boolean stillValid(Player player) { return inventory.stillValid(player) && (memory==null || memoryReadyNow()); }

    @Override public ItemStack quickMoveStack(Player player, int slotIndex) {

        if (!stillValid(player) || slotIndex < 0 || slotIndex >= slots.size()) return ItemStack.EMPTY;

        if (slotIndex >= SMELT_INPUT && slotIndex < PLAYER_START && isSmelterRowLocked((slotIndex-SMELT_INPUT)/2))

            return ItemStack.EMPTY;

        if (slotIndex >= MEMORY_START && slotIndex < CRAFT_START)

            return withdrawMemoryToPlayer(player, slotIndex);

        if (slotIndex == 1) return ItemStack.EMPTY;

        Slot slot = slots.get(slotIndex);

        if (!slot.isActive() || !slot.hasItem()) return ItemStack.EMPTY;

        ItemStack current = slot.getItem();

        ItemStack original = current.copy();

        if (slotIndex >= PLAYER_START && controller == null && isMemoryReady()) return ItemStack.EMPTY;

        if (slotIndex >= PLAYER_START && memoryReadyNow()) {

            // Keep pre-existing shift-click trading semantics for coins and stress fragments.

            boolean depositedIntoTrade = (current.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())||current.is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()))

                    && moveItemStackTo(current, 0, 1, false);

            boolean depositedIntoRecovery = !depositedIntoTrade

                    && (current.is(MDKCosmetic.POWER_ESSENCE.get())

                    || current.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get()))

                    && moveItemStackTo(current, 2, 3, false);

            if (depositedIntoTrade || depositedIntoRecovery) {

                if (current.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();

                return original;

            }

            int accepted = memory.deposit(current);

            if (accepted > 0) {

                current.shrink(accepted);

                if (current.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();

                rebuild(); return original;

            }

        }

        if (slotIndex == 0 || slotIndex == 2 || (slotIndex >= CRAFT_START && slotIndex < PLAYER_START)) {

            if (slotIndex == CRAFT_RESULT && !memoryReadyNow()) return ItemStack.EMPTY;

            if (!moveItemStackTo(current, PLAYER_START, PLAYER_END, true)) return ItemStack.EMPTY;

            if (slotIndex == CRAFT_RESULT) slot.onQuickCraft(current, original);

        } else if (slotIndex >= PLAYER_START) {

            if (current.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())) {

                if (!moveItemStackTo(current, 0, 1, false) && !moveItemStackTo(current, 2, 3, false)) return ItemStack.EMPTY;

            } else if(current.is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get())){

                if(!moveItemStackTo(current,0,1,false))return ItemStack.EMPTY;

            } else if (current.is(MDKCosmetic.POWER_ESSENCE.get())) {

                if (!moveItemStackTo(current, 2, 3, false)) return ItemStack.EMPTY;

            } else return ItemStack.EMPTY;

        } else return ItemStack.EMPTY;

        if (current.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();

        if (original.getCount() == current.getCount()) return ItemStack.EMPTY;

        slot.onTake(player, current);

        return original;

    }

    @Override public void removed(Player player) {

        super.removed(player);

        if(controller!=null)controller.stopViewing(player);

        if (!player.level().isClientSide()) {

            for (int i = 0; i < craft.getContainerSize(); i++) {

                ItemStack remaining = craft.removeItemNoUpdate(i);

                if (!remaining.isEmpty()) player.getInventory().placeItemBackInInventory(remaining,net.minecraft.util.Prediction.SERVER_ONLY);

            }

        }

    }

}

