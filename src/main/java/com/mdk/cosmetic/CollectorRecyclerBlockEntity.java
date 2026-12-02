package com.mdk.cosmetic;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/** A paid batch locks its 27 inputs; unspent fractions and paid status survive saves. */
public final class CollectorRecyclerBlockEntity extends BlockEntity implements Container,MenuProvider {
    public static final int INPUTS=27,OUTPUT=27,FUEL=28,SIZE=29,INTERVAL=10,QUANTITY=8;
    private NonNullList<ItemStack> items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
    private long raw,totalRaw,processed,produced;
    private boolean running,paid,paused,connected,autoEnabled=true;
    private int clock,cursor,status;
    public CollectorRecyclerBlockEntity(BlockPos pos,BlockState state){super(CollectorAutomationRegistry.RECYCLER_BE.get(),pos,state);}
    public long raw(){return raw;}public long totalRaw(){return totalRaw;}public long processed(){return processed;}public long produced(){return produced;}
    public boolean connected(){return level!=null&&!level.isClientSide()?CollectorDeviceConnection.find(level,worldPosition)!=null:connected;}
    public boolean locked(){return running;}public boolean paid(){return paid;}public boolean paused(){return paused;}
    public final ContainerData data=new ContainerData(){public int get(int i){if(i<16){long n=i<4?raw:i<8?totalRaw:i<12?processed:produced;return(int)(n>>>((i%4)*16))&65535;}return switch(i){case 16->clock;case 17->running?1:0;case 18->paid?1:0;case 19->paused?1:0;case 20->connected()?1:0;case 21->status;default->0;};}public void set(int i,int value){}public int getCount(){return 22;}};
    public boolean start(){
        if(level==null||level.isClientSide()||running||!hasInput())return false;
        if(!connected()){var fuel=items.get(FUEL);if(!fuel.is(MDKCosmetic.POWER_ESSENCE.get())||fuel.isEmpty()){status=2;setChanged();return false;}fuel.shrink(1);paid=true;}else paid=false;
        running=true;paused=false;autoEnabled=true;clock=0;status=1;setChanged();return true;
    }
    public boolean pause(){if(!running)return false;paused=!paused;setChanged();return true;}
    public void stop(){running=false;paid=false;paused=false;autoEnabled=false;clock=0;setChanged();}
    private boolean hasInput(){for(int i=0;i<INPUTS;i++)if(CollectorRecyclingValues.units(items.get(i))>0)return true;return false;}
    private boolean emit(){
        boolean dirty=false;while(raw>=CollectorRecyclingValues.SHARD_COST){var out=items.get(OUTPUT);if(!out.isEmpty()&&(!out.is(MDKCosmetic.POWER_ESSENCE.get())||out.getCount()>=out.getMaxStackSize()))break;
            if(produced==Long.MAX_VALUE)break;if(out.isEmpty())items.set(OUTPUT,new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));else out.grow(1);raw-=CollectorRecyclingValues.SHARD_COST;produced++;dirty=true;
        }return dirty;
    }
    public static void tick(CollectorRecyclerBlockEntity be){
        if(be.level==null||be.level.isClientSide())return;boolean before=be.connected;be.connected=be.connected();boolean dirty=before!=be.connected;
        if(be.emit())dirty=true;
        if(be.running&&!be.paid&&!be.connected){be.running=false;be.paid=false;be.paused=false;be.clock=0;be.status=2;dirty=true;}
        if(!be.running&&be.connected&&be.autoEnabled&&be.hasInput()){be.running=true;be.paid=false;be.paused=false;dirty=true;}
        boolean active=be.running&&!be.paused;
        if(active&&be.raw>=CollectorRecyclingValues.SHARD_COST){be.status=be.produced==Long.MAX_VALUE?5:3;if(be.status==5){be.paused=true;dirty=true;}active=false;}
        if(active){
            be.status=1;if(++be.clock>=INTERVAL){be.clock=0;int remaining=QUANTITY;
                for(int visit=0;visit<INPUTS&&remaining>0;visit++){int slot=(be.cursor+visit)%INPUTS;var stack=be.items.get(slot);int value=CollectorRecyclingValues.units(stack);if(value<=0)continue;
                    int n=Math.min(remaining,stack.getCount());long credit=(long)n*value;
                    if(be.totalRaw>Long.MAX_VALUE-credit||be.raw>Long.MAX_VALUE-credit||be.processed>Long.MAX_VALUE-n){be.status=5;be.paused=true;active=false;dirty=true;break;}
                    stack.shrink(n);be.raw+=credit;be.totalRaw+=credit;be.processed+=n;remaining-=n;dirty=true;
                }be.cursor=(be.cursor+1)%INPUTS;if(be.emit())dirty=true;
                if(!be.hasInput()){be.running=false;be.paid=false;be.paused=false;be.status=0;active=false;dirty=true;}
            }
        }else if(be.paused)be.status=be.status==5?5:4;else if(!be.running&&be.status!=5)be.status=be.hasInput()?be.connected?0:2:0;
        if(be.getBlockState().getValue(CollectorRecyclerBlock.ACTIVE)!=active)be.level.setBlock(be.worldPosition,be.getBlockState().setValue(CollectorRecyclerBlock.ACTIVE,active),3);
        if(dirty)be.setChanged();
    }
    public CompoundTag stats(){var t=new CompoundTag();t.putInt("RawScale",CollectorRecyclingValues.SCALE);t.putLong("Raw",raw);t.putLong("Total",totalRaw);t.putLong("Processed",processed);t.putLong("Produced",produced);return t;}
    public void readStats(CompoundTag t){raw=CollectorRecyclingValues.savedUnits(t,"Raw");totalRaw=Math.max(raw,CollectorRecyclingValues.savedUnits(t,"Total"));processed=Math.max(0,t.getLongOr("Processed", 0L));produced=Math.max(0,t.getLongOr("Produced", 0L));}
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider provider = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();
super.saveAdditional(output);com.mdk.cosmetic.platform.LegacyValues.saveItems(tag,items,provider);tag.put("Recycling",stats());tag.putBoolean("Running",running);tag.putBoolean("Paid",paid);tag.putBoolean("Paused",paused);tag.putBoolean("Auto",autoEnabled);tag.putInt("Clock",clock);tag.putInt("Cursor",cursor);
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider provider = input.lookup();
super.loadAdditional(input);items=NonNullList.withSize(SIZE,ItemStack.EMPTY);com.mdk.cosmetic.platform.LegacyValues.loadItems(tag,items,provider);readStats(tag.getCompoundOrEmpty("Recycling"));running=tag.getBooleanOr("Running", false);paid=tag.getBooleanOr("Paid", false)&&running;paused=tag.getBooleanOr("Paused", false);autoEnabled=!tag.contains("Auto")||tag.getBooleanOr("Auto", false);clock=Math.clamp(tag.getIntOr("Clock", 0),0,INTERVAL-1);cursor=Math.floorMod(tag.getIntOr("Cursor", 0),INPUTS);}
    @Override public Component getDisplayName(){return Component.translatable("block.mdkcosmetic.collector_recycler");}
    @Override public AbstractContainerMenu createMenu(int id,Inventory inventory,Player player){return new CollectorRecyclerMenu(id,inventory,this,data);}
    @Override public int getContainerSize(){return SIZE;}@Override public boolean isEmpty(){return items.stream().allMatch(ItemStack::isEmpty);}
    @Override public ItemStack getItem(int slot){return slot>=0&&slot<SIZE?items.get(slot):ItemStack.EMPTY;}
    @Override public ItemStack removeItem(int slot,int count){var taken=ContainerHelper.removeItem(items,slot,count);if(!taken.isEmpty())setChanged();return taken;}
    @Override public ItemStack removeItemNoUpdate(int slot){return ContainerHelper.takeItem(items,slot);}
    @Override public void setItem(int slot,ItemStack stack){if(slot<0||slot>=SIZE)return;items.set(slot,stack);if(stack.getCount()>stack.getMaxStackSize())stack.setCount(stack.getMaxStackSize());setChanged();}
    @Override public boolean canPlaceItem(int slot,ItemStack stack){return slot<INPUTS&&!locked()&&CollectorRecyclingValues.units(stack)>0||slot==FUEL&&!connected()&&stack.is(MDKCosmetic.POWER_ESSENCE.get());}
    @Override public boolean stillValid(Player p){return level!=null&&level.getBlockEntity(worldPosition)==this&&p.distanceToSqr(worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5)<=64;}
    @Override public void clearContent(){items.clear();setChanged();}
    public net.neoforged.neoforge.transfer.ResourceHandler<net.neoforged.neoforge.transfer.item.ItemResource> storage(Direction side) {
        return new net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler(items) {
            @Override public boolean isValid(int slot,net.neoforged.neoforge.transfer.item.ItemResource item) {
                return side != Direction.DOWN && slot >= 0 && slot < SIZE && !item.isEmpty() && canPlaceItem(slot,item.toStack());
            }
            @Override public int extract(int slot,net.neoforged.neoforge.transfer.item.ItemResource item,int amount,
                    net.neoforged.neoforge.transfer.transaction.TransactionContext transaction) {
                if (slot != OUTPUT || side != null && side != Direction.DOWN) return 0;
                return super.extract(slot,item,amount,transaction);
            }
            @Override protected void onContentsChanged(int slot,ItemStack previous) { setChanged(); }
        };
    }
    public IItemHandler handler(Direction side){return new IItemHandler(){public int getSlots(){return SIZE;}public ItemStack getStackInSlot(int i){return getItem(i).copy();}public int getSlotLimit(int i){return i>=0&&i<SIZE?64:0;}public boolean isItemValid(int i,ItemStack s){return side!=Direction.DOWN&&i>=0&&i<SIZE&&canPlaceItem(i,s);}public ItemStack insertItem(int i,ItemStack s,boolean simulate){
        if(!isItemValid(i,s))return s;var old=getItem(i);if(!old.isEmpty()&&!ItemStack.isSameItemSameComponents(old,s))return s;int n=Math.min(s.getCount(),s.getMaxStackSize()-old.getCount());if(n<=0)return s;if(!simulate){if(old.isEmpty())items.set(i,s.copyWithCount(n));else old.grow(n);setChanged();}return n==s.getCount()?ItemStack.EMPTY:s.copyWithCount(s.getCount()-n);
    }public ItemStack extractItem(int i,int n,boolean simulate){if(i!=OUTPUT||side!=null&&side!=Direction.DOWN||n<=0)return ItemStack.EMPTY;var old=getItem(i);int amount=Math.min(old.getCount(),n);return amount==0?ItemStack.EMPTY:simulate?old.copyWithCount(amount):removeItem(i,amount);}};}
}
