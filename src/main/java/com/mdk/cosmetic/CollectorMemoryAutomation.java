package com.mdk.cosmetic;

import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import java.util.*;

/** Stable per-handler type keys, an insertion slot, and live liveness/identity checks on every operation. */
public final class CollectorMemoryAutomation {
    private CollectorMemoryAutomation(){}
    public static CollectorMemoryCoreBlockEntity casingCore(Level level,BlockPos pos,boolean ready){
        if(!level.hasChunkAt(pos)||!level.getBlockState(pos).is(MDKCosmetic.COLLECTOR_MEMORY_CASING.get()))return null;
        for(int y=0;y>=-4;y--)for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
            var at=pos.offset(x,y,z);if(!level.hasChunkAt(at)||!(level.getBlockEntity(at) instanceof CollectorMemoryCoreBlockEntity core))continue;
            var c=at.above(2);if(!CollectorMemoryStructure.isCasing(pos.getX()-c.getX(),pos.getY()-c.getY(),pos.getZ()-c.getZ()))continue;
            if(!ready||CollectorMemoryStructure.ready(level,c))return core;
        }return null;
    }
    public static IItemHandler handler(Level level,BlockPos port){var core=level.getBlockEntity(port) instanceof CollectorMemoryCoreBlockEntity c?c:casingCore(level,port,false);return new MemoryHandler(level,port,core);}

    public static ResourceHandler<ItemResource> resourceHandler(Level level, BlockPos port) {
        return new MemoryResourceHandler((MemoryHandler) handler(level, port));
    }

    private static final class MemoryResourceHandler implements ResourceHandler<ItemResource> {
        private final MemoryHandler base;

        MemoryResourceHandler(MemoryHandler base) {
            this.base = base;
        }

        @Override public int size() { return base.getSlots(); }
        @Override public ItemResource getResource(int slot) { return ItemResource.of(base.getStackInSlot(slot)); }
        @Override public long getAmountAsLong(int slot) {
            var core = base.core();
            return core == null || slot < 0 || slot >= base.types.size() ? 0 : count(core, base.types.get(slot));
        }
        @Override public long getCapacityAsLong(int slot, ItemResource item) {
            return isValid(slot, item) ? Long.MAX_VALUE / 8 : 0;
        }
        @Override public boolean isValid(int slot, ItemResource item) {
            return !item.isEmpty() && base.isItemValid(slot, item.toStack());
        }
        @Override public int insert(int slot, ItemResource item, int amount, TransactionContext tx) {
            var core = base.core();
            if (core == null || base.level.isClientSide() || amount <= 0 || !isValid(slot, item)) return 0;
            core.trackAutomationChange(item, tx);
            return CollectorMemoryAutomation.insert(core, item.toStack(amount), false);
        }
        @Override public int extract(int slot, ItemResource item, int amount, TransactionContext tx) {
            var core = base.core();
            if (core == null || base.level.isClientSide() || amount <= 0 || slot < 0
                    || slot >= base.types.size() || !item.matches(base.types.get(slot))) return 0;
            core.trackAutomationChange(item, tx);
            return CollectorMemoryAutomation.extract(core, base.types.get(slot), amount, false).getCount();
        }
    }

    public static void invalidate(CollectorMemoryCoreBlockEntity core){
        var l=core.getLevel();if(l==null||l.isClientSide())return;var center=core.getBlockPos().above(2);l.invalidateCapabilities(core.getBlockPos());
        for(int x=-2;x<=2;x++)for(int y=-2;y<=2;y++)for(int z=-2;z<=2;z++)if(CollectorMemoryStructure.isCasing(x,y,z)){var p=center.offset(x,y,z);if(l.hasChunkAt(p))l.invalidateCapabilities(p);}
    }
    public static long count(CollectorMemoryCoreBlockEntity core,ItemStack template){return core.countAt(core.automationIndex(template));}
    public static ItemStack extract(CollectorMemoryCoreBlockEntity core,ItemStack template,int amount,boolean simulate){
        if(amount<=0)return ItemStack.EMPTY;int i=core.automationIndex(template);if(i<0)return ItemStack.EMPTY;int n=(int)Math.min(core.countAt(i),Math.min(amount,template.getMaxStackSize()));return n<=0?ItemStack.EMPTY:simulate?template.copyWithCount(n):core.withdraw(i,n);
    }
    public static int insert(CollectorMemoryCoreBlockEntity core,ItemStack stack,boolean simulate){
        long room=Long.MAX_VALUE/8-count(core,stack);int n=(int)Math.min(stack.getCount(),Math.max(0,room));return n<=0?0:simulate?n:core.deposit(stack.copyWithCount(n));
    }
    public static final class MemoryHandler implements IItemHandler {
        private final Level level;private final BlockPos port,corePos;private final UUID identity;
        private final List<ItemStack> types=new ArrayList<>();
        MemoryHandler(Level level,BlockPos pos,CollectorMemoryCoreBlockEntity core){this.level=level;port=pos.immutable();corePos=core==null?null:core.getBlockPos();identity=core==null?null:core.identity();if(core!=null)for(int i=0;i<core.types();i++)types.add(core.view(i).copyWithCount(1));}
        public CollectorMemoryCoreBlockEntity core(){
            if(corePos==null||!level.hasChunkAt(port)||!level.hasChunkAt(corePos)||!(level.getBlockEntity(corePos) instanceof CollectorMemoryCoreBlockEntity c)||!c.identity().equals(identity))return null;
            if(!port.equals(corePos)&&!level.getBlockState(port).is(MDKCosmetic.COLLECTOR_MEMORY_CASING.get()))return null;
            return c.automationReady()?c:null;
        }
        @Override public int getSlots(){return types.size()+1;}
        private boolean slot(int slot){return slot>=0&&slot<getSlots();}
        @Override public ItemStack getStackInSlot(int slot){var c=core();if(c==null||slot<0||slot>=types.size())return ItemStack.EMPTY;var template=types.get(slot);int n=(int)Math.min(Integer.MAX_VALUE,count(c,template));return n==0?ItemStack.EMPTY:template.copyWithCount(n);}
        @Override public int getSlotLimit(int slot){return slot(slot)?Integer.MAX_VALUE:0;}
        @Override public boolean isItemValid(int slot,ItemStack stack){return slot(slot)&&!stack.isEmpty()&&(slot==types.size()||ItemStack.isSameItemSameComponents(stack,types.get(slot)));}
        @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){var c=core();if(c==null||level.isClientSide()||!isItemValid(slot,stack))return stack;int n=insert(c,stack,simulate);return n==stack.getCount()?ItemStack.EMPTY:stack.copyWithCount(stack.getCount()-n);}
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate){var c=core();return c==null||level.isClientSide()||slot<0||slot>=types.size()?ItemStack.EMPTY:extract(c,types.get(slot),amount,simulate);}
    }
}
