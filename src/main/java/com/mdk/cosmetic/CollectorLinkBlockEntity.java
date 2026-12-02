package com.mdk.cosmetic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Two-part merchant-style trading and soul stress recovery interface. */
public final class CollectorLinkBlockEntity extends BaseContainerBlockEntity {
    // coin input, result preview, recovery input
    private NonNullList<ItemStack> items=NonNullList.withSize(3,ItemStack.EMPTY);
    private boolean active;
    private final java.util.Set<java.util.UUID> viewers=new java.util.HashSet<>();
    private int clientViewers;
    private float mouth,oldMouth;
    public void startViewing(Player p){if(level!=null&&!level.isClientSide()&&viewers.add(p.getUUID()))CollectorResonanceData.sync(this);}
    public void stopViewing(Player p){if(level!=null&&!level.isClientSide()&&viewers.remove(p.getUUID()))CollectorResonanceData.sync(this);}
    public int viewerCount(){return level!=null&&level.isClientSide()?clientViewers:viewers.size();}
    public float mouth(float partial){return oldMouth+(mouth-oldMouth)*partial;}
    public static void clientTick(CollectorLinkBlockEntity link){link.oldMouth=link.mouth;link.mouth=net.minecraft.util.Mth.approach(link.mouth,link.clientViewers>0?1:0,.12F);}
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){var t=new CompoundTag();t.putInt("MechanicalViewers",viewers.size());return t;}
    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input,HolderLookup.Provider registries){
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);clientViewers=Math.clamp(tag.getIntOr("MechanicalViewers", 0),0,1024);}
    @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.world.level.storage.ValueInput input,HolderLookup.Provider registries){handleUpdateTag(input,registries);}

    /** 2 seconds of server-side preparation before a preview stack becomes available. */
    public static final int TRADE_TICKS = 40;
    private int tradeTicks;
    private int selectedOffer;
    public final ContainerData data=new ContainerData() {
        @Override public int get(int index) {
            if (index==0) return currentStress();
            if (index==1) return active?1:0;
            if (index==2) return tradeTicks;
            if (index==3) return selectedOffer;
            if (index==4) return memoryCore()!=null?1:0;
            return 0;
        }
        @Override public void set(int index,int value) { /* server authoritative */ }
        @Override public int getCount() { return 5; }
    };
    public CollectorLinkBlockEntity(BlockPos pos, BlockState state) {
        super(MDKCosmetic.COLLECTOR_LINK_BE.get(),pos,state);
    }
    @Override public int getContainerSize() { return 3; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> values) { items=values; }
    @Override protected Component getDefaultName() {
        return Component.translatable("menu.mdkcosmetic.collector_link");
    }
    @Override protected AbstractContainerMenu createMenu(int id,Inventory inv) {
        return new CollectorLinkMenu(id,inv,this,data,this);
    }
    @Override public boolean canPlaceItem(int slot,ItemStack item) {
        if (slot==0) return item.is(MDKCosmetic.POWER_ESSENCE.get())||item.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())||item.is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get());
        if (slot==2) return item.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())
                || item.is(MDKCosmetic.POWER_ESSENCE.get());
        return false;
    }
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider registries = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();

        super.saveAdditional(output);
        tag.putInt("CollectorTradeOffer",selectedOffer);
        tag.putInt("CollectorOfferFormat",3);
        tag.putString("CollectorTradeOfferId",CollectorOffers.id(selectedOffer));
        // Ghost output is deliberately never serialized or dropped as free loot.
        NonNullList<ItemStack> safe=NonNullList.withSize(3,ItemStack.EMPTY);
        safe.set(0,items.get(0));safe.set(2,items.get(2));
        com.mdk.cosmetic.platform.LegacyValues.saveItems(tag,safe,registries);
    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider registries = input.lookup();

        super.loadAdditional(input);
        items=NonNullList.withSize(3,ItemStack.EMPTY);
        com.mdk.cosmetic.platform.LegacyValues.loadItems(tag,items,registries);
        items.set(1,ItemStack.EMPTY);
        int persisted=tag.contains("CollectorTradeOfferId")?CollectorOffers.indexOfId(tag.getStringOr("CollectorTradeOfferId", "")):-1;
        selectedOffer=CollectorOffers.purchasable(persisted)?persisted:0;
        tradeTicks=0; // no free output / preparation after unloading or reloading
    }
    public CollectorSoulStorageBlockEntity core() {
        if(level==null) return null;
        BlockState state=level.getBlockState(worldPosition);
        if (!state.is(MDKCosmetic.COLLECTOR_LINK.get())) return null;
        Direction outward=state.getValue(CollectorLinkBlock.FACING);
        BlockPos corePos=worldPosition.relative(outward.getOpposite());
        return level.getBlockEntity(corePos) instanceof CollectorSoulStorageBlockEntity core ? core:null;
    }
    /** The permanent memory upgrade is resolved from the existing soul center. */
    public CollectorMemoryCoreBlockEntity memoryCore() {
        CollectorSoulStorageBlockEntity soul=core();
        if(!active || soul==null || level==null)return null;
        return CollectorMemoryStructure.findCore(level,soul.getBlockPos());
    }
    public int currentStress() {
        CollectorSoulStorageBlockEntity core=core();
        return core==null?0:core.getStress();
    }
    public boolean isActive() { return active; }
    public boolean offerUnlocked(int id){return !CollectorOffers.requiresMemory(id)||memoryCore()!=null;}
    public void selectOffer(int id) {
        if (level==null || level.isClientSide() || id<0 || id>=CollectorOffers.COUNT || !CollectorOffers.purchasable(id) || !offerUnlocked(id)) return;
        if (selectedOffer==id) return;
        selectedOffer=id;
        tradeTicks=0;
        items.set(1,ItemStack.EMPTY);
        setChanged();
    }
    /** Server validates offer, price, output count and active structure. */
    public boolean canCompleteTrade() {
        if (level==null || level.isClientSide() || !active || tradeTicks<TRADE_TICKS || !CollectorOffers.purchasable(selectedOffer) || !offerUnlocked(selectedOffer)) return false;
        CollectorSoulStorageBlockEntity core=core();
        ItemStack expected=CollectorOffers.preview(selectedOffer);
        return core!=null && core.isAssembled() && core.getStress()<100
                && items.get(0).is(CollectorOffers.currency(selectedOffer))
                && items.get(0).getCount()>=CollectorOffers.cost(selectedOffer)
                && ItemStack.isSameItemSameComponents(items.get(1),expected)
                && items.get(1).getCount()==expected.getCount();
    }
    public void completeTrade(Player player) {
        // onTake runs after vanilla takes output. Recheck inputs and structure.
        if(level==null || level.isClientSide() || !active || tradeTicks<TRADE_TICKS || !CollectorOffers.purchasable(selectedOffer) || !offerUnlocked(selectedOffer)) return;
        CollectorSoulStorageBlockEntity core=core();
        if(core==null || !core.isAssembled() || core.getStress()>=100) return;
        ItemStack coins=items.get(0);
        if(!coins.is(CollectorOffers.currency(selectedOffer))
                || coins.getCount()<CollectorOffers.cost(selectedOffer)) return;
        coins.shrink(CollectorOffers.cost(selectedOffer));
        items.set(1,ItemStack.EMPTY);
        tradeTicks=0;
        core.addStress(CollectorOffers.stress(selectedOffer));
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
            CollectorAdvancementEvents.onCollectorTrade(serverPlayer, CollectorOffers.product(selectedOffer));
        level.playSound(null,worldPosition,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,0.9F,1.15F);
        setChanged();
    }
    public void dropInputs() {
        if(level==null || level.isClientSide())return;
        for(int i:new int[]{0,2}) {
            ItemStack stack=items.get(i);
            if(!stack.isEmpty()) Block.popResource(level,worldPosition,stack.copy());
            items.set(i,ItemStack.EMPTY);
        }
        items.set(1,ItemStack.EMPTY);
        setChanged();
    }
    public static void serverTick(Level level,BlockPos pos,BlockState state,CollectorLinkBlockEntity link) {
        if(level.isClientSide()) return;
        if(level.getGameTime()%10==0&&level instanceof net.minecraft.server.level.ServerLevel server){boolean changed=link.viewers.removeIf(id->{var p=server.getServer().getPlayerList().getPlayer(id);return p==null||!(p.containerMenu instanceof CollectorLinkMenu menu)||!menu.usesController(link);});if(changed)CollectorResonanceData.sync(link);}

        if ((level.getGameTime()+(pos.asLong()&31))%10==0) {
            boolean formed=CollectorStructure.inspect(level,pos,state.getValue(CollectorLinkBlock.FACING)).formed();
            link.active=formed;
            if (state.getValue(CollectorLinkBlock.ACTIVE)!=formed)
                level.setBlock(pos,state.setValue(CollectorLinkBlock.ACTIVE,formed),3);
        }
        CollectorSoulStorageBlockEntity core=link.core();
        if(link.active && core!=null && core.isAssembled() && core.getStress()>0) {
            ItemStack offering=link.items.get(2);
            if(offering.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get()) || offering.is(MDKCosmetic.POWER_ESSENCE.get())) {
                int amount=offering.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())?100:1;
                offering.shrink(1);
                core.reduceStress(amount);
                link.setChanged();
                level.playSound(null,pos,SoundEvents.EXPERIENCE_ORB_PICKUP,SoundSource.BLOCKS,0.45F,1.35F);
            }
        }
        // The output is a protected, unpersisted preview. No coins: no animation.
        // The client sees the server-synchronized progress via ContainerData index 2.
        boolean offer=CollectorOffers.purchasable(link.selectedOffer) && link.offerUnlocked(link.selectedOffer) && link.active && core!=null && core.isAssembled() && core.getStress()<100
                && link.items.get(0).is(CollectorOffers.currency(link.selectedOffer))
                && link.items.get(0).getCount()>=CollectorOffers.cost(link.selectedOffer);
        if (!offer) {
            if (link.tradeTicks!=0 || !link.items.get(1).isEmpty()) {
                link.tradeTicks=0;
                link.items.set(1,ItemStack.EMPTY);
                link.setChanged();
            }
        } else if (link.items.get(1).isEmpty()) {
            if (link.tradeTicks<TRADE_TICKS) link.tradeTicks++;
            if (link.tradeTicks>=TRADE_TICKS) {
                // Product and price are determined exclusively by the selected server offer.
                link.items.set(1,CollectorOffers.preview(link.selectedOffer));
                link.setChanged();
                level.playSound(null,pos,SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.BLOCKS,0.55F,1.30F);
            }
        } else {
            link.tradeTicks=TRADE_TICKS; // static filled bar until output is collected
        }
    }
}
