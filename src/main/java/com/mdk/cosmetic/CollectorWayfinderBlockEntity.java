package com.mdk.cosmetic;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.block.Block;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
public final class CollectorWayfinderBlockEntity extends BlockEntity implements MenuProvider {
    public CollectorWayfinderBlockEntity(BlockPos p,BlockState s){super(CollectorDevices.BE.get(),p,s);}
    private UUID owner;
    private int color = 0xc5c0ff;

    public int color() { return color; }
    void bind(ServerPlayer player) {
        if (axis() == 3 && owner == null) {
            owner = player.getUUID();
            setChanged();
            refresh();
        }
    }
    void refresh() {
        if (owner == null || !(level instanceof ServerLevel server)) return;
        var player = server.getServer().getPlayerList().getPlayer(owner);
        if (player == null) return;
        var votes = new java.util.TreeMap<Integer,Integer>();
        for (var armor : com.mdk.cosmetic.platform.ForgeEquipment.items(player)) {
            if (armor.isEmpty()) continue;
            var dye = armor.get(DataComponents.DYED_COLOR);
            var trim = armor.get(DataComponents.TRIM);
            var trimColor = trim == null ? null : trim.material().value().description().getStyle().getColor();
            int rgb = dye != null ? dye.rgb() : trimColor != null ? trimColor.getValue() : CollectorResonanceData.nameColor(armor);
            votes.merge(rgb & 0xffffff, 1, Integer::sum);
        }
        int next = 0xc5c0ff, count = 0;
        for (var entry : votes.entrySet()) if (entry.getValue() > count) { next = entry.getKey(); count = entry.getValue(); }
        if (color != next) { color = next; setChanged(); CollectorResonanceData.sync(this); }
    }
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider provider = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();

        super.saveAdditional(output);
        if(owner!=null)tag.store("Owner", net.minecraft.core.UUIDUtil.CODEC,owner);
        tag.putInt("RuneColor",color);
    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider provider = input.lookup();

        super.loadAdditional(input);
        owner=tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent() ? tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null) : null;
        color=tag.contains("RuneColor") ? tag.getIntOr("RuneColor", 0) & 0xffffff : 0xc5c0ff;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){ return ClientboundBlockEntityDataPacket.create(this); }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        var tag=new CompoundTag();tag.putInt("RuneColor",color);return tag;
    }
    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input,HolderLookup.Provider provider) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        color=tag.getIntOr("RuneColor", 0) & 0xffffff;
        if(level==null || !level.isClientSide())return;
        int count=getBlockState().getValue(CollectorWayfinderBlock.PART)==CollectorWayfinderBlock.COMPACT ? 1 : 12;
        for(int i=0;i<count;i++){
            var pos=CollectorWayfinderBlock.at(worldPosition,i);
            var state=level.getBlockState(pos);
            level.sendBlockUpdated(pos,state,state,Block.UPDATE_ALL);
        }
    }
    @Override public void onDataPacket(net.minecraft.network.Connection connection, net.minecraft.world.level.storage.ValueInput input,HolderLookup.Provider provider){
        handleUpdateTag(input,provider);
    }
    public int axis(){return ((CollectorWayfinderBlock)getBlockState().getBlock()).axis;}
    @Override public Component getDisplayName(){return getBlockState().getBlock().getName();}
    @Override public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){return new CollectorWayfinderMenu(id,inv,this);}
}
