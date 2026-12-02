package com.mdk.cosmetic;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
public final class CollectorRecyclerMenu extends AbstractContainerMenu {
    public static final int PLAYER_START=29,HOTBAR_START=56;
    private final Container inventory;private final ContainerData data;
    public CollectorRecyclerMenu(int id,Inventory inv){this(id,inv,new SimpleContainer(29),new SimpleContainerData(22));}
    public CollectorRecyclerMenu(int id,Inventory inv,Container inventory,ContainerData data){
        super(CollectorAutomationRegistry.RECYCLER_MENU.get(),id);this.inventory=inventory;this.data=data;
        for(int i=0;i<27;i++){final int slot=i;addSlot(new Slot(inventory,i,26+i%9*18,63+i/9*18){public boolean mayPlace(ItemStack s){return !running()&&CollectorRecyclingValues.units(s)>0;}public boolean mayPickup(Player p){return !running();}});}
        addSlot(new Slot(inventory,27,350,97){public boolean mayPlace(ItemStack s){return false;}});
        addSlot(new Slot(inventory,28,374,170){public boolean isActive(){return !connected();}public boolean mayPlace(ItemStack s){return isActive()&&s.is(MDKCosmetic.POWER_ESSENCE.get());}public boolean mayPickup(Player p){return isActive();}});
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,26+col*18,212+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,26+col*18,270));addDataSlots(data);
    }
    private long number(int first){long n=0;for(int i=0;i<4;i++)n|=((long)data.get(first+i)&65535)<<(i*16);return n;}
    public long raw(){return number(0);}public long totalRaw(){return number(4);}public long processed(){return number(8);}public long produced(){return number(12);}
    public int clock(){return data.get(16);}public boolean running(){return data.get(17)!=0;}public boolean paid(){return data.get(18)!=0;}public boolean paused(){return data.get(19)!=0;}public boolean connected(){return data.get(20)!=0;}public int status(){return data.get(21);}
    @Override public boolean clickMenuButton(Player p,int id){if(!stillValid(p)||!(inventory instanceof CollectorRecyclerBlockEntity be))return false;if(id==0){if(running())be.pause();else be.start();}else if(id==1)be.stop();else return false;broadcastChanges();return true;}
    @Override public boolean stillValid(Player p){return inventory.stillValid(p);}
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(index<0||index>=slots.size())return ItemStack.EMPTY;var slot=slots.get(index);if(!slot.hasItem()||!slot.isActive()||!slot.mayPickup(p))return ItemStack.EMPTY;var s=slot.getItem();var before=s.copy();
        if(index<PLAYER_START){if(!moveItemStackTo(s,PLAYER_START,slots.size(),true))return ItemStack.EMPTY;}
        else if(s.is(MDKCosmetic.POWER_ESSENCE.get())&&!connected()){if(!moveItemStackTo(s,28,29,false))return ItemStack.EMPTY;}
        else if(!running()&&CollectorRecyclingValues.units(s)>0){if(!moveItemStackTo(s,0,27,false))return ItemStack.EMPTY;}else return ItemStack.EMPTY;
        if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();slot.onTake(p,s);return before;
    }
}
