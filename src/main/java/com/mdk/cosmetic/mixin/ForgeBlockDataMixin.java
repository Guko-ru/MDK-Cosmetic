package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.ForgeBlockData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntity.class)
abstract class ForgeBlockDataMixin implements ForgeBlockData {
    @Unique private static final String MDK_DATA = "NeoForgeData";
    @Unique private CompoundTag mdk$persistentBlockData = new CompoundTag();

    @Override
    public CompoundTag mdk$blockData() {
        return mdk$persistentBlockData;
    }

    @Inject(method = "saveWithoutMetadata", at = @At("RETURN"))
    private void mdk$saveData(HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> callback) {
        if (!mdk$persistentBlockData.isEmpty()) callback.getReturnValue().put(MDK_DATA, mdk$persistentBlockData.copy());
    }

    @Inject(method = "loadWithComponents", at = @At("HEAD"))
    private void mdk$loadData(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo callback) {
        mdk$persistentBlockData = tag.getCompoundOrEmpty(MDK_DATA).copy();
    }
}
