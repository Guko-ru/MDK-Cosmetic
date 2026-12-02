package com.mdk.cosmetic;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
public final class CollectorTransferMenu extends AbstractContainerMenu {
    public static final int LINK=9,BUFFER=10,PLAYER_START=11;
    public static final int SCROLL_UP=4, SCROLL_DOWN=5;
    private final Container buffer,ghost;private final ContainerData data;
    private final SimpleContainerData filterData = new SimpleContainerData(6);
    private int filterRow;
    public CollectorTransferMenu(int id,Inventory inv){this(id,inv,new SimpleContainer(1),new SimpleContainerData(13));}
    public CollectorTransferMenu(int id,Inventory inv,Container inventory,ContainerData data){
        super(CollectorAutomationRegistry.PORT_MENU.get(),id);this.buffer=inventory;this.data=data;
        ghost=inventory instanceof CollectorTransferBlockEntity be?new SimpleContainer(10){
            public ItemStack getItem(int i) { return i == LINK ? be.preview() : be.filter(filterRow * 3 + i); }
            public void setItem(int i, ItemStack s) { if(i < 9) be.filter(filterRow * 3 + i, s); }
            public ItemStack removeItem(int i,int n){return ItemStack.EMPTY;}
        }:new SimpleContainer(10);
        for(int i=0;i<9;i++)addSlot(new Slot(ghost,i,26+i%3*20,67+i/3*20){public boolean mayPlace(ItemStack s){return false;}public boolean mayPickup(Player p){return false;}});
        addSlot(new Slot(ghost,LINK,350,67){public boolean mayPlace(ItemStack s){return false;}public boolean mayPickup(Player p){return false;}});
        addSlot(new Slot(inventory,0,350,121){public boolean mayPlace(ItemStack s){return false;}});
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,26+col*18,212+row*18));for(int col=0;col<9;col++)addSlot(new Slot(inv,col,26+col*18,270));addDataSlots(data);
        addDataSlots(filterData);
    }
    private int maxFilterRow(CollectorTransferBlockEntity bus) { return Math.max(0, bus.lastFilterRow() - 2); }
    public int visibleFilterRow() { return filterInt(0); }
    public int visibleLastFilterRow() { return filterInt(2); }
    public int filterCount() { return filterInt(4); }
    private int filterInt(int i) { return (filterData.get(i) & 65535) | (filterData.get(i + 1) << 16); }
    private void filterInt(int i, int value) {
        filterData.set(i, value & 65535);
        filterData.set(i + 1, value >>> 16);
    }
    @Override public void broadcastChanges() {
        if (buffer instanceof CollectorTransferBlockEntity bus) {
            int end = maxFilterRow(bus);
            filterRow = Math.clamp(filterRow, 0, end);
            filterInt(0, filterRow);
            filterInt(2, end);
            filterInt(4, bus.filterCount());
        }
        super.broadcastChanges();
    }
    public boolean importer(){return data.get(0)!=0;}public boolean enabled(){return data.get(1)!=0;}public boolean blacklist(){return data.get(2)!=0;}public boolean exact(){return data.get(3)!=0;}public int redstone(){return data.get(4);}public int status(){return data.get(5);}public int lastCount(){return data.get(6);}public boolean linked(){return data.get(8)!=0;}public long moved(){long n=0;for(int i=0;i<4;i++)n|=((long)data.get(i+9)&65535)<<(i*16);return n;}
    private void setFilter(int i,ItemStack s){if(i>=0&&i<9){ghost.setItem(i,s.isEmpty()?ItemStack.EMPTY:s.copyWithCount(1));broadcastChanges();}}
    @Override public void clicked(int slot,int button,ContainerInput type,Player p){
        if(!stillValid(p))return;if(slot>=0&&slot<10){if(slot==LINK)return;if(type==ContainerInput.PICKUP)setFilter(slot,button==1?ItemStack.EMPTY:getCarried());else if(type==ContainerInput.QUICK_MOVE)setFilter(slot,ItemStack.EMPTY);else if(type==ContainerInput.SWAP&&button>=0&&button<9)setFilter(slot,p.getInventory().getItem(button));return;}super.clicked(slot,button,type,p);
    }
    @Override public boolean clickMenuButton(Player p,int id){
        if (!stillValid(p) || !(buffer instanceof CollectorTransferBlockEntity be) || id < 0 || id > SCROLL_DOWN) return false;
        if (id == SCROLL_UP || id == SCROLL_DOWN) {
            filterRow = Math.clamp(filterRow + (id == SCROLL_DOWN ? 1 : -1), 0, maxFilterRow(be));
        } else be.toggle(id);
        broadcastChanges();
        return true;
    }
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(!stillValid(p)||index<0||index>=slots.size()||index<BUFFER)return ItemStack.EMPTY;var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;var s=slot.getItem();
        if(index==BUFFER){var copy=s.copy();if(!moveItemStackTo(s,PLAYER_START,slots.size(),true))return ItemStack.EMPTY;if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();return copy;}
        for(int i=0;i<9;i++) if(ghost.getItem(i).isEmpty()){setFilter(i,s);return ItemStack.EMPTY;}
        if (buffer instanceof CollectorTransferBlockEntity bus) {
            int next = bus.nextFilter();
            bus.filter(next, s);
            filterRow = Math.max(0, next / 3 - 2);
            broadcastChanges();
        }
        return ItemStack.EMPTY;
    }
    @Override public boolean stillValid(Player p){return buffer.stillValid(p);}
}
