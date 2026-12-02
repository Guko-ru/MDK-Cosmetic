package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Persistent catalogue of arbitrary item types + fuel-free smelting. */
public final class CollectorMemoryCoreBlockEntity extends BlockEntity implements Container {
    private static final long MAX_PER_TYPE=Long.MAX_VALUE / 8;
    public static final int SMELT_TICKS=60; // 3 seconds at 20 server ticks per second
    private static final class Stored {
        ItemStack template;
        long count;
        Stored(ItemStack template,long count) {this.template=template;this.count=count;}
    }
    private final List<Stored> stored=new ArrayList<>();
    private final CollectorMemorySmelter smelter = new CollectorMemorySmelter(this);
    public CollectorMemorySmelter smelter() { return smelter; }
    void smelterChanged() { super.setChanged(); }
    private long revision;
    private int automationShape=-1,automationIndexSize=-1;
    private long automationReadyTick=Long.MIN_VALUE;
    private boolean automationReadyValue;
    private final java.util.Map<CollectorItemKey,Integer> automationTypes=new java.util.HashMap<>();
    public int automationIndex(ItemStack stack){
        if(automationIndexSize!=stored.size()){automationTypes.clear();for(int i=0;i<stored.size();i++)automationTypes.put(CollectorItemKey.of(stored.get(i).template),i);automationIndexSize=stored.size();}
        return automationTypes.getOrDefault(CollectorItemKey.of(stack),-1);
    }
    public boolean automationReady(){
        if(level==null||level.isClientSide()||!resonance.powered())return false;
        if(!(level.getBlockEntity(worldPosition.above(2)) instanceof CollectorSoulStorageBlockEntity soul)||!soul.isAssembled()||soul.getStress()>=100)return false;
        if(automationReadyTick!=level.getGameTime()){automationReadyTick=level.getGameTime();automationReadyValue=CollectorMemoryStructure.ready(level,worldPosition.above(2));}
        return automationReadyValue;
    }
    private final CollectorRouletteLedger rouletteLedger=new CollectorRouletteLedger();
    private UUID identity = UUID.randomUUID();
    private final CollectorMeteorAssembly assembly=new CollectorMeteorAssembly(this);
    public CollectorMeteorAssembly assembly(){return assembly;}
    private final CollectorAutocraft autocraft=new CollectorAutocraft(this);
    public CollectorAutocraft autocraft(){return autocraft;}
    private final CollectorResonanceData resonance=new CollectorResonanceData(this);
    public CollectorResonanceData resonance(){return resonance;}
    private final CollectorMemoryAccess access = new CollectorMemoryAccess(this);
    public CollectorMemoryAccess access() { return access; }
    public UUID identity() { return identity; }
    public long revision() { return revision; }
    @Override public void setChanged() {super.setChanged();revision++;
        if(automationShape!=stored.size()){automationShape=stored.size();automationIndexSize=-1;CollectorMemoryAutomation.invalidate(this);}
    }
    public final ContainerData furnaceData=new ContainerData() {
        @Override public int get(int i) {return switch(i) {
            case 2->smelter.progress(0);case 3->smelter.ticksPerItem();default->0;};}
        @Override public void set(int i,int v) {if(i==2)smelter.legacyProgress(v);}
        @Override public int getCount() {return 4;}
    };
    public CollectorMemoryCoreBlockEntity(BlockPos pos, BlockState state) {
        super(MDKCosmetic.COLLECTOR_MEMORY_CORE_BE.get(),pos,state);
    }

    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){var tag=new CompoundTag();tag.put("VisualResonance",resonance.save());tag.putBoolean("MemoryPowered",resonance.powered());tag.put("AssemblyVisible",assembly.visual(registries));return tag;}
    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input){
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);resonance.load(tag.getCompoundOrEmpty("VisualResonance"));resonance.clientPower(tag.getBooleanOr("MemoryPowered", false));assembly.clientLoad(tag.getCompoundOrEmpty("AssemblyVisible"),input.lookup());}
    @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.world.level.storage.ValueInput input){handleUpdateTag(input);}

    /** All-or-nothing server payment; the caller never supplies a price through a packet. */
    public boolean consumeStored(net.minecraft.world.item.Item item,int amount){
        if(level==null||level.isClientSide()||amount<1)return false;
        long total=0;for(var entry:stored)if(entry.template.is(item)){total+=Math.min(amount,entry.count);if(total>=amount)break;}
        if(total<amount)return false;
        int remaining=amount;for(int i=stored.size()-1;i>=0&&remaining>0;i--){var entry=stored.get(i);if(!entry.template.is(item))continue;int n=(int)Math.min(remaining,entry.count);entry.count-=n;remaining-=n;if(entry.count==0)stored.remove(i);}
        setChanged();return true;
    }
    public int types() { return stored.size(); }
    public int pages() { return Math.max(1,(types()+26)/27); }
    public long countAt(int index) {return index>=0 && index<types()?stored.get(index).count:0;}
    public ItemStack view(int index) {
        if(index<0||index>=types())return ItemStack.EMPTY;
        Stored e=stored.get(index);
        return e.template.copyWithCount((int)Math.min(e.count,e.template.getMaxStackSize()));
    }
    private int lookup(ItemStack stack) {
        for(int i=0;i<stored.size();i++)if(ItemStack.isSameItemSameComponents(stored.get(i).template,stack))return i;
        return -1;
    }
    /** All mutations are server-only. Returns amount accepted. */
    public boolean canDeposit(ItemStack input) {
        if(input.isEmpty())return true;
        int index=lookup(input);
        long storedCount=index<0?0:stored.get(index).count;
        return storedCount <= MAX_PER_TYPE-input.getCount();
    }
    /** Validates every stack before mutation, then commits a backpack migration as one operation. */
    public boolean depositBatch(List<ItemStack> stacks) {
        if(level==null || level.isClientSide())return false;
        for(int i=0;i<stacks.size();i++) {
            ItemStack item=stacks.get(i);
            if(item.isEmpty())continue;
            long sum=0;
            for(int j=0;j<stacks.size();j++) {
                ItemStack other=stacks.get(j);
                if(!other.isEmpty() && ItemStack.isSameItemSameComponents(item,other))sum+=other.getCount();
            }
            int index=lookup(item);
            long existing=index<0?0:stored.get(index).count;
            if(sum>MAX_PER_TYPE-existing)return false;
        }
        for(ItemStack stack:stacks) {
            if(stack.isEmpty())continue;
            int index=lookup(stack);
            if(index<0)stored.add(new Stored(stack.copyWithCount(1),stack.getCount()));
            else stored.get(index).count+=stack.getCount();
        }
        setChanged();
        return true;
    }
    public int deposit(ItemStack input) {
        if(input.isEmpty() || level==null || level.isClientSide())return 0;
        int i=lookup(input);
        long current=i<0?0:stored.get(i).count;
        int accepted=(int)Math.min(input.getCount(),MAX_PER_TYPE-current);
        if(accepted<=0)return 0;
        if(i<0)stored.add(new Stored(input.copyWithCount(1),accepted));
        else stored.get(i).count+=accepted;
        setChanged();return accepted;
    }

    private record StorageChange(int index, ItemStack item, long previous) {}
    private final List<StorageChange> automationUndo = new ArrayList<>();
    private final net.neoforged.neoforge.transfer.transaction.SnapshotJournal<Integer> automationJournal =
            new net.neoforged.neoforge.transfer.transaction.SnapshotJournal<>() {
        @Override protected Integer createSnapshot() { return automationUndo.size(); }
        @Override protected void revertToSnapshot(Integer first) {
            for (int i = automationUndo.size() - 1; i >= first; i--) {
                var old = automationUndo.remove(i);
                int current = lookup(old.item());
                if (old.previous() == 0) {
                    if (current >= 0) stored.remove(current);
                } else if (current < 0) {
                    stored.add(Math.min(old.index(),stored.size()),new Stored(old.item(),old.previous()));
                } else {
                    stored.get(current).count = old.previous();
                }
            }
            automationIndexSize = -1;
        }
        @Override protected void onRootCommit(Integer first) {
            automationUndo.clear();
            setChanged();
        }
    };

    int transferStored(ItemStack template, int amount,
            net.neoforged.neoforge.transfer.transaction.TransactionContext transaction) {
        if (template.isEmpty() || level == null || level.isClientSide() || amount == 0) return 0;
        int index = automationIndex(template);
        long old = index < 0 ? 0 : stored.get(index).count;
        long change = Math.clamp((long) amount, -old, MAX_PER_TYPE - old);
        if (change == 0) return 0;
        automationJournal.updateSnapshots(transaction);
        automationUndo.add(new StorageChange(index,template.copyWithCount(1),old));
        long count = old + change;
        if (index < 0) stored.add(new Stored(template.copyWithCount(1),count));
        else if (count == 0) stored.remove(index);
        else stored.get(index).count = count;
        automationIndexSize = -1;
        return (int)change;
    }

    /** Commits one recipe as a single mutation. Indices refer to the current storage snapshot. */
    boolean craftStored(java.util.Map<Integer,Integer> inputs,List<ItemStack> products){
        if(level==null||level.isClientSide()||inputs.isEmpty())return false;
        for(var take:inputs.entrySet()){
            if(take.getValue()<=0||countAt(take.getKey())<take.getValue())return false;
        }
        var outputs=new java.util.LinkedHashMap<CollectorItemKey,ItemStack>();
        for(var stack:products){
            if(stack.isEmpty())continue;
            var existing=outputs.putIfAbsent(CollectorItemKey.of(stack),stack.copy());
            if(existing!=null)existing.grow(stack.getCount());
        }
        var destinations=new java.util.LinkedHashMap<Integer,ItemStack>();
        var newTypes=new ArrayList<ItemStack>();
        for(var stack:outputs.values()){
            int index=automationIndex(stack);
            if(index<0)newTypes.add(stack);
            else{
                if(countAt(index)-inputs.getOrDefault(index,0)>MAX_PER_TYPE-stack.getCount())return false;
                destinations.put(index,stack);
            }
        }
        inputs.forEach((index,count)->stored.get(index).count-=count);
        destinations.forEach((index,stack)->stored.get(index).count+=stack.getCount());
        int previousSize=stored.size();
        boolean removed=stored.removeIf(entry->entry.count==0);
        for(var stack:newTypes)stored.add(new Stored(stack.copyWithCount(1),stack.getCount()));
        automationIndexSize=-1;
        setChanged();
        if(removed && previousSize==stored.size())CollectorMemoryAutomation.invalidate(this);
        return true;
    }
    public ItemStack withdraw(int index,int requested) {
        if(level==null||level.isClientSide()||index<0||index>=stored.size())return ItemStack.EMPTY;
        Stored e=stored.get(index);
        int amount=(int)Math.min(e.count,Math.min(requested,e.template.getMaxStackSize()));
        ItemStack output=e.template.copyWithCount(amount);
        e.count-=amount;
        if(e.count==0)stored.remove(index);
        setChanged();return output;
    }
    public CollectorRouletteLedger.Balance rouletteBalance(UUID player){return rouletteLedger.balance(player);}
    public long rouletteCoins(){
        long total=0;for(Stored entry:stored)if(entry.template.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get()))total+=Math.min(Long.MAX_VALUE-total,entry.count);return total;
    }
    public int buyRoulette(UUID player,int amount){
        if(level==null||level.isClientSide()||(amount!=1&&amount!=10))return CollectorRoulette.INVALID;
        if(!rouletteLedger.canBuy(player,amount))return CollectorRoulette.CREDIT_LIMIT;
        if(rouletteCoins()<amount)return CollectorRoulette.NO_COINS;
        int remaining=amount;
        for(int i=0;i<stored.size()&&remaining>0;){
            var entry=stored.get(i);
            if(!entry.template.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())){i++;continue;}
            int removed=(int)Math.min(entry.count,remaining);entry.count-=removed;remaining-=removed;
            if(entry.count==0)stored.remove(i);else i++;
        }
        rouletteLedger.add(player,amount);setChanged();return CollectorRoulette.OK;
    }
    public record RouletteRoll(int status,List<CollectorRoulette.Prize> prizes){}
    public RouletteRoll spinRoulette(UUID player,int amount,net.minecraft.util.RandomSource random){
        if(level==null||level.isClientSide()||(amount!=1&&amount!=10))return new RouletteRoll(CollectorRoulette.INVALID,List.of());
        var balance=rouletteLedger.balance(player);
        if(balance.total()<amount)return new RouletteRoll(CollectorRoulette.NO_SPINS,List.of());
        if(rouletteLedger.busy(player,level.getGameTime()))return new RouletteRoll(CollectorRoulette.BUSY,List.of());
        var prizes=CollectorRoulette.roll(random,amount,Math.min(amount,balance.boosted()));
        if(!depositBatch(prizes.stream().flatMap(prize->prize.stacks(level.registryAccess()).stream()).toList()))return new RouletteRoll(CollectorRoulette.MEMORY_FULL,List.of());
        rouletteLedger.spend(player,amount,level.getGameTime());setChanged();return new RouletteRoll(CollectorRoulette.OK,prizes);
    }
    public boolean isEmptyMemory() { return assembly.isEmpty() && autocraft.isEmpty() && stored.isEmpty() && smelter.untouched() && rouletteLedger.isEmpty(); }

    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider provider = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();

        super.saveAdditional(output);
        tag.put("CollectorMemory",exportMemory(provider));
        tag.store("MemoryIdentity", net.minecraft.core.UUIDUtil.CODEC,identity);
    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    public CompoundTag exportMemory(HolderLookup.Provider provider) {
        CompoundTag out=new CompoundTag();
        ListTag list=new ListTag();
        for(Stored e:stored) {
            CompoundTag entry=new CompoundTag();
            entry.put("Item",com.mdk.cosmetic.platform.StackNbt.save(e.template, provider));
            entry.putLong("Count",e.count);
            list.add(entry);
        }
        out.put("Entries",list);
        out.put("VisualResonance",resonance.save());
        out.put("Access",access.save());
        out.put("MeteorAssembly",assembly.save(provider));
        out.put("Autocraft",autocraft.save());
        out.put("RouletteAccounts",rouletteLedger.save());
        out.store("MemoryIdentity", net.minecraft.core.UUIDUtil.CODEC,identity);
        smelter.save(out,provider);
        return out;
    }
    public void importMemory(CompoundTag tag,HolderLookup.Provider provider) {
        stored.clear();automationIndexSize=-1;automationReadyTick=Long.MIN_VALUE;
        resonance.load(tag.getCompoundOrEmpty("VisualResonance"));
        access.load(tag.getCompoundOrEmpty("Access"));
        assembly.load(tag.getCompoundOrEmpty("MeteorAssembly"),provider);
        rouletteLedger.load(tag.getListOrEmpty("RouletteAccounts"));
        if(tag.read("MemoryIdentity", net.minecraft.core.UUIDUtil.CODEC).isPresent())identity=tag.read("MemoryIdentity", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
        ListTag list=tag.getListOrEmpty("Entries");
        for(int i=0;i<list.size();i++) {
            CompoundTag e=list.getCompoundOrEmpty(i);
            ItemStack stack=com.mdk.cosmetic.platform.StackNbt.parse(provider,e.getCompoundOrEmpty("Item"));
            long count=Math.clamp(e.getLongOr("Count", 0L),0L,MAX_PER_TYPE);
            if(stack.isEmpty()||count<=0)continue;
            stack=stack.copyWithCount(1);
            int old=lookup(stack);
            if(old>=0)stored.get(old).count=Math.min(MAX_PER_TYPE,stored.get(old).count+count);
            else stored.add(new Stored(stack,count));
        }
        smelter.load(tag,provider);
        autocraft.load(tag.getCompoundOrEmpty("Autocraft"));
        setChanged();
        CollectorMemoryAutomation.invalidate(this);
        CollectorResonanceData.sync(this);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider provider = input.lookup();

        super.loadAdditional(input);
        importMemory(tag.getCompoundOrEmpty("CollectorMemory"),provider);
    }

    @Override public int getContainerSize(){return 3;}
    @Override public boolean isEmpty(){return getItem(0).isEmpty() && getItem(1).isEmpty() && getItem(2).isEmpty();}
    @Override public ItemStack getItem(int slot){
        return switch(slot){
            case 0 -> smelter.stack(0,false);
            case 1 -> smelter.legacyFuel();
            case 2 -> smelter.stack(0,true);
            default -> ItemStack.EMPTY;
        };
    }
    @Override public ItemStack removeItem(int slot,int count){
        ItemStack current=getItem(slot);
        ItemStack removed=current.split(count);
        if(!removed.isEmpty())setItem(slot,current.isEmpty()?ItemStack.EMPTY:current);
        return removed;
    }
    @Override public ItemStack removeItemNoUpdate(int slot){
        ItemStack current=getItem(slot);
        setItem(slot,ItemStack.EMPTY);
        return current;
    }
    @Override public void setItem(int slot,ItemStack stack){
        if(stack.getCount()>getMaxStackSize())stack.setCount(getMaxStackSize());
        switch(slot){
            case 0 -> smelter.setStack(0,false,stack);
            case 1 -> smelter.setLegacyFuel(stack);
            case 2 -> smelter.setStack(0,true,stack);
        }
    }
    @Override public boolean canPlaceItem(int slot,ItemStack stack) {return slot!=2;}
    @Override public boolean stillValid(Player player){
        return access.permits(player, CollectorMemoryAccess.STORAGE) && level!=null && level.getBlockEntity(worldPosition)==this
                && player.distanceToSqr(worldPosition.getX()+0.5,worldPosition.getY()+0.5,worldPosition.getZ()+0.5)<100.0D;
    }
    @Override public void clearContent(){for(int i=0;i<3;i++)setItem(i,ItemStack.EMPTY);}
    public static void serverTick(Level level,BlockPos pos,CollectorMemoryCoreBlockEntity core) {
        if(level.isClientSide())return;
        core.resonance.tick();
        core.assembly.tick();
        core.autocraft.tick();
        if (level instanceof net.minecraft.server.level.ServerLevel server && (level.getGameTime() & 15L) == 0)
            CollectorVoidPortalController.tickCore(server, pos, core);
        core.smelter.migrateLegacyFuel();
        if(core.smelter.hasInput() && CollectorMemoryStructure.ready(level,CollectorMemoryStructure.soulCenter(pos)))
            core.smelter.tick(level);
    }
}
