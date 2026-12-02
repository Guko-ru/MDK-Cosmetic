package com.mdk.cosmetic;

import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** One real transfer buffer. Ghost templates are saved separately and never enter a handler or drop. */
public final class CollectorTransferBlockEntity extends BlockEntity implements Container,MenuProvider {
    public static final int RATE=32,INTERVAL=4;
    public final CollectorTransferLink link=new CollectorTransferLink();
    private final java.util.NavigableMap<Integer,ItemStack> filters = new java.util.TreeMap<>();
    private final java.util.Map<Item,Integer> filterTypes = new java.util.HashMap<>();
    private final java.util.Map<CollectorItemKey,Integer> filterComponents = new java.util.HashMap<>();
    private ItemStack buffer=ItemStack.EMPTY;
    private boolean enabled=true,blacklist,exact;
    private int redstone,status,cursor,lastCount;
    private long moved;
    public CollectorTransferBlockEntity(BlockPos p,BlockState s){super(CollectorAutomationRegistry.PORT_BE.get(),p,s);}
    public boolean importer(){return ((CollectorTransferBlock)getBlockState().getBlock()).importer;}
    public boolean enabled(){return enabled;}public boolean blacklist(){return blacklist;}public boolean exact(){return exact;}public int redstone(){return redstone;}public int status(){return status;}public long moved(){return moved;}
    public ItemStack filter(int index) { return filters.getOrDefault(index, ItemStack.EMPTY); }
    public int filterCount() { return filters.size(); }
    public java.util.stream.Stream<ItemStack> filterItems() { return filters.values().stream(); }
    // A spare visible row follows the last full page, so scrolling always offers a place for a new template.
    int lastFilterRow() { return filters.isEmpty() ? 0 : filters.lastKey() / 3 + 1; }
    int nextFilter() { return filters.isEmpty() ? 0 : filters.lastKey() + 1; }
    public void filter(int index, ItemStack stack) {
        if (index < 0 || index > Integer.MAX_VALUE - 9) return;
        var previous = filter(index);
        if (ItemStack.isSameItemSameComponents(previous, stack)) return;
        if (!previous.isEmpty()) updateFilterIndex(previous, -1);
        if (stack.isEmpty()) {
            filters.remove(index);
        } else {
            var template = stack.copyWithCount(1);
            filters.put(index, template);
            updateFilterIndex(template, 1);
        }
        setChanged();
    }
    private void refreshFilters() {
        filterTypes.clear();
        filterComponents.clear();
        for (var filter : filters.values()) updateFilterIndex(filter, 1);
    }
    private void updateFilterIndex(ItemStack stack,int delta) {
        changeCount(filterTypes, stack.getItem(), delta);
        changeCount(filterComponents, CollectorItemKey.of(stack), delta);
    }
    private static <K> void changeCount(java.util.Map<K,Integer> index,K key,int delta) {
        int next = index.getOrDefault(key, 0) + delta;
        if (next <= 0) index.remove(key);
        else index.put(key, next);
    }
    public boolean hasFilters() { return !filters.isEmpty(); }
    public boolean matches(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (!hasFilters()) return importer() || blacklist;
        boolean match = exact ? filterComponents.containsKey(CollectorItemKey.of(stack)) : filterTypes.containsKey(stack.getItem());
        return blacklist ? !match : match;
    }
    public void toggle(int id){switch(id){case 0->enabled=!enabled;case 1->blacklist=!blacklist;case 2->exact=!exact;case 3->redstone=(redstone+1)%3;default->{return;}}setChanged();}
    public final ContainerData data=new ContainerData(){public int get(int i){if(i>=9&&i<13)return(int)(moved>>>((i-9)*16))&65535;return switch(i){case 0->importer()?1:0;case 1->enabled?1:0;case 2->blacklist?1:0;case 3->exact?1:0;case 4->redstone;case 5->status;case 6->lastCount;case 7->level==null?0:(int)(level.getGameTime()%20);case 8->link.linked()?1:0;default->0;};}public void set(int i,int v){}public int getCount(){return 13;}};
    public ItemStack preview(){var stack=new ItemStack(MDKCosmetic.COLLECTOR_MEMORY_CORE_ITEM.get());stack.set(DataComponents.CUSTOM_DATA,CustomData.of(link.save()));return stack;}
    private void delivered(int n){if(n<=0)return;moved=Math.min(Long.MAX_VALUE,moved>Long.MAX_VALUE-n?Long.MAX_VALUE:moved+n);lastCount=n;setChanged();}
    public static void tick(CollectorTransferBlockEntity be){
        if(be.level==null||be.level.isClientSide()||be.level.getGameTime()%INTERVAL!=0)return;be.lastCount=0;
        if(!be.enabled){be.state(6);return;}
        boolean signal=be.level.hasNeighborSignal(be.worldPosition);if(be.redstone==1&&!signal||be.redstone==2&&signal){be.state(7);return;}
        int state=be.link.state(be.level.getServer());if(state!=0){be.state(state);return;}var core=be.link.core(be.level.getServer());
        var direction=be.getBlockState().getValue(CollectorTransferBlock.FACING);var at=be.worldPosition.relative(direction);
        if(!be.level.hasChunkAt(at)){be.state(2);return;}
        ResourceHandler<ItemResource> other=be.inventoryAt(at, direction.getOpposite());
        if(other==null){be.state(4);return;}
        if(be.pointsToMemory(at, core)){be.state(9);return;}
        if(!be.buffer.isEmpty()){
            if(be.importer()){int n=CollectorMemoryAutomation.insert(core,be.buffer,false);be.buffer.shrink(n);be.delivered(n);}else{int before=be.buffer.getCount();be.buffer=insertInto(other,be.buffer,false);be.delivered(before-be.buffer.getCount());}
            be.setChanged();if(!be.buffer.isEmpty()){be.state(8);return;}
        }
        if(!be.importer()&&!be.hasFilters()&&!be.blacklist){be.state(5);return;}
        if(be.importer()){
            int slots=other.size();for(int visit=0;visit<slots;visit++){int slot=Math.floorMod(be.cursor+visit,Math.max(1,slots));var current=snapshot(other, slot);if(!be.matches(current))continue;
                var preview=extractFrom(other,slot,current,Math.min(RATE,current.getMaxStackSize()),true);if(preview.isEmpty()||!be.matches(preview))continue;
                int n=CollectorMemoryAutomation.insert(core,preview,true);if(n<=0)continue;
                var taken=extractFrom(other,slot,current,n,false);if(taken.isEmpty())continue;be.buffer=taken;be.cursor=(slot+1)%Math.max(1,slots);be.setChanged();
                int inserted=CollectorMemoryAutomation.insert(core,be.buffer,false);be.buffer.shrink(inserted);be.delivered(inserted);be.state(be.buffer.isEmpty()?0:8);return;
            }
        }else{
            int types=core.types();for(int visit=0;visit<types;visit++){int slot=Math.floorMod(be.cursor+visit,Math.max(1,types));var current=core.view(slot);if(!be.matches(current))continue;
                var preview=current.copyWithCount((int)Math.min(CollectorMemoryAutomation.count(core,current),Math.min(RATE,current.getMaxStackSize())));var rest=insertInto(other,preview,true);int amount=preview.getCount()-rest.getCount();if(amount<=0)continue;
                be.buffer=CollectorMemoryAutomation.extract(core,current,amount,false);be.cursor=(slot+1)%Math.max(1,types);be.setChanged();int before=be.buffer.getCount();be.buffer=insertInto(other,be.buffer,false);be.delivered(before-be.buffer.getCount());be.state(be.buffer.isEmpty()?0:8);return;
            }
        }be.state(0);
    }
    private void state(int value){status=value;boolean active=value==0&&lastCount>0;if(getBlockState().getValue(CollectorTransferBlock.ACTIVE)!=active)level.setBlock(worldPosition,getBlockState().setValue(CollectorTransferBlock.ACTIVE,active),3);}
    public CompoundTag config(HolderLookup.Provider provider) {
        var tag = new CompoundTag();
        tag.put("Link", link.save());
        var saved = new ListTag();
        for (var entry : filters.entrySet()) {
            var row = new CompoundTag();
            row.putInt("Index", entry.getKey());
            row.put("Stack", com.mdk.cosmetic.platform.StackNbt.save(entry.getValue(), provider));
            saved.add(row);
        }
        tag.put("Filters", saved);
        tag.putBoolean("Enabled", enabled);
        tag.putBoolean("Blacklist", blacklist);
        tag.putBoolean("Exact", exact);
        tag.putInt("Redstone", redstone);
        return tag;
    }
    public void readConfig(CompoundTag tag, HolderLookup.Provider provider) {
        link.load(tag.getCompoundOrEmpty("Link"));
        filters.clear();
        if ((tag.get("Filters") instanceof net.minecraft.nbt.ListTag)) {
            var saved = tag.getListOrEmpty("Filters");
            for (int i = 0; i < saved.size(); i++) {
                var row = saved.getCompoundOrEmpty(i);
                int index = row.getIntOr("Index", 0);
                var stack = com.mdk.cosmetic.platform.StackNbt.parse(provider, row.getCompoundOrEmpty("Stack"));
                if (index >= 0 && index <= Integer.MAX_VALUE - 9 && !stack.isEmpty()) filters.put(index, stack.copyWithCount(1));
            }
        } else {
            var legacy = NonNullList.withSize(9, ItemStack.EMPTY);
            com.mdk.cosmetic.platform.LegacyValues.loadItems(tag, legacy, provider);
            for (int i = 0; i < legacy.size(); i++) if (!legacy.get(i).isEmpty()) filters.put(i, legacy.get(i).copyWithCount(1));
        }
        refreshFilters();
        enabled = !tag.contains("Enabled") || tag.getBooleanOr("Enabled", false);
        blacklist = tag.getBooleanOr("Blacklist", false);
        exact = tag.getBooleanOr("Exact", false);
        redstone = Math.clamp(tag.getIntOr("Redstone", 0), 0, 2);
    }
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag t = new CompoundTag();
        HolderLookup.Provider p = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();
super.saveAdditional(output);t.put("Transfer",config(p));t.put("Buffer",com.mdk.cosmetic.platform.StackNbt.save(buffer, p));t.putLong("Moved",moved);t.putInt("Cursor",cursor);
        com.mdk.cosmetic.platform.LegacyValues.write(output, t);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag t = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider p = input.lookup();
super.loadAdditional(input);readConfig(t.getCompoundOrEmpty("Transfer"),p);buffer=com.mdk.cosmetic.platform.StackNbt.parse(p,t.getCompoundOrEmpty("Buffer"));moved=Math.max(0,t.getLongOr("Moved", 0L));cursor=Math.max(0,t.getIntOr("Cursor", 0));}
    private ResourceHandler<ItemResource> inventoryAt(BlockPos position, net.minecraft.core.Direction side) {
        return level.getCapability(Capabilities.Item.BLOCK, position, side);
    }

    private static ItemStack snapshot(ResourceHandler<ItemResource> inventory, int slot) {
        var resource = inventory.getResource(slot);
        int amount = (int) Math.min(inventory.getAmountAsLong(slot), Integer.MAX_VALUE);
        return resource.isEmpty() || amount <= 0 ? ItemStack.EMPTY : resource.toStack(amount);
    }

    private static ItemStack insertInto(ResourceHandler<ItemResource> inventory, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        var resource = ItemResource.of(stack);
        int remaining = stack.getCount();
        try (var tx = Transaction.openRoot()) {
            for (int pass = 0; pass < 2 && remaining > 0; pass++) {
                for (int slot = 0; slot < inventory.size() && remaining > 0; slot++) {
                    var existing = inventory.getResource(slot);
                    if ((pass == 0 && resource.equals(existing)) || (pass == 1 && existing.isEmpty())) {
                        remaining -= inventory.insert(slot, resource, remaining, tx);
                    }
                }
            }
            if (!simulate) tx.commit();
        }
        return remaining == 0 ? ItemStack.EMPTY : stack.copyWithCount(remaining);
    }

    private static ItemStack extractFrom(ResourceHandler<ItemResource> inventory, int slot, ItemStack stack, int maximum,
                                         boolean simulate) {
        var resource = ItemResource.of(stack);
        int taken;
        try (var tx = Transaction.openRoot()) {
            taken = inventory.extract(slot, resource, maximum, tx);
            if (!simulate) tx.commit();
        }
        return taken <= 0 ? ItemStack.EMPTY : resource.toStack(taken);
    }

    private boolean pointsToMemory(BlockPos position, CollectorMemoryCoreBlockEntity target) {
        if (level.getBlockEntity(position) == target) return true;
        return CollectorMemoryAutomation.casingCore(level, position, false) == target;
    }

    @Override public Component getDisplayName(){return Component.translatable(importer()?"block.mdkcosmetic.collector_import_bus":"block.mdkcosmetic.collector_export_bus");}
    @Override public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){return link.canConfigure(p)?new CollectorTransferMenu(id,inv,this,data):null;}
    @Override public int getContainerSize(){return 1;}@Override public boolean isEmpty(){return buffer.isEmpty();}@Override public ItemStack getItem(int i){return i==0?buffer:ItemStack.EMPTY;}
    @Override public ItemStack removeItem(int i,int n){if(i!=0)return ItemStack.EMPTY;var taken=buffer.split(n);if(!taken.isEmpty())setChanged();return taken;}
    @Override public ItemStack removeItemNoUpdate(int i){if(i!=0)return ItemStack.EMPTY;var taken=buffer;buffer=ItemStack.EMPTY;return taken;}
    @Override public void setItem(int i,ItemStack s){if(i==0){buffer=s;setChanged();}}@Override public boolean canPlaceItem(int i,ItemStack s){return false;}
    @Override public void clearContent(){buffer=ItemStack.EMPTY;setChanged();}@Override public boolean stillValid(Player p){return level!=null&&level.getBlockEntity(worldPosition)==this&&link.canConfigure(p)&&p.distanceToSqr(worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5)<=64;}
}
