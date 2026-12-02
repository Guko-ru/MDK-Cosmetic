package com.mdk.cosmetic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Independent exchange lanes, with deferred refunds for legacy partial payments. */
public final class EssenceWorktableBlockEntity extends BaseContainerBlockEntity {
    public static final int CYCLE_TICKS = 64, PAYOUT = 16, SHARD_PAYOUT = 64;
    public static final int SLOT_COUNT = 5;
    private NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private int legacyShards;
    private int shardProgress;
    private int coinProgress;
    private int refundableCoins;
    private int tickCounter;
    private boolean connected;
    public boolean connected(){return connected;}

    public final ContainerData data = new ContainerData() {
        @Override public int get(int index) { return index == 0 ? shardProgress : index == 1 ? coinProgress : index==2&&connected ? 1 : 0; }
        @Override public void set(int index, int value) {
            if (index == 0) shardProgress = Math.clamp(value, 0, 63);
            if (index == 1) coinProgress = Math.clamp(value, 0, CYCLE_TICKS - 1);
        }
        @Override public int getCount() { return 3; }
    };

    public EssenceWorktableBlockEntity(BlockPos pos, BlockState state) {
        super(MDKCosmetic.ESSENCE_WORKTABLE_BE.get(), pos, state);
    }
    @Override public int getContainerSize() { return SLOT_COUNT; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> newItems) { items = newItems; }
    @Override protected Component getDefaultName() { return Component.translatable("menu.mdkcosmetic.essence_worktable"); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new EssenceWorktableMenu(id, inventory, this, data);
    }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == 0 && stack.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())
                || slot == 4 && stack.is(MDKCosmetic.POWER_ESSENCE.get())
                || slot == 2 && stack.is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get());
    }
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider registries = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();

        super.saveAdditional(output);
        com.mdk.cosmetic.platform.LegacyValues.saveItems(tag, items, registries);
        tag.putInt("EssenceProgress", legacyShards);
        tag.putInt("ShardExchangeTicks",shardProgress);
        tag.putInt("ExchangeTicks", coinProgress);
        tag.putInt("RefundCoins", refundableCoins);
    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider registries = input.lookup();

        super.loadAdditional(input);
        items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
        com.mdk.cosmetic.platform.LegacyValues.loadItems(tag, items, registries);
        shardProgress = Math.clamp(tag.getIntOr("ShardExchangeTicks", 0),0,CYCLE_TICKS-1);
        legacyShards = Math.clamp(tag.getIntOr("EssenceProgress", 0), 0, 63);
        coinProgress = Math.clamp(tag.getIntOr("ExchangeTicks", 0), 0, CYCLE_TICKS - 1);
        refundableCoins = Math.clamp(tag.contains("RefundCoins") ? tag.getIntOr("RefundCoins", 0) : tag.getIntOr("CoinProgress", 0), 0, 63);
    }
    public static void serverTick(Level level, BlockPos pos, BlockState state, EssenceWorktableBlockEntity table) {
        if(level.isClientSide())return;
        if (table.tickCounter++ % 10 == 0) {
            EssenceWorktableBlock.upgradeLegacy(level, pos, state);
            table.connected = table.isConnected(level, pos);
        }
        if (table.legacyShards > 0 && table.getItem(0).isEmpty()) {
            table.setItem(0, new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), table.legacyShards));
            table.legacyShards = 0;
            table.setChanged();
        }
        if (table.refundableCoins > 0 && table.getItem(1).isEmpty()) {
            table.setItem(1, new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), table.refundableCoins));
            table.refundableCoins = 0;
            table.setChanged();
        }
        table.shardProgress=table.exchange(level,pos,0,MDKCosmetic.CHARGED_POWER_ESSENCE.get(),MDKCosmetic.POWER_ESSENCE.get(),SHARD_PAYOUT,table.shardProgress);
        table.coinProgress=table.exchange(level,pos,2,MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),MDKCosmetic.CHARGED_POWER_ESSENCE.get(),PAYOUT,table.coinProgress);
    }
    private int exchange(Level level,BlockPos pos,int slot,Item currency,Item product,int payout,int elapsed) {
        var input=getItem(slot);
        var output=getItem(slot+1);
        if (!input.is(currency)) {
            if(elapsed>0) setChanged();
            return 0;
        }
        if (!output.isEmpty() && (!output.is(product) || output.getCount()+payout>output.getMaxStackSize())) return elapsed;
        boolean supplied=elapsed+1==CYCLE_TICKS?isConnected(level,pos):connected;
        if (!supplied && !getItem(4).is(MDKCosmetic.POWER_ESSENCE.get())) return elapsed;
        setChanged();
        if (elapsed+1<CYCLE_TICKS) return elapsed+1;
        input.shrink(1);
        if (!supplied) getItem(4).shrink(1);
        if (output.isEmpty()) setItem(slot+1,new ItemStack(product,payout));
        else output.grow(payout);
        level.playSound(null,pos,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,.65F,1.4F);
        return 0;
    }

    private boolean isConnected(Level level, BlockPos pos) {
        return CollectorDeviceConnection.find(level, pos) != null
                || getBlockState().getValue(EssenceWorktableBlock.PART) == EssenceWorktableBlock.Part.LOWER
                    && CollectorDeviceConnection.find(level, pos.above()) != null;
    }

    void dropLegacyRefunds(Level level, BlockPos pos) {
        if (legacyShards > 0) net.minecraft.world.Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(),
                new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), legacyShards));
        if (refundableCoins > 0) net.minecraft.world.Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(),
                new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), refundableCoins));
        legacyShards = refundableCoins = 0;
    }
}
