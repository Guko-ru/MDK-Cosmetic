package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.PersistentData;
import com.mdk.cosmetic.platform.VisualBlockEntity;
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
public abstract class BlockEntityDataMixin implements PersistentData {
    @Unique private CompoundTag mdk$persistentData = new CompoundTag();

    @Override public CompoundTag mdk$getPersistentData() {
        return mdk$persistentData;
    }

    @Inject(method = {"loadWithComponents", "loadCustomOnly"}, at = @At("HEAD"), cancellable = true)
    private void mdk$restore(CompoundTag tag, HolderLookup.Provider provider, CallbackInfo callback) {
        var self = (BlockEntity) (Object) this;
        if (tag.getBooleanOr(VisualBlockEntity.UPDATE_MARKER, false) && self instanceof VisualBlockEntity visuals
                && self.getLevel() != null && self.getLevel().isClientSide()) {
            visuals.handleUpdateTag(tag, provider);
            callback.cancel();
            return;
        }
        mdk$persistentData = PersistentData.load(tag);
    }

    @Inject(method = {"saveWithoutMetadata", "saveCustomOnly"}, at = @At("RETURN"))
    private void mdk$store(HolderLookup.Provider provider, CallbackInfoReturnable<CompoundTag> callback) {
        PersistentData.save(callback.getReturnValue(), mdk$persistentData);
    }
}
